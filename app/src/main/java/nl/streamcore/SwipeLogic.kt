package nl.streamcore

import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Anyone who rates in one session: a local profile or a guest with only a name. */
internal data class SwipeParticipant(val id:String,val name:String)
internal data class SwipeOptions(val filter:AvailabilityFilter=AvailabilityFilter.AVAILABLE,val hideSeen:Boolean=true,val hideRated:Boolean=true,
    val maximum:Int=DEFAULT_SIZE,val random:Boolean=true,val maxAge:Int?=null,val returnMonths:Int?=null){
    companion object{
        val SIZES=listOf(15,30,50,100)
        const val DEFAULT_SIZE=15
        /** Months after which a judged title may return. */
        val RETURNS=listOf(1,3,6)
        val AGES=listOf(6,9,12,14,16)
    }
}
/** Judgements from before this moment no longer count; without a period all of them do. */
internal fun judgedSince(now:Long,months:Int?):Long=months?.let{java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneOffset.UTC).minusMonths(it.toLong()).toInstant().toEpochMilli()} ?: 0L
/** One canonical title. [ref] and [source]/[id] only help to show and play it; the rating belongs to [subject]. */
internal data class SwipeCandidate(val subject:String,val kind:String,val title:String,val ref:String?,val row:PhysicalCatalogKey?)
internal data class SwipeVote(val participant:String,val subject:String,val value:Int)
internal data class SwipeSession(val id:String,val name:String,val participants:List<SwipeParticipant>,val candidates:List<SwipeCandidate>,val votes:List<SwipeVote>,val updatedAt:Long,
    /** Set when every participant swipes on their own device. */
    val live:LiveInfo?=null){
    private val byPerson=votes.groupBy{it.participant}.mapValues{(_,v)->v.associate{it.subject to it.value}}
    fun vote(participant:String,subject:String)=byPerson[participant]?.get(subject)
    fun rated(participant:String)=candidates.count{vote(participant,it.subject)!=null}
    fun likes(participant:String)=candidates.count{vote(participant,it.subject)==LIKE}
    fun next(participant:String)=candidates.firstOrNull{vote(participant,it.subject)==null}
    fun done(participant:String)=next(participant)==null
    val finished get()=participants.all{done(it.id)}
    fun likesFor(subject:String)=participants.count{vote(it.id,subject)==LIKE}
    /** Everybody chose the title. A skipped or missing rating is not a yes. */
    fun matches()=candidates.filter{likesFor(it.subject)==participants.size}
    /** Without a unanimous match: what most people want and nobody refused. */
    fun almost()=candidates.filter{c->val n=likesFor(c.subject);n in 1 until participants.size && participants.none{vote(it.id,c.subject)==NOPE}}.sortedByDescending{likesFor(it.subject)}
    companion object{
        const val LIKE=1
        const val NOPE=-1
        const val SKIP=0
    }
}
/** The same work has the same subject in every list, bundle and session. */
internal fun CatalogCrypto.swipeSubject(kind:String,titleKey:String,year:Int?)=identityToken("swipe-subject-v1",kind,titleKey,year?.toString().orEmpty())
internal fun CatalogCrypto.swipeCandidate(entry:CollectionEntry,kind:String):SwipeCandidate{
    val identity=if(entry.title==null)mediaIdentity(kind,entry.row!!.title,entry.row.releaseDate) else null
    return SwipeCandidate(swipeSubject(kind,entry.title?.titleKey ?: identity!!.key,entry.title?.year ?: identity?.year),kind,
        entry.title?.title ?: displayMediaTitle(kind,entry.row!!.title,entry.row.releaseDate),entry.title?.ref,entry.row?.let{PhysicalCatalogKey(it.source,it.id)})
}
/**
 * One pile from any number of collections. [age] returns the known minimum age; with a limit, a title of
 * unknown age is left out, because it cannot be shown to be suitable.
 */
internal suspend fun swipeCandidates(sources:List<List<CollectionEntry>>,kind:String,options:SwipeOptions,seen:Set<String>,rated:Set<String>,crypto:CatalogCrypto,
    random:kotlin.random.Random=kotlin.random.Random.Default,age:suspend (CollectionEntry)->Int?={null}):List<SwipeCandidate>{
    val unique=LinkedHashMap<String,CollectionEntry>()
    for(entry in sources.flatten()){
        if(options.filter==AvailabilityFilter.AVAILABLE && entry.row==null || options.filter==AvailabilityFilter.UNAVAILABLE && entry.row!=null)continue
        if(options.hideSeen && entry.row!=null && entry.row.presentationKey in seen)continue
        val old=unique[entry.key]
        if(old==null || old.title==null && entry.title!=null)unique[entry.key]=entry
    }
    val order=unique.values.toList().let{if(options.random)it.shuffled(random) else it}
    val result=LinkedHashMap<String,SwipeCandidate>()
    for(entry in order){
        if(result.size>=options.maximum)break
        val candidate=crypto.swipeCandidate(entry,kind)
        if(candidate.subject in result || options.hideRated && candidate.subject in rated)continue
        if(options.maxAge!=null){val minimum=age(entry);if(minimum==null || minimum>options.maxAge)continue}
        result[candidate.subject]=candidate
    }
    return result.values.toList()
}
/** National labels differ. Unknown stays unknown instead of being treated as suitable. */
internal fun certificationAge(value:String?):Int?{
    val v=value?.trim()?.uppercase(java.util.Locale.ROOT) ?: return null
    if(v.isEmpty())return null
    return when(v){
        "AL","ALL","U","G","TV-Y","TV-G","TP","A","APTA","0","FSK 0"->0
        "PG","TV-PG"->10
        "PG-13"->13
        "TV-Y7","TV-Y7-FV"->7
        "TV-14"->14
        "R","TV-MA"->17
        "NC-17","X"->18
        else->Regex("(?:FSK |-|\\+)?(\\d{1,2})(?:\\+|A)?").matchEntire(v)?.groupValues?.get(1)?.toInt()?.takeIf{it in 0..21}
    }
}

/** Ratings are stored per session and only on this device. */
internal class SwipeStore(private val db:CatalogDb,private val crypto:CatalogCrypto,private val clock:()->Long=System::currentTimeMillis):LiveSessions{
    private val dao=db.collections()
    suspend fun create(profile:String,name:String,participants:List<SwipeParticipant>,candidates:List<SwipeCandidate>)=make(profile,name,participants,candidates,null)
    private suspend fun make(profile:String,name:String,participants:List<SwipeParticipant>,candidates:List<SwipeCandidate>,live:LiveInfo?):SwipeSession{
        require(participants.size in 1..12 && participants.distinctBy{it.id}.size==participants.size && candidates.isNotEmpty() && candidates.size<=200)
        val id=UUID.randomUUID().toString();val now=clock()
        val sealed=JSONObject().put("name",name.take(120)).put("participants",JSONArray(participants.map{JSONObject().put("id",it.id).put("name",it.name.take(60))})).apply{
            live?.let{put("live",JSONObject().put("room",it.room).put("host",it.host).put("me",it.me).put("peers",JSONArray(it.peers)))}
        }.toString()
        db.withTransaction{
            dao.putSession(SwipeSessionRow(id,profile,now,now,crypto.seal("swipe:$id",sealed)))
            dao.putCandidates(candidates.mapIndexed{i,c->SwipeCandidateRow(id,i,c.subject,c.kind,c.title,c.ref,c.row?.source,c.row?.id)})
            dao.trimSessions();dao.pruneCandidates();dao.pruneVotes()
        }
        return SwipeSession(id,name,participants,candidates,emptyList(),now,live)
    }
    private suspend fun load(row:SwipeSessionRow):SwipeSession?=runCatching{
        val j=JSONObject(crypto.open("swipe:${row.id}",row.sealed));val people=j.getJSONArray("participants")
        SwipeSession(row.id,j.getString("name"),(0 until people.length()).map{people.getJSONObject(it).let{p->SwipeParticipant(p.getString("id"),p.getString("name"))}},
            dao.candidates(row.id).map{SwipeCandidate(it.subject,it.kind,it.title,it.ref,if(it.source!=null && it.id!=null)PhysicalCatalogKey(it.source,it.id) else null)},
            dao.votes(row.id).map{SwipeVote(it.participant,it.subject,it.value)},row.updatedAt,
            j.optJSONObject("live")?.let{l->val p=l.getJSONArray("peers");LiveInfo(l.getString("room"),l.getBoolean("host"),l.getInt("me"),(0 until p.length()).map(p::getString))})
    }.getOrNull()
    suspend fun sessions(profile:String)=dao.sessions(profile).mapNotNull{load(it)}
    suspend fun session(profile:String,id:String)=dao.sessions(profile).firstOrNull{it.id==id}?.let{load(it)}
    override suspend fun create(profile:String,name:String,people:List<SwipeParticipant>,candidates:List<SwipeCandidate>,live:LiveInfo)=make(profile,name,people,candidates,live)
    override suspend fun byRoom(profile:String,room:String)=sessions(profile).firstOrNull{it.live?.room==room}
    override suspend fun vote(session:String,person:String,subject:String,value:Int?){
        require(value==null || value in -1..1)
        if(value==null)dao.unvote(session,person,subject) else dao.vote(SwipeVoteRow(session,person,subject,value,clock()))
    }
    /** Skipped titles may return; a yes or no of any of these people does not. */
    suspend fun rated(profile:String,participants:List<String>,months:Int?=null)=if(participants.isEmpty())emptySet() else dao.rated(profile,participants,judgedSince(clock(),months)).toSet()
    suspend fun delete(profile:String,id:String)=db.withTransaction{dao.deleteSession(id,profile);dao.pruneCandidates();dao.pruneVotes()}
}
