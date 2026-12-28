package nl.streamcore

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import nl.streamcore.ipc.*
import java.time.LocalDate
import nl.streamcore.ipc.MetadataWire as W

@Entity(tableName="external_schedule")
data class ExternalScheduleRow(@PrimaryKey val ref:String,val ended:Boolean,val complete:Boolean,val fetchedAt:Long,val attemptedAt:Long,val problem:String)
@Entity(tableName="external_episode",primaryKeys=["ref","season","number"],indices=[Index(value=["releaseDate"])])
data class ExternalEpisodeRow(val ref:String,val season:Int,val number:Int,val title:String,val releaseDate:Long?)
data class CalendarEpisodeRow(val ref:String,val series:String,val season:Int,val number:Int,val title:String,val releaseDate:Long)
data class EpisodeNumberRow(val season:Int,val episode:Int)

@Dao interface ScheduleDao{
    @Query("SELECT * FROM external_schedule WHERE ref=:ref") suspend fun schedule(ref:String):ExternalScheduleRow?
    @Query("SELECT * FROM external_schedule WHERE ref IN (:refs)") suspend fun schedules(refs:List<String>):List<ExternalScheduleRow>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(row:ExternalScheduleRow)
    @Query("DELETE FROM external_episode WHERE ref=:ref") suspend fun clear(ref:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putEpisodes(rows:List<ExternalEpisodeRow>)
    @Query("SELECT * FROM external_episode WHERE ref=:ref ORDER BY season,number") suspend fun episodes(ref:String):List<ExternalEpisodeRow>
    @Query("SELECT e.ref,t.title AS series,e.season,e.number,e.title,e.releaseDate FROM external_episode e JOIN external_title t ON t.ref=e.ref WHERE e.releaseDate>=:from AND e.releaseDate<:until AND e.ref IN (:refs) ORDER BY e.releaseDate,e.season,e.number LIMIT 1000")
    suspend fun calendarEpisodes(from:Long,until:Long,refs:List<String>):List<CalendarEpisodeRow>
    /** Titles on the watchlist or in a list that this profile uses. */
    @Query("SELECT t.ref,t.kind,t.title,t.titleKey,t.year,t.releaseDate,t.state FROM external_title t WHERE t.releaseDate>=:from AND t.releaseDate<:until AND (EXISTS(SELECT 1 FROM external_watch w WHERE w.ref=t.ref AND w.profile=:profile) OR EXISTS(SELECT 1 FROM external_item i JOIN media_collection_source s ON s.type='EXTERNAL' AND s.value=i.listKey JOIN media_collection c ON c.id=s.collectionId WHERE i.ref=t.ref AND c.profile=:profile)) ORDER BY t.releaseDate LIMIT 1000")
    suspend fun calendarTitles(profile:String,from:Long,until:Long):List<ExternalEntryRow>
    @Query("SELECT w.ref FROM external_watch w JOIN external_title t ON t.ref=w.ref WHERE w.profile=:profile AND t.kind='SERIES' ORDER BY w.addedAt DESC") suspend fun watchedSeries(profile:String):List<String>
    @Query("SELECT ref FROM external_link WHERE source=:source AND id=:id AND confirmed=1 LIMIT 1") suspend fun linkedTitle(source:String,id:String):String?
    @Query("SELECT DISTINCT season,episode FROM managed_catalog WHERE hidden=0 AND kind='EPISODE' AND source=:source AND seriesId=:id") suspend fun catalogEpisodes(source:String,id:String):List<EpisodeNumberRow>
    /** Not followed or opened for two months. */
    @Query("DELETE FROM external_schedule WHERE attemptedAt<:before") suspend fun prune(before:Long)
    @Query("DELETE FROM external_episode WHERE NOT EXISTS(SELECT 1 FROM external_schedule s WHERE s.ref=external_episode.ref)") suspend fun pruneEpisodes()
}
/** Tables only: nothing existing is read, changed or removed. */
internal val SCHEDULE_MIGRATION=object:Migration(17,18){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("CREATE TABLE IF NOT EXISTS external_schedule (ref TEXT NOT NULL,ended INTEGER NOT NULL,complete INTEGER NOT NULL,fetchedAt INTEGER NOT NULL,attemptedAt INTEGER NOT NULL,problem TEXT NOT NULL,PRIMARY KEY(ref))")
        db.execSQL("CREATE TABLE IF NOT EXISTS external_episode (ref TEXT NOT NULL,season INTEGER NOT NULL,number INTEGER NOT NULL,title TEXT NOT NULL,releaseDate INTEGER,PRIMARY KEY(ref,season,number))")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_external_episode_releaseDate ON external_episode(releaseDate)")
    }
}

internal data class SeriesPlan(val row:ExternalScheduleRow,val episodes:List<PlannedEpisode>)
/** Release dates of series the user follows or opens. Which episodes the sources have is decided on the device. */
internal class ScheduleEngine(private val db:CatalogDb,md:MetadataCacheDb,private val crypto:CatalogCrypto,private val titles:CollectionEngine,private val clock:()->Long=System::currentTimeMillis){
    val dao=db.schedules()
    private val cache=MetadataCache(md,crypto)
    /** The title that the existing matching accepted for this series. No new match is made here. */
    suspend fun identify(m:MetadataFilterIdentity):String?{
        val match=metadataLanguages.keys.firstNotNullOfOrNull{cache.match(m.key(it))} ?: return dao.linkedTitle(m.source,m.id)
        if(match.kind!=m.kind)return null
        val item=ExternalListItem(match.provider,match.externalId,match.kind,match.title,year=match.year)
        if(!item.valid())return null
        val ref=titles.ref(item)
        if(titles.dao.titles(listOf(ref)).isEmpty()){titles.keep(item);titles.resolve(listOf(ref))}
        return ref
    }
    /** Watchlist and favorites. What somebody watches is not used, and never leaves the device. */
    suspend fun followed(profile:String):List<String>{
        val refs=LinkedHashSet(dao.watchedSeries(profile))
        for(type in LibraryCollection.entries)for(e in db.personalLibrary().observe(profile,type.name).first()){
            if(refs.size>=MAX_FOLLOWED)break
            if(e.kind!="SERIES")continue
            val row=db.catalog().playableRow(e.source,e.kind,e.id) ?: continue
            identify(MetadataFilterIdentity(row.source,row.id,row.title,row.kind,row.releaseDate))?.let(refs::add)
        }
        return refs.take(MAX_FOLLOWED)
    }
    suspend fun publish(ref:String,value:ExternalSchedule){
        require(value.valid());val now=clock()
        db.withTransaction{
            // An incomplete answer does not erase what is known about the other seasons.
            val old=if(value.complete)emptyList() else dao.episodes(ref)
            val seasons=value.episodes.map{it.season}.toSet()
            dao.clear(ref)
            dao.putEpisodes(old.filter{it.season !in seasons}+value.episodes.map{ExternalEpisodeRow(ref,it.season,it.number,it.title,releaseMillis(it.released))})
            dao.put(ExternalScheduleRow(ref,value.ended,value.complete,now,now,""))
        }
    }
    suspend fun failed(ref:String,problem:String){
        val old=dao.schedule(ref);dao.put(old?.copy(attemptedAt=clock(),problem=problem) ?: ExternalScheduleRow(ref,false,false,0L,clock(),problem))
    }
    suspend fun plan(ref:String):SeriesPlan?=dao.schedule(ref)?.let{row->SeriesPlan(row,dao.episodes(ref).map{PlannedEpisode(EpisodeKey(it.season,it.number),it.title,it.releaseDate?.let(::releaseDay))})}
    fun observe(ref:String):Flow<SeriesPlan?> =db.invalidationTracker.createFlow("external_schedule","external_episode").conflate().map{plan(ref)}
    /** [observed] gives the episode list that was read earlier for a source that lists episodes only on request. */
    suspend fun inventory(ref:String,observed:(Media)->Set<EpisodeKey>?):EpisodeInventory{
        val found=HashMap<EpisodeKey,MutableList<PhysicalCatalogKey>>();val checked=mutableSetOf<PhysicalCatalogKey>();val unchecked=mutableSetOf<PhysicalCatalogKey>()
        for(link in titles.links(ref).filter{it.confirmed}){
            val key=PhysicalCatalogKey(link.row.source,link.row.id)
            val stored=dao.catalogEpisodes(key.source,key.id).filter{it.season>0 && it.episode>0}.map{EpisodeKey(it.season,it.episode)}.toSet()
            val have=stored.ifEmpty{observed(crypto.media(link.row))}
            if(have==null)unchecked+=key else{checked+=key;have.forEach{found.getOrPut(it){mutableListOf()}+=key}}
        }
        return EpisodeInventory(found,checked,unchecked)
    }
    suspend fun calendar(profile:String,from:LocalDate,until:LocalDate,today:LocalDate,series:List<String>,observed:(Media)->Set<EpisodeKey>?):List<CalendarEntry>{
        val a=dayMillis(from);val b=dayMillis(until)
        val episodes=dao.calendarEpisodes(a,b,series).map{CalendarEpisode(it.ref,it.series,EpisodeKey(it.season,it.number),it.title,releaseDay(it.releaseDate))}
        val rows=dao.calendarTitles(profile,a,b).mapNotNull{r->runCatching{ExternalEntry(r.ref,r.kind,r.title,r.titleKey,r.year,r.releaseDate,Availability.valueOf(r.state))}.getOrNull()}
        return calendarEntries(rows,episodes,episodes.map{it.ref}.distinct().associateWith{inventory(it,observed)},today)
    }
    suspend fun due(refs:List<String>):List<String>{
        val known=refs.chunked(400).flatMap{dao.schedules(it)}.associateBy{it.ref};val now=clock()
        return refs.filter{ref->val s=known[ref] ?: return@filter true
            now-s.attemptedAt>=(if(s.problem.isNotBlank())RETRY else if(s.ended)ENDED else DAY)}
    }
    suspend fun prune(){dao.prune(clock()-60*DAY);dao.pruneEpisodes()}
    companion object{
        const val MAX_FOLLOWED=200
        private const val DAY=86_400_000L
        private const val ENDED=30*DAY
        private const val RETRY=6*3_600_000L
    }
}
internal object Schedules{
    @Volatile private var instance:ScheduleEngine?=null
    fun engine(context:Context):ScheduleEngine=instance ?: synchronized(this){instance ?: context.applicationContext.let{app->
        ScheduleEngine(CatalogDb.open(app),MetadataCacheDb.get(app),Store(app).catalogCrypto(),Collections.engine(app)).also{instance=it}}}
    fun automatic(context:Context,profile:ProfileContext)=profilePrefs(context,"discovery",profile).getBoolean("follow",false)
    fun setAutomatic(context:Context,profile:ProfileContext,value:Boolean){profilePrefs(context,"discovery",profile).edit().putBoolean("follow",value).apply()}
    /** One request for one series. Returns what went wrong, or null. */
    suspend fun refresh(context:Context,ref:String,priority:Int):String?{
        val engine=engine(context)
        val item=withContext(Dispatchers.IO){Collections.engine(context).title(ref)}?.item?.takeIf{it.kind=="SERIES"} ?: return tr("Deze serie is niet bekend.")
        var postponed=false
        val problem=try{
            var done=false
            ProcessTrace.awaitExecution()
            PriorityExecution.run(priority){ProcessTrace.run(TraceTask("episodes:$ref","P$priority",TraceType.METADATA,item.title),tr("Afleveringen ophalen"),{ok:Boolean->(if(ok)TraceResult.SUCCESS else TraceResult.FAILED) to if(ok)tr("Afleveringen bijgewerkt") else tr("Afleveringen niet bijgewerkt")}){
                val schedule=Collections.request(context){it.episodes(item.namespace,item.externalId,Collections.language(context))}
                withContext(Dispatchers.IO){engine.publish(ref,schedule)}
                done=true;true
            }}
            if(done)null else{postponed=priority>=2;tr("Vernieuwen is uitgesteld.")}
        }catch(e:TimeoutCancellationException){listProblem(e)}catch(e:CancellationException){throw e}catch(e:Exception){if((e as? MetadataServiceError)?.status==W.INVALID)tr("De bron kent deze serie niet.") else listProblem(e)}
        // Stepping aside for what is on screen is no failure: the series stays due.
        if(problem!=null && !postponed)withContext(Dispatchers.IO){engine.failed(ref,problem)}
        return problem
    }
    /** Off until the user turns it on. Then at most one series at a time while StreamCore is on screen. */
    suspend fun run(context:Context){
        withContext(Dispatchers.IO){engine(context).prune()}
        while(currentCoroutineContext().isActive){
            delay(12_000)
            try{
                val profile=withContext(Dispatchers.IO){LocalProfiles(context).read().active}
                if(!automatic(context,profile) || ProcessTrace.executionPaused.value || withContext(Dispatchers.IO){Collections.extension(context)}==null)continue
                val due=withContext(Dispatchers.IO){engine(context).let{it.due(it.followed(profile.id))}}
                for(ref in due){
                    if(!automatic(context,profile))break
                    val problem=refresh(context,ref,2)
                    // The source or the extension is away: the rest can wait as well.
                    if(problem!=null)break
                    delay(4000)
                }
                delay(30*60_000L)
            }catch(e:CancellationException){throw e}catch(_:Exception){delay(60_000)}
        }
    }
}
