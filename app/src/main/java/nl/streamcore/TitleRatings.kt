package nl.streamcore

import android.content.Context
import android.os.SystemClock
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import nl.streamcore.ipc.*
import nl.streamcore.ipc.MetadataWire as W

/**
 * A score of another source for one stored title, apart from the record: the record stays what its own source said.
 * [sealed] is the identifier that was asked for; null when the title has none, or when a paired device sent the score.
 */
@Entity(tableName="metadata_rating",primaryKeys=["key","source"])
internal data class MetadataRatingRow(val key:String,val source:String,val rating:Double?,val votes:Int?,val recordAt:Long,val revision:String,
    val fetchedAt:Long,val peer:Boolean,val sealed:ByteArray?)
internal data class RatingView(val key:String,val source:String,val rating:Double,val votes:Int?,val fetchedAt:Long)
/** [rating] is null when the source was asked and has no score. */
internal data class RatingAnswer(val key:String,val source:String,val rating:Double?,val votes:Int?,val fetchedAt:Long)
internal data class NumberedRating(val number:Long,@Embedded val answer:RatingAnswer)
/** All stored scores: read once, and then only what was added. */
internal class RatingBook(private val dao:MetadataRatingDao){
    private var amount=0;private var last=0L
    private var scores=HashMap<String,Map<String,RatingView>>()
    private var without=HashMap<String,Set<String>>()
    private fun known(r:RatingAnswer)=if(r.rating==null)r.source in without[r.key].orEmpty() else scores[r.key]?.get(r.source)==RatingView(r.key,r.source,r.rating,r.votes,r.fetchedAt)
    private fun add(read:List<NumberedRating>){
        val rows=read.filterNot{known(it.answer)}
        read.maxOfOrNull{it.number}?.let{last=maxOf(last,it)}
        if(rows.isEmpty())return
        // What was handed out before stays as it was.
        scores=HashMap(scores);without=HashMap(without)
        for((_,r) in rows){
            val known=scores[r.key].orEmpty();val none=without[r.key].orEmpty()
            if(r.source !in known && r.source !in none)amount++
            if(r.rating!=null){
                scores[r.key]=known+(r.source to RatingView(r.key,r.source,r.rating,r.votes,r.fetchedAt))
                if(r.source in none)(none-r.source).let{if(it.isEmpty())without.remove(r.key) else without[r.key]=it}
            }else{
                without[r.key]=none+r.source
                if(r.source in known)(known-r.source).let{if(it.isEmpty())scores.remove(r.key) else scores[r.key]=it}
            }
        }
    }
    suspend fun read(prefs:RatingPreferences):RatingState{
        add(dao.after(last))
        // Something was removed: start over.
        if(dao.amount()!=amount){amount=0;last=0L;scores=HashMap();without=HashMap();add(dao.after(0L))}
        return RatingState(prefs.ordered(scores.values.flatMapTo(HashSet()){it.keys}),scores,without)
    }
}
internal data class RatingDue(val key:String,val savedAt:Long,val recordAt:Long?,val sealed:ByteArray?)

@Dao internal interface MetadataRatingDao{
    /** Every write gives a row the highest number, so only what is new has to be read. The last one keeps its number when it is written again. */
    @Query("SELECT rowid AS number,`key`,source,rating,votes,fetchedAt FROM metadata_rating WHERE rowid>=:after") suspend fun after(after:Long):List<NumberedRating>
    @Query("SELECT COUNT(*) FROM metadata_rating") suspend fun amount():Int
    @Query("SELECT COALESCE(MAX(rowid),0) FROM metadata_cache") suspend fun lastDescription():Long
    @Query("SELECT `key`,source,rating,votes,fetchedAt FROM metadata_rating WHERE rating IS NOT NULL AND `key`=:key") suspend fun of(key:String):List<RatingView>
    /** New titles, titles that were refreshed since, and everything once the source has new scores. */
    @Query("SELECT c.`key`,c.savedAt,r.recordAt,r.sealed FROM metadata_cache c LEFT JOIN metadata_rating r ON r.`key`=c.`key` AND r.source=:source WHERE c.`key`>:after AND c.rowid>=:since AND (r.`key` IS NULL OR r.recordAt!=c.savedAt OR (r.sealed IS NOT NULL AND r.revision!=:revision)) ORDER BY c.`key` LIMIT :limit")
    suspend fun due(source:String,revision:String,after:String,limit:Int,since:Long=0L):List<RatingDue>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(rows:List<MetadataRatingRow>)
    @Query("SELECT * FROM metadata_rating WHERE `key`=:key AND source=:source") suspend fun row(key:String,source:String):MetadataRatingRow?
    @Query("DELETE FROM metadata_rating WHERE peer=0 AND source NOT IN (:sources)") suspend fun keepOwn(sources:List<String>)
    @Query("DELETE FROM metadata_rating WHERE fetchedAt<:before OR `key` NOT IN (SELECT `key` FROM metadata_cache)") suspend fun prune(before:Long)
    @Query("DELETE FROM metadata_rating") suspend fun clear()
}
/** A table only: nothing existing is read, changed or removed. */
internal val RATING_MIGRATION=object:Migration(6,7){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("CREATE TABLE IF NOT EXISTS metadata_rating (`key` TEXT NOT NULL,source TEXT NOT NULL,rating REAL,votes INTEGER,recordAt INTEGER NOT NULL,revision TEXT NOT NULL,fetchedAt INTEGER NOT NULL,peer INTEGER NOT NULL,sealed BLOB,PRIMARY KEY(`key`,source))")
    }
}

/** What the user chose, applied to what is known. */
internal data class RatingState(val sources:List<RatingSourceInfo> = emptyList(),val scores:Map<String,Map<String,RatingView>> = emptyMap(),
    /** Sources that were asked for a title and have no score. */
    val without:Map<String,Set<String>> = emptyMap(),
    /** Whether answers can be expected soon. Not when the add-on is away or fails. */
    val waits:Boolean=true){
    /**
     * The record with the score of the first source that has one. Rating and votes always come from the same source.
     * For showing and filtering only: what is stored and shared stays the record itself.
     * [wait]: a better source that still has to answer leaves the score open, so a card never shows one number and then
     * another. Filters and calculations do not wait and take what is known.
     */
    fun apply(key:String,record:MetadataRecord,wait:Boolean=false):MetadataRecord{
        if(sources.none{!it.own})return record
        if(!wait)return score(key,record.rating,record.votes).let{if(it.source==null)record else record.copy(rating=it.rating,votes=it.votes,scoreSource=it.source)}
        val known=scores[key].orEmpty()
        for(s in sources){
            if(s.own){if(record.rating!=null && record.votes!=0)return record.copy(scoreSource=s.label)}
            else{
                known[s.id]?.let{return record.copy(rating=it.rating,votes=it.votes,scoreSource=s.label)}
                if(waits && s.revision.isNotEmpty() && s.id !in without[key].orEmpty() && record.extended?.identifiers?.any{it.namespace==s.namespace}==true)
                    return record.copy(rating=null,votes=null,scorePending=true)
            }
        }
        return record
    }
    /** The same for what filters and calculations know of a title: its own [rating] and [votes]. No source when none has a score. */
    fun score(key:String,rating:Double?,votes:Int?):TitleScore{
        if(sources.any{!it.own}){
            val known=scores[key].orEmpty()
            for(s in sources){
                if(s.own){if(rating!=null && votes!=0)return TitleScore(rating,votes,s.label)}
                else known[s.id]?.let{return TitleScore(it.rating,it.votes,s.label)}
            }
        }
        return TitleScore(rating,votes,null)
    }
}
internal data class TitleScore(val rating:Double?,val votes:Int?,val source:String?)
internal fun orderedRatingSources(saved:List<String>,sources:List<RatingSourceInfo>):List<RatingSourceInfo>{
    val byId=sources.associateBy{it.id}
    return (saved+sources.map{it.id}).distinct().mapNotNull{byId[it]}
}
internal data class PeerScores(val sources:List<RatingSourceInfo>,val scores:List<RatingView>)

/** Sources and order belong to the device, like the metadata itself. */
internal class RatingPreferences(context:Context){
    private val prefs=context.applicationContext.getSharedPreferences("metadata_ratings",Context.MODE_PRIVATE)
    private fun read(key:String)=prefs.getString(key,null)?.let{runCatching{RatingsCodec.sources(it)}.getOrNull()}.orEmpty()
    private fun write(key:String,value:List<RatingSourceInfo>){if(value!=read(key)){prefs.edit().putString(key,RatingsCodec.sources(value)).apply();revision.update{it+1}}}
    /** Reported by the add-on of this device. */
    var sources:List<RatingSourceInfo>
        get()=read("sources")
        set(value)=write("sources",value)
    /** Named by a paired device with the scores that it sent. */
    var received:List<RatingSourceInfo>
        get()=read("received")
        set(value)=write("received",value)
    fun order()=prefs.getString("order",null).orEmpty().split(",").filter{RatingsWire.sourceId.matches(it)}.distinct().take(16)
    fun reorder(order:List<String>){prefs.edit().putString("order",order.distinct().take(16).joinToString(",")).apply();revision.update{it+1}}
    /** [present]: sources with at least one stored score. A received source without scores is not worth a place in the list. */
    fun ordered(present:Set<String>):List<RatingSourceInfo>{
        val own=sources;val more=received.filter{r->own.none{it.id==r.id} && (r.own && own.none{it.own} || r.id in present)}
        // What the other device put first also comes first here, until the user decides.
        return orderedRatingSources(order(),if(own.any{!it.own})own+more else more.filter{!it.own}+own+more.filter{it.own})
    }
    companion object{val revision=MutableStateFlow(0L)}
}

internal object TitleRatings{
    private val mutable=MutableStateFlow(RatingState())
    val state=mutable.asStateFlow()
    private const val PAGE=100
    private const val STATUS_AGE=30*60_000L
    /** Longer than this is no moment any more: the known score is shown instead of a placeholder. */
    private const val PATIENCE=12_000L
    private val waits=MutableStateFlow(true)
    /** PENDING: a source is on but has no scores yet. AWAY: nobody to ask now. */
    private enum class Sync{DONE,PENDING,AWAY}
    /** While StreamCore is on screen. */
    suspend fun run(context:Context)=coroutineScope{
        val db=withContext(Dispatchers.IO){MetadataCacheDb.get(context)}
        // Before the first card is drawn: which sources there are, so none of them is passed over.
        val book=RatingBook(db.ratings())
        mutable.value=withContext(Dispatchers.IO){book.read(RatingPreferences(context))}
        launch{
            combine(db.invalidationTracker.createFlow("metadata_rating"),RatingPreferences.revision,waits){_,_,waiting->waiting}.conflate().collect{waiting->
                mutable.value=withContext(Dispatchers.IO){book.read(RatingPreferences(context)).copy(waits=waiting)}
                delay(250)
            }
        }
        // New titles, another add-on, or its settings screen that closed.
        val triggers=merge(db.invalidationTracker.createFlow("metadata_cache").map{},MetadataPreferences.changes.map{},flow{while(true){delay(STATUS_AGE);emit(Unit)}})
        var asked=0L;var settings:Any?=null
        triggers.conflate().collect{
            // Short: until then a new title shows a placeholder for its score.
            delay(400)
            val now=System.currentTimeMillis();val seen=MetadataPreferences.changes.value
            if(seen==settings && now-asked in 0L..60_000L && !withContext(Dispatchers.IO){anyDue(context,db)})return@collect
            settings=seen
            // The add-on may still be fetching its scores.
            val later=ArrayDeque(listOf(15_000L,30_000L,60_000L,120_000L));var failures=0
            while(true){
                val late=launch{delay(PATIENCE);waits.value=false}
                val result=try{sync(context,db)}catch(e:TimeoutCancellationException){null}catch(e:CancellationException){throw e}catch(_:Exception){null}finally{late.cancel()}
                asked=System.currentTimeMillis()
                if(result==null)failures++ else{failures=0;waits.value=result!=Sync.AWAY}
                // Busy for a moment is no failure; a second one is.
                if(failures==1){delay(2000);continue}
                if(failures>1)waits.value=false
                if(result!=Sync.PENDING)break
                delay(later.removeFirstOrNull() ?: break)
            }
        }
    }
    /** Up to which description a source was asked, so one new title does not mean looking through all of them. */
    private class Asked(val revision:String,val last:Long,val full:Long)
    private val asked=java.util.concurrent.ConcurrentHashMap<String,Asked>()
    private suspend fun since(db:MetadataCacheDb,source:RatingSourceInfo):Long=asked[source.id]
        ?.takeIf{it.revision==source.revision && SystemClock.elapsedRealtime()-it.full<FULL_AGE && db.ratings().lastDescription()>=it.last}?.last ?: 0L
    private const val FULL_AGE=60*60_000L
    private suspend fun anyDue(context:Context,db:MetadataCacheDb)=RatingPreferences(context).sources.any{!it.own && it.revision.isNotEmpty() && db.ratings().due(it.id,it.revision,"",1,since(db,it)).isNotEmpty()}
    private suspend fun sync(context:Context,db:MetadataCacheDb):Sync{
        val prefs=RatingPreferences(context);val dao=db.ratings()
        val extension=ExtensionPreference(context)
        val choice=withContext(Dispatchers.IO){extension.read()}
        if(choice==null){
            // Another app or none was chosen. An app that is only away for a moment keeps its scores.
            if(extension.hasSelection())return Sync.AWAY
            withContext(Dispatchers.IO){dao.keepOwn(emptyList());prefs.sources=emptyList()}
            return Sync.DONE
        }
        if(ProcessTrace.executionPaused.value)return Sync.AWAY
        val client=MetadataServiceClient(context,choice)
        try{
            client.connect()
            val sources=try{client.ratingSources()}catch(e:MetadataServiceError){if(e.status!=W.INCOMPATIBLE)throw e;emptyList()}
            withContext(Dispatchers.IO){dao.keepOwn(sources.map{it.id});prefs.sources=sources}
            val crypto=withContext(Dispatchers.IO){Store(context).catalogCrypto()}
            for(source in sources.filter{!it.own && it.revision.isNotEmpty()}){
                val last=withContext(Dispatchers.IO){db.ratings().lastDescription()};val from=withContext(Dispatchers.IO){since(db,source)}
                fetch(db,crypto,source,since=from){ids->client.ratings(source.id,ids)}
                asked[source.id]=Asked(source.revision,last,if(from==0L)SystemClock.elapsedRealtime() else asked.getValue(source.id).full)
            }
            return if(sources.any{!it.own && it.revision.isEmpty()})Sync.PENDING else Sync.DONE
        }finally{withContext(NonCancellable+Dispatchers.Main.immediate){client.close()}}
    }
    internal suspend fun fetch(db:MetadataCacheDb,crypto:CatalogCrypto,source:RatingSourceInfo,now:()->Long=System::currentTimeMillis,since:Long=0L,ask:suspend (List<String>)->List<ExternalScore>){
        val dao=db.ratings();val cache=MetadataCache(db,crypto);var after=""
        while(true){
            currentCoroutineContext().ensureActive()
            val due=withContext(Dispatchers.IO){dao.due(source.id,source.revision,after,PAGE,since)};if(due.isEmpty())break
            after=due.last().key
            val ids=withContext(Dispatchers.IO){due.associate{d->
                // The identifier is known already unless the record itself is new.
                d.key to (if(d.recordAt==d.savedAt && d.sealed!=null)runCatching{crypto.open(aad(d.key,source.id),d.sealed)}.getOrNull()
                    else cache.read(d.key)?.extended?.identifiers?.firstOrNull{it.namespace==source.namespace}?.value)?.takeIf{RatingsWire.externalId.matches(it)}
            }}
            val scores=ids.values.filterNotNull().distinct().chunked(RatingsWire.MAX_IDS).flatMap{ask(it)}.associateBy{it.id}
            withContext(Dispatchers.IO){db.withTransaction{
                dao.put(due.mapNotNull{d->
                    val id=ids[d.key];val score=id?.let(scores::get)
                    // A paired device may know a score that this source does not have.
                    val old=if(score==null)dao.row(d.key,source.id)?.takeIf{it.peer && it.rating!=null} else null
                    if(old!=null)old.copy(recordAt=d.savedAt,revision=source.revision,sealed=id?.let{crypto.seal(aad(d.key,source.id),it)})
                    else MetadataRatingRow(d.key,source.id,score?.rating,score?.votes,d.savedAt,source.revision,now(),false,id?.let{crypto.seal(aad(d.key,source.id),it)})
                })
            }}
            if(due.size<PAGE)break
        }
    }
    private fun aad(key:String,source:String)="metadata-rating:$source:$key"

    // --- paired devices -------------------------------------------------------------------------------------------
    /** What goes along with the description of a title. */
    suspend fun share(db:MetadataCacheDb,prefs:RatingPreferences,key:String):PeerScores?{
        val rows=db.ratings().of(key)
        val sources=prefs.ordered(rows.map{it.source}.toSet())
        val scores=rows.filter{r->sources.any{it.id==r.source}}
        return if(scores.isEmpty())null else PeerScores(sources.filter{s->s.own || scores.any{it.source==s.id}}.take(RatingsWire.MAX_SOURCES),scores.take(RatingsWire.MAX_SOURCES))
    }
    /** A score that this device fetched itself stays, unless the received one is newer. */
    suspend fun receive(db:MetadataCacheDb,prefs:RatingPreferences,key:String,value:PeerScores,now:Long=System.currentTimeMillis()){
        val dao=db.ratings()
        db.withTransaction{for(s in value.scores){
            val old=dao.row(key,s.source)
            if(old?.rating==null || old.fetchedAt<s.fetchedAt)
                dao.put(listOf(MetadataRatingRow(key,s.source,s.rating,s.votes,old?.recordAt ?: PEER_RECORD,old?.revision.orEmpty(),minOf(s.fetchedAt,now),true,old?.sealed)))
        }}
        prefs.received=(value.sources.map{it.copy(revision="")}+prefs.received).distinctBy{it.id}.take(RatingsWire.MAX_SOURCES)
    }
    /** Not the moment of any record, so an own source still looks this title up. */
    private const val PEER_RECORD=-1L
}
