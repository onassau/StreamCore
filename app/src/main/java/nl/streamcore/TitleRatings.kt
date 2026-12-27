package nl.streamcore

import android.content.Context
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
internal data class RatingDue(val key:String,val savedAt:Long,val recordAt:Long?,val sealed:ByteArray?)

@Dao internal interface MetadataRatingDao{
    @Query("SELECT `key`,source,rating,votes,fetchedAt FROM metadata_rating WHERE rating IS NOT NULL") fun observe():Flow<List<RatingView>>
    @Query("SELECT `key`,source,rating,votes,fetchedAt FROM metadata_rating WHERE rating IS NOT NULL AND `key`=:key") suspend fun of(key:String):List<RatingView>
    /** New titles, titles that were refreshed since, and everything once the source has new scores. */
    @Query("SELECT c.`key`,c.savedAt,r.recordAt,r.sealed FROM metadata_cache c LEFT JOIN metadata_rating r ON r.`key`=c.`key` AND r.source=:source WHERE c.`key`>:after AND (r.`key` IS NULL OR r.recordAt!=c.savedAt OR (r.sealed IS NOT NULL AND r.revision!=:revision)) ORDER BY c.`key` LIMIT :limit")
    suspend fun due(source:String,revision:String,after:String,limit:Int):List<RatingDue>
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
internal data class RatingState(val sources:List<RatingSourceInfo> = emptyList(),val scores:Map<String,Map<String,RatingView>> = emptyMap()){
    /**
     * The record with the score of the first source that has one. Rating and votes always come from the same source.
     * For showing and filtering only: what is stored and shared stays the record itself.
     */
    fun apply(key:String,record:MetadataRecord):MetadataRecord{
        if(sources.none{!it.own})return record
        val known=scores[key].orEmpty()
        for(s in sources){
            if(s.own){if(record.rating!=null && record.votes!=0)return record.copy(scoreSource=s.label)}
            else known[s.id]?.let{return record.copy(rating=it.rating,votes=it.votes,scoreSource=s.label)}
        }
        return record
    }
}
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
    /** While StreamCore is on screen. */
    suspend fun run(context:Context)=coroutineScope{
        val db=withContext(Dispatchers.IO){MetadataCacheDb.get(context)}
        launch{
            combine(db.ratings().observe(),RatingPreferences.revision){rows,_->rows}.conflate().collect{rows->
                mutable.value=withContext(Dispatchers.IO){resolve(context,rows)}
                delay(500)
            }
        }
        // New titles, another add-on, or its settings screen that closed.
        val triggers=merge(db.cache().stamps().map{},MetadataPreferences.changes.map{},flow{while(true){delay(STATUS_AGE);emit(Unit)}})
        triggers.conflate().collect{
            delay(4000)
            // The add-on may still be fetching its scores.
            for(wait in listOf(15_000L,30_000L,60_000L,120_000L,0L)){
                val pending=try{sync(context,db)}catch(e:TimeoutCancellationException){false}catch(e:CancellationException){throw e}catch(_:Exception){false}
                if(!pending || wait==0L)break
                delay(wait)
            }
        }
    }
    internal fun resolve(context:Context,rows:List<RatingView>)=RatingState(RatingPreferences(context).ordered(rows.map{it.source}.toSet()),rows.groupBy{it.key}.mapValues{(_,v)->v.associateBy{it.source}})

    /** True when a source is on but has no scores yet. */
    private suspend fun sync(context:Context,db:MetadataCacheDb):Boolean{
        val prefs=RatingPreferences(context);val dao=db.ratings()
        val extension=ExtensionPreference(context)
        val choice=withContext(Dispatchers.IO){extension.read()}
        if(choice==null){
            // Another app or none was chosen. An app that is only away for a moment keeps its scores.
            if(!extension.hasSelection())withContext(Dispatchers.IO){dao.keepOwn(emptyList());prefs.sources=emptyList()}
            return false
        }
        if(ProcessTrace.executionPaused.value)return false
        val client=MetadataServiceClient(context,choice)
        try{
            client.connect()
            val sources=try{client.ratingSources()}catch(e:MetadataServiceError){if(e.status!=W.INCOMPATIBLE)throw e;emptyList()}
            withContext(Dispatchers.IO){dao.keepOwn(sources.map{it.id});prefs.sources=sources}
            val crypto=withContext(Dispatchers.IO){Store(context).catalogCrypto()}
            for(source in sources.filter{!it.own && it.revision.isNotEmpty()})fetch(db,crypto,source){ids->client.ratings(source.id,ids)}
            return sources.any{!it.own && it.revision.isEmpty()}
        }finally{withContext(NonCancellable+Dispatchers.Main.immediate){client.close()}}
    }
    internal suspend fun fetch(db:MetadataCacheDb,crypto:CatalogCrypto,source:RatingSourceInfo,now:()->Long=System::currentTimeMillis,ask:suspend (List<String>)->List<ExternalScore>){
        val dao=db.ratings();val cache=MetadataCache(db,crypto);var after=""
        while(true){
            currentCoroutineContext().ensureActive()
            val due=withContext(Dispatchers.IO){dao.due(source.id,source.revision,after,PAGE)};if(due.isEmpty())break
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
