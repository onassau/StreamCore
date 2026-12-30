package nl.streamcore

import android.content.Context
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.ln
import kotlin.math.pow

/** What is known on this device about one title. [identity]: normalized title and year, so every copy counts as the same work. */
internal data class TasteTitle(val key:PhysicalCatalogKey,val kind:String,val name:String,val identity:String,val genres:Set<String> = emptySet(),val makers:Set<String> = emptySet(),
    val cast:Set<String> = emptySet(),val related:Set<String> = emptySet(),val rating:Double?=null,val votes:Int?=null)
internal data class LikedTitle(val title:TasteTitle,val weight:Double)
internal data class Recommendation(val key:PhysicalCatalogKey,val kind:String,val reason:String,val score:Double)
internal fun tasteIdentity(kind:String,title:String,releaseDate:Long?,year:Int?=null)=mediaIdentity(kind,title,releaseDate,year).let{"$kind:${it.key}:${it.year ?: year ?: ""}"}

/**
 * Rules instead of a model, so every suggestion can say why it is there. In order of strength: suggested by the
 * source of a title the user likes, the same maker, the same actor, a favourite genre. A genre alone needs to be a clear favourite.
 */
internal fun recommend(liked:List<LikedTitle>,candidates:List<TasteTitle>,exclude:Set<String>,limit:Int=60):List<Recommendation>{
    if(liked.isEmpty())return emptyList()
    val total=liked.sumOf{it.weight}
    val related=HashMap<String,LikedTitle>();val makers=HashMap<String,LikedTitle>();val cast=HashMap<String,LikedTitle>();val genres=HashMap<String,Double>()
    fun HashMap<String,LikedTitle>.strongest(key:String,l:LikedTitle){val old=this[key];if(old==null || old.weight<l.weight)this[key]=l}
    for(l in liked){
        l.title.related.forEach{related.strongest(it,l)};l.title.makers.forEach{makers.strongest(it,l)};l.title.cast.forEach{cast.strongest(it,l)}
        l.title.genres.forEach{genres[it]=(genres[it] ?: 0.0)+l.weight/total}
    }
    val pool=candidates.filter{it.identity !in exclude}.distinctBy{it.identity}
    val frequency=HashMap<String,Int>();pool.forEach{c->c.genres.forEach{frequency[it]=(frequency[it] ?: 0)+1}}
    class Scored(val title:TasteTitle,val score:Double,val anchor:String,val reason:String)
    val scored=pool.mapNotNull{c->
        val parts=mutableListOf<Triple<Double,String,String>>()
        related[c.identity]?.let{parts+=Triple(3.0*it.weight,it.title.name,tr("Aanbevolen bij {0}",it.title.name))}
        c.makers.mapNotNull{m->makers[m]?.let{m to it}}.maxByOrNull{it.second.weight}?.let{(m,l)->parts+=Triple(2.0*l.weight,m,tr("{0} maakte ook {1}",m,l.title.name))}
        c.cast.mapNotNull{a->cast[a]?.let{a to it}}.sortedByDescending{it.second.weight}.take(2).forEachIndexed{i,(a,l)->parts+=Triple((if(i==0).9 else .4)*l.weight,a,tr("Met {0}, net als {1}",a,l.title.name))}
        // A genre that nearly every title has says little about taste.
        c.genres.mapNotNull{g->genres[g]?.let{share->Triple(share*ln(1.0+pool.size.toDouble()/(frequency[g] ?: 1)),g,share)}}.sortedByDescending{it.first}.take(2).forEachIndexed{i,(value,g,share)->
            if(share>=.25)parts+=Triple(value/(i+1),g,tr("Je kijkt graag {0}",g))}
        val best=parts.maxByOrNull{it.first} ?: return@mapNotNull null
        val quality=if((c.votes ?: 0)>=50 && c.rating!=null).6+.4*(c.rating/7.0).coerceAtMost(1.3) else .85
        Scored(c,parts.sumOf{it.first}*quality,best.second,best.third)
    }.sortedWith(compareByDescending<Scored>{it.score}.thenBy{it.title.identity}).take(400).toMutableList()
    // One favourite must not fill the whole row: each next title with the same reason counts for less.
    val used=HashMap<String,Int>();val out=mutableListOf<Recommendation>()
    while(out.size<limit && scored.isNotEmpty()){
        val next=scored.maxByOrNull{it.score*.8.pow(used[it.anchor] ?: 0)}!!
        scored.remove(next);used[next.anchor]=(used[next.anchor] ?: 0)+1
        out+=Recommendation(next.title.key,next.title.kind,next.reason,next.score)
    }
    return out
}

/** Reads what this device already knows: accepted metadata, watchlist, favorites and, if chosen, what was watched. No network. */
internal class RecommendationEngine(private val db:CatalogDb,private val md:MetadataCacheDb,private val crypto:CatalogCrypto,private val sources:()->List<String>,private val clock:()->Long=System::currentTimeMillis){
    private val cache=MetadataCache(md,crypto)
    private data class Mark(val profile:String,val own:Int,val metadata:Pair<Int,Long>)
    private var last:Triple<Mark,Long,List<Recommendation>>?=null
    private val lock=Mutex()
    suspend fun compute(profile:String,history:Boolean):List<Recommendation> =lock.withLock{
        val library=LibraryCollection.entries.flatMap{type->db.personalLibrary().observe(profile,type.name).first().map{Triple(PhysicalCatalogKey(it.source,it.id),it.kind,type)}}
        val watched=if(history)db.watchProgress().read(profile).mapNotNull{runCatching{it.decode(crypto)}.getOrNull()}.filter{!it.deleted && it.seen} else emptyList()
        val enabled=sources().toSet()
        val stamps=cache.stamps().first()
        val mark=Mark(profile,listOf(library,watched.map{it.source to it.id}.toSet(),enabled).hashCode(),stamps.size to (stamps.maxOfOrNull{it.savedAt} ?: 0L))
        last?.let{(old,at,result)->
            // Automatic lookups add descriptions all the time; that alone is no reason to start over at once.
            if(old==mark || old.copy(metadata=mark.metadata)==mark && clock()-at in 0L..RECOMPUTE)return@withLock result
        }
        val weights=HashMap<PhysicalCatalogKey,Double>();val kinds=HashMap<PhysicalCatalogKey,String>()
        fun like(key:PhysicalCatalogKey,kind:String,weight:Double){weights[key]=(weights[key] ?: 0.0)+weight;kinds[key]=kind}
        for((key,kind,type) in library)if(kind=="MOVIE" || kind=="SERIES")like(key,kind,if(type==LibraryCollection.FAVORITE)3.0 else 1.5)
        for(w in watched.filter{it.kind==MediaKind.MOVIE})like(PhysicalCatalogKey(w.source,w.id),"MOVIE",1.5)
        // One episode is a try; several are a preference.
        watched.filter{it.kind==MediaKind.EPISODE && it.seriesId.isNotBlank()}.groupBy{PhysicalCatalogKey(it.source,it.seriesId)}.forEach{(key,rows)->like(key,"SERIES",if(rows.size>=3)2.0 else .5)}
        if(weights.isEmpty())return@withLock emptyList<Recommendation>().also{last=Triple(mark,clock(),it)}
        val known=LinkedHashMap<PhysicalCatalogKey,TasteTitle>()
        val entries=cache.digests(stamps)
        for(stamp in stamps){
            val e=entries[stamp.key] ?: continue;val id=e.identity ?: continue
            if(id.source !in enabled)continue
            val x=e.record.extended;val scored=TitleRatings.state.value.apply(stamp.key,e.record)
            known.putIfAbsent(PhysicalCatalogKey(id.source,id.id),TasteTitle(PhysicalCatalogKey(id.source,id.id),id.kind,e.record.title,tasteIdentity(id.kind,e.record.title,null,e.record.year),
                e.record.details?.genres.orEmpty().toSet(),x?.crew.orEmpty().filter{c->makerRoles.any{it in c.role.lowercase()}}.map{it.name}.toSet(),x?.cast.orEmpty().take(6).map{it.name}.toSet(),
                x?.related.orEmpty().filter{it.year!=null}.map{tasteIdentity(it.kind,it.title,null,it.year)}.toSet(),scored.rating,scored.votes))
        }
        val exclude=known.filterKeys{it in weights}.values.map{it.identity}.toMutableSet()
        for((key,kind) in kinds)if(key !in known)db.catalog().playableRow(key.source,kind,key.id)?.let{exclude+=tasteIdentity(kind,it.title,it.releaseDate)}
        val liked=weights.mapNotNull{(key,weight)->known[key]?.let{LikedTitle(it,weight)}}
        // Titles that a source suggests may be in the catalog without a description of their own.
        val wanted=liked.flatMap{it.title.related}.toSet()-known.values.map{it.identity}.toSet()
        val extra=wanted.groupBy{it.substringBefore(':')}.flatMap{(kind,rows)->rows.map{it.removePrefix("$kind:").substringBeforeLast(':')}.distinct().chunked(400).flatMap{keys->
            if(enabled.isEmpty())emptyList() else db.collections().candidatesByTitle(kind,enabled.take(200),keys)}}
            .map{c->TasteTitle(PhysicalCatalogKey(c.source,c.id),c.kind,c.title,"${c.kind}:${c.identityTitle}:${c.releaseYear ?: ""}")}.filter{it.identity in wanted}
        val all=known.values+extra
        listOf("MOVIE","SERIES").flatMap{kind->recommend(liked,all.filter{it.kind==kind},exclude)}.also{last=Triple(mark,clock(),it)}
    }
    companion object{
        private const val RECOMPUTE=10*60_000L
        private val makerRoles=listOf("director","creator","regi","bedenker")
    }
}
internal object Recommendations{
    @Volatile private var instance:RecommendationEngine?=null
    private val reasons=MutableStateFlow<Map<PhysicalCatalogKey,String>>(emptyMap())
    val why=reasons.asStateFlow()
    /** Whether the device keeps a history at all is decided elsewhere; this only decides if suggestions may use it. */
    fun usesHistory(context:Context,profile:ProfileContext)=profilePrefs(context,"discovery",profile).getBoolean("recommend_history",false)
    fun setUsesHistory(context:Context,profile:ProfileContext,value:Boolean){profilePrefs(context,"discovery",profile).edit().putBoolean("recommend_history",value).apply();Collections.engine(context).poke()}
    suspend fun keys(context:Context,profile:String):List<PhysicalCatalogKey>{
        val engine=instance ?: synchronized(this){instance ?: context.applicationContext.let{app->RecommendationEngine(CatalogDb.open(app),MetadataCacheDb.get(app),Store(app).catalogCrypto(),{Store(app).sources().filter{it.enabled}.map{it.id}}).also{instance=it}}}
        val owner=ProfileContext(profile)
        val list=engine.compute(profile,profilePrefs(context,"personal_library",owner).getBoolean("history",true) && usesHistory(context,owner))
        reasons.value=list.associate{it.key to it.reason}
        return list.map{it.key}
    }
}
