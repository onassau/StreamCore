package nl.streamcore

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.withLock
import nl.streamcore.ipc.*
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import nl.streamcore.ipc.MetadataWire as W

/** [rank] orders the well-known series of an extension; UNRANKED was found through a film. [sealed] holds its origin. */
@Entity(tableName="external_series")
data class ExternalSeriesRow(@PrimaryKey val key:String,val rank:Int,val title:String,val description:String,val note:String,val attribution:String,
    val language:String,val complete:Boolean,val fetchedAt:Long,val attemptedAt:Long,val sealed:ByteArray)
/** [position]: order of release. [story]: order of the story, null when unknown. */
@Entity(tableName="external_series_item",primaryKeys=["seriesKey","ref"],indices=[Index(value=["ref"])])
data class ExternalSeriesItemRow(val seriesKey:String,val ref:String,val position:Int,val story:Int?,val label:String)
/** A film that was asked for and is in no series, or in no other one, so opening it again costs nothing. */
@Entity(tableName="external_series_check")
data class ExternalSeriesCheckRow(@PrimaryKey val ref:String,val checkedAt:Long)
/** What a profile changed in the contents of a series: a film that was added, or one that was left out. Nothing that is fetched ever writes here. */
@Entity(tableName="external_series_edit",primaryKeys=["profile","seriesKey","ref"],indices=[Index(value=["ref"])])
data class SeriesEditRow(val profile:String,val seriesKey:String,val ref:String,val added:Boolean,val editedAt:Long)
data class SeriesItemView(val seriesKey:String,val position:Int,val story:Int?,val label:String,val ref:String,val kind:String,val title:String,val titleKey:String,
    val year:Int?,val releaseDate:Long?,val state:String,val updatedAt:Long,val sealed:ByteArray)
/** One series that holds a film. */
data class SeriesPlace(val seriesKey:String,val rank:Int)
data class SeriesLinkView(val ref:String,val source:String,val id:String)

@Dao interface FilmSeriesDao{
    @Query("SELECT * FROM external_series WHERE `key`=:key") suspend fun series(key:String):ExternalSeriesRow?
    @Query("SELECT * FROM external_series WHERE fetchedAt>0 ORDER BY rank,title COLLATE NOCASE") suspend fun known():List<ExternalSeriesRow>
    @Query("SELECT * FROM external_series") suspend fun all():List<ExternalSeriesRow>
    /** A future film or one whose release crossed the last fetch; undated announcements stay eligible. */
    @Query("SELECT DISTINCT i.seriesKey FROM external_series_item i JOIN external_title t ON t.ref=i.ref JOIN external_series s ON s.`key`=i.seriesKey WHERE (t.releaseDate IS NULL AND t.state='SOON') OR t.releaseDate>s.fetchedAt") suspend fun announcedSeries():List<String>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(row:ExternalSeriesRow)
    @Query("UPDATE external_series SET attemptedAt=:at WHERE `key`=:key") suspend fun attempted(key:String,at:Long)
    /** Shown as before, and read again at the next opportunity. */
    @Query("UPDATE external_series SET fetchedAt=1,attemptedAt=0 WHERE fetchedAt>1 AND `key` IN (:keys)") suspend fun expire(keys:List<String>)
    /** 0 is never read and 1 is waiting for new contents; both are fetched first. */
    @Query("DELETE FROM external_series_item WHERE seriesKey IN (SELECT `key` FROM external_series WHERE fetchedAt>1 AND fetchedAt<:before)") suspend fun expireItems(before:Long)
    @Query("UPDATE external_series SET fetchedAt=0,attemptedAt=0,description='',note='' WHERE fetchedAt>1 AND fetchedAt<:before") suspend fun expireSeries(before:Long)
    @Query("DELETE FROM external_series_item WHERE seriesKey=:key") suspend fun clearItems(key:String)
    @Query("UPDATE external_series_item SET seriesKey=:to WHERE seriesKey=:from") suspend fun moveItems(from:String,to:String)
    @Query("DELETE FROM external_series WHERE `key`=:key") suspend fun remove(key:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putItems(rows:List<ExternalSeriesItemRow>)
    @Query("SELECT i.seriesKey,i.position,i.story,i.label,t.ref,t.kind,t.title,t.titleKey,t.year,t.releaseDate,t.state,t.updatedAt,t.sealed FROM external_series_item i JOIN external_title t ON t.ref=i.ref ORDER BY i.seriesKey,i.position") suspend fun items():List<SeriesItemView>
    @Query("SELECT DISTINCT l.ref,l.source,l.id FROM (SELECT ref FROM external_series_item UNION SELECT ref FROM external_series_edit WHERE added=1) i JOIN external_link l ON l.ref=i.ref WHERE l.confirmed=1 ORDER BY l.source,l.id") suspend fun links():List<SeriesLinkView>
    @Query("SELECT i.seriesKey,s.rank FROM external_series_item i JOIN external_series s ON s.`key`=i.seriesKey WHERE i.ref=:ref ORDER BY s.rank,i.seriesKey") suspend fun seriesOf(ref:String):List<SeriesPlace>
    @Query("SELECT l.ref FROM external_link l JOIN (SELECT ref FROM external_series_item UNION SELECT ref FROM external_series_edit WHERE added=1) i ON i.ref=l.ref WHERE l.confirmed=1 AND l.source=:source AND l.id=:id LIMIT 1") suspend fun refOf(source:String,id:String):String?
    @Query("SELECT * FROM external_series_edit WHERE profile=:profile") suspend fun edits(profile:String):List<SeriesEditRow>
    @Query("SELECT e.seriesKey,0 AS position,NULL AS story,'' AS label,t.ref,t.kind,t.title,t.titleKey,t.year,t.releaseDate,t.state,t.updatedAt,t.sealed FROM external_series_edit e JOIN external_title t ON t.ref=e.ref WHERE e.profile=:profile AND e.added=1 ORDER BY e.editedAt") suspend fun addedItems(profile:String):List<SeriesItemView>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putEdit(row:SeriesEditRow)
    @Query("DELETE FROM external_series_edit WHERE profile=:profile AND seriesKey=:key AND ref=:ref") suspend fun removeEdit(profile:String,key:String,ref:String)
    @Query("DELETE FROM external_series_edit WHERE profile=:profile AND seriesKey=:key") suspend fun clearEdits(profile:String,key:String)
    @Query("SELECT COUNT(*) FROM external_series_item WHERE seriesKey=:key AND ref=:ref") suspend fun holds(key:String,ref:String):Int
    /** What was already changed under the new key stays. */
    @Query("INSERT OR IGNORE INTO external_series_edit SELECT profile,:to,ref,added,editedAt FROM external_series_edit WHERE seriesKey=:from") suspend fun copyEdits(from:String,to:String)
    @Query("DELETE FROM external_series_edit WHERE seriesKey=:key") suspend fun dropEdits(key:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun checked(row:ExternalSeriesCheckRow)
    @Query("SELECT checkedAt FROM external_series_check WHERE ref=:ref") suspend fun checkedAt(ref:String):Long?
    @Query("DELETE FROM external_series_check WHERE checkedAt<:before") suspend fun pruneChecks(before:Long)
}
/** Tables only: nothing existing is read, changed or removed. */
internal val FILM_SERIES_MIGRATION=object:Migration(18,19){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("CREATE TABLE IF NOT EXISTS external_series (`key` TEXT NOT NULL,rank INTEGER NOT NULL,title TEXT NOT NULL,description TEXT NOT NULL,note TEXT NOT NULL,attribution TEXT NOT NULL,language TEXT NOT NULL,complete INTEGER NOT NULL,fetchedAt INTEGER NOT NULL,attemptedAt INTEGER NOT NULL,sealed BLOB NOT NULL,PRIMARY KEY(`key`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS external_series_item (seriesKey TEXT NOT NULL,ref TEXT NOT NULL,position INTEGER NOT NULL,story INTEGER,label TEXT NOT NULL,PRIMARY KEY(seriesKey,ref))")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_external_series_item_ref ON external_series_item(ref)")
        db.execSQL("CREATE TABLE IF NOT EXISTS external_series_check (ref TEXT NOT NULL,checkedAt INTEGER NOT NULL,PRIMARY KEY(ref))")
    }
}

/** One table more. */
internal val SERIES_EDIT_MIGRATION=object:Migration(19,20){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("CREATE TABLE IF NOT EXISTS external_series_edit (profile TEXT NOT NULL,seriesKey TEXT NOT NULL,ref TEXT NOT NULL,added INTEGER NOT NULL,editedAt INTEGER NOT NULL,PRIMARY KEY(profile,seriesKey,ref))")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_external_series_edit_ref ON external_series_edit(ref)")
    }
}

// --- what the screens show -------------------------------------------------------------------------------------
/** One film of a series. [links] are the physical items of its bundle, empty when it is not in the catalog. */
internal data class SeriesFilm(val entry:ExternalEntry,val position:Int,val story:Int?,val label:String="",val rating:Double?=null,val votes:Int?=null,
    val genres:List<String> = emptyList(),val backdrop:Boolean=false,val links:List<PhysicalCatalogKey> = emptyList()){
    val ref get()=entry.ref
    val available get()=links.isNotEmpty()
    /** The catalog has a title like this, but nothing that proves it is this film. */
    val possible get()=!available && entry.state==Availability.POSSIBLE
    fun upcoming(now:Long=System.currentTimeMillis())=entry.releaseDate?.let{it>now} ?: (entry.state==Availability.SOON)
}
internal enum class SeriesOrder(private val nl:String){RELEASE("Op jaartal"),STORY("Tijdlijn"),OWN("Mijn volgorde");val label get()=tr(nl)}
internal data class FilmSeries(val key:String,val title:String,val description:String,val rank:Int,val note:String,val attribution:String,val films:List<SeriesFilm>,
    /** Left out by this profile, and what it added. Both are already applied to [films]. */
    val removed:List<SeriesFilm> = emptyList(),val added:Set<String> = emptySet()){
    val hasStory get()=films.any{it.story!=null}
    /** Films without a known place in the story keep their order of release, at the end. */
    fun ordered(order:SeriesOrder)=if(order!=SeriesOrder.STORY || !hasStory)films.sortedBy{it.position} else films.sortedWith(compareBy({it.story ?: Int.MAX_VALUE},{it.position}))
    val unplaced get()=if(hasStory)films.count{it.story==null} else 0
    val available get()=films.count{it.available}
    val average:Double? get()=films.mapNotNull{it.rating}.takeIf{it.isNotEmpty()}?.average()
    /** Votes per film, so a long series does not win on its length alone. */
    val reach get()=films.mapNotNull{it.votes}.takeIf{it.isNotEmpty()}?.average()?.toInt() ?: 0
    /** All votes together: how well known the series is as a whole. */
    val fame get()=films.sumOf{(it.votes ?: 0).toLong()}
    val genres get()=films.flatMap{it.genres}.groupingBy{it}.eachCount().entries.sortedByDescending{it.value}.map{it.key}
    val years get()=films.mapNotNull{it.entry.year}.let{if(it.isEmpty())"" else if(it.min()==it.max())it.min().toString() else "${it.min()}–${it.max()}"}
    /** The best known film with a wide picture stands for the series; one that can be played comes first. */
    val cover get()=(films.filter{it.backdrop}.ifEmpty{films}).maxWithOrNull(compareBy<SeriesFilm>{it.available}.thenBy{it.votes ?: 0})
    val newest get()=films.mapNotNull{it.entry.releaseDate}.maxOrNull() ?: 0L
    companion object{const val UNRANKED=1_000_000}
}
/**
 * The series as this profile changed it. An added film gets the place of its release, behind the last film that is not newer;
 * the others keep the order they have. A film that the source adds later is there once, and one that was left out stays out.
 */
internal fun editedSeries(s:FilmSeries,added:List<SeriesFilm>,removed:Set<String>):FilmSeries{
    val extra=added.filter{a->s.films.none{it.ref==a.ref}}.distinctBy{it.ref}
    if(extra.isEmpty() && s.films.none{it.ref in removed})return s
    val list=s.films.sortedBy{it.position}.toMutableList()
    fun after(a:SeriesFilm,b:SeriesFilm):Boolean{
        val x=a.entry.releaseDate;val y=b.entry.releaseDate
        return if(x!=null && y!=null)x>=y else (a.entry.year ?: Int.MAX_VALUE)>=(b.entry.year ?: Int.MAX_VALUE)
    }
    for(a in extra)list.add(list.indexOfLast{after(a,it)}+1,a)
    val (out,kept)=list.partition{it.ref in removed}
    return s.copy(films=kept.mapIndexed{i,f->f.copy(position=i)},removed=out,added=extra.mapTo(HashSet()){it.ref})
}
/** Films of other collections that share a film with this one: the most likely ones to be missing. */
internal fun relatedFilms(s:FilmSeries,all:List<FilmSeries>,limit:Int=12):List<SeriesFilm>{
    val known=(s.films+s.removed).mapTo(HashSet()){it.ref}
    return all.filter{o->o.key!=s.key && o.films.any{it.ref in known}}.sortedBy{it.films.size}.flatMap{it.films}.filter{it.ref !in known}.distinctBy{it.ref}.take(limit)
}
/**
 * Every collection that holds this film, the best known first. A larger collection is never behind a part of it, also when
 * votes are missing: a film without votes counts as zero in both, and with equal votes the number of films decides.
 */
internal fun collectionsOf(ref:String,all:List<FilmSeries>)=all.filter{s->s.films.any{it.ref==ref}}
    .sortedWith(compareByDescending<FilmSeries>{it.fame}.thenByDescending{it.films.size}.thenBy{it.rank}.thenBy{it.title}.thenBy{it.key})
internal data class SeriesProgress(val total:Int,val released:Int,val available:Int,val seen:Int,val next:SeriesFilm?){
    val fraction get()=if(released==0)0f else (seen.toFloat()/released).coerceIn(0f,1f)
    val finished get()=released in 1..seen
    val completeCatalog get()=released in 1..available
    fun label()=tr("{0} van {1} beschikbaar",available,total)+if(seen>0)tr(" · {0} gezien",seen) else ""
}
internal fun seriesProgress(s:FilmSeries,seen:Set<PhysicalCatalogKey>,order:SeriesOrder=SeriesOrder.RELEASE,now:Long=System.currentTimeMillis(),films:List<SeriesFilm> =s.ordered(order)):SeriesProgress{
    val watched=if(seen.isEmpty())emptySet() else s.films.filter{f->f.links.any{it in seen}}.map{it.ref}.toSet()
    // A film that can be watched has been released, whatever the registered date says.
    val released=s.films.count{it.available || !it.upcoming(now)}
    return SeriesProgress(s.films.size,released,s.available,watched.size,films.firstOrNull{it.available && it.ref !in watched})
}
internal enum class SeriesSort(private val nl:String){POPULAR("Populairste"),RATING("Hoogste cijfer"),FILMS("Meeste films"),PROGRESS("Verst gevorderd"),NEWEST("Nieuwste film"),TITLE("Titel A–Z");val label get()=tr(nl)}
internal enum class SeriesWatch(private val nl:String){ALL("Alles"),STARTED("Begonnen"),FRESH("Nog niet begonnen"),FINISHED("Uitgekeken");val label get()=tr(nl)}
internal data class SeriesFilter(val query:String="",val minFilms:Int=0,val minRating:Double=0.0,val popular:Boolean=false,val complete:Boolean=false,val inCatalog:Boolean=false,
    val story:Boolean=false,val watch:SeriesWatch=SeriesWatch.ALL,val genre:String="",val sort:SeriesSort=SeriesSort.POPULAR){
    val active get()=copy(query="",sort=SeriesSort.POPULAR)!=SeriesFilter()
    companion object{const val POPULAR_REACH=5000}
}
internal fun filterSeries(all:List<FilmSeries>,seen:Set<PhysicalCatalogKey>,f:SeriesFilter,now:Long=System.currentTimeMillis()):List<FilmSeries>{
    val kept=all.map{it to seriesProgress(it,seen,now=now)}.filter{(s,p)->
        s.films.size>=f.minFilms && (f.minRating<=0.0 || (s.average ?: 0.0)>=f.minRating) && (!f.popular || s.reach>=SeriesFilter.POPULAR_REACH) &&
            (!f.complete || p.completeCatalog) && (!f.inCatalog || p.available>0) && (!f.story || s.hasStory) && (f.genre.isBlank() || f.genre in s.genres) &&
            when(f.watch){SeriesWatch.ALL->true;SeriesWatch.STARTED->p.seen>0 && !p.finished;SeriesWatch.FRESH->p.seen==0;SeriesWatch.FINISHED->p.finished} && matchesSeries(s,f.query)
    }
    return when(f.sort){
        SeriesSort.POPULAR->kept.sortedWith(compareBy({it.first.rank},{-it.first.reach}))
        SeriesSort.RATING->kept.sortedByDescending{it.first.average ?: 0.0}
        SeriesSort.FILMS->kept.sortedByDescending{it.first.films.size}
        SeriesSort.PROGRESS->kept.sortedWith(compareByDescending<Pair<FilmSeries,SeriesProgress>>{it.second.fraction}.thenBy{it.first.rank})
        SeriesSort.NEWEST->kept.sortedByDescending{it.first.newest}
        SeriesSort.TITLE->kept.sortedBy{it.first.title.lowercase(Locale.ROOT)}
    }.map{it.first}
}
internal fun matchesSeries(s:FilmSeries,query:String)=query.isBlank() || SearchNormalizer.matches(query,s.title) || s.films.any{SearchNormalizer.matches(query,it.entry.title)}
internal const val SERIES_RAIL="s:series"
internal const val SERIES_RAIL_LIMIT=20
/** Only series with something to watch, and a single loose film comes after a real set. */
internal fun seriesRail(all:List<FilmSeries>,search:String=""):CatalogRail?{
    val shown=all.filter{it.available>0 && matchesSeries(it,search)}.sortedBy{if(it.available>1)0 else 1}
    return if(shown.isEmpty())null else CatalogRail(tr("Collecties"),emptyList(),SERIES_RAIL,note=if(shown.size==1)tr("1 filmreeks met je voortgang") else tr("{0} filmreeksen met je voortgang",shown.size),series=shown)
}

// --- storage ---------------------------------------------------------------------------------------------------
/**
 * Film series on top of the titles, links and availability that lists already use; there is no second matcher.
 * [moved] hears the old and new key of a series that went to another extension, for choices kept outside the catalog.
 */
internal class SeriesLibrary(private val db:CatalogDb,private val crypto:CatalogCrypto,private val engine:CollectionEngine,private val moved:(String,String)->Unit={_,_->},private val clock:()->Long=System::currentTimeMillis){
    val dao=db.filmSeries()
    fun key(extension:String,id:String)=crypto.identityToken("external-series-v1",extension,id)
    private fun seal(key:String,extension:String,id:String)=crypto.seal("external-series:$key",JSONObject().put("extension",extension).put("id",id).toString())
    /** Extension and reference. */
    fun origin(row:ExternalSeriesRow):Pair<String,String>?=runCatching{JSONObject(crypto.open("external-series:${row.key}",row.sealed)).let{it.getString("extension") to it.getString("id")}}.getOrNull()
    /**
     * One extension is in use at a time, so a series that another one stored under the same id continues here instead of
     * standing next to it. Its contents stay visible and are read again first. Runs inside a transaction.
     */
    private suspend fun adopt(extension:String,ids:Set<String>):List<Pair<String,String>>{
        val others=dao.all().mapNotNull{r->origin(r)?.takeIf{it.first!=extension && it.second in ids}?.let{r to it.second}}
        return others.sortedByDescending{it.first.fetchedAt}.map{(row,id)->
            val k=key(extension,id);val here=dao.series(k)
            if((here?.fetchedAt ?: 0L)>0L || row.fetchedAt<=0L)dao.clearItems(row.key)
            else{
                dao.clearItems(k);dao.moveItems(row.key,k)
                dao.put(row.copy(key=k,rank=here?.rank ?: row.rank,fetchedAt=1L,attemptedAt=0L,sealed=seal(k,extension,id)))
            }
            dao.copyEdits(row.key,k);dao.dropEdits(row.key)
            dao.remove(row.key);row.key to k
        }
    }
    /** The overview only decides which series are wanted and their rank; known contents stay. */
    suspend fun storeIndex(extension:String,refs:List<ExternalSeriesRef>,language:String)=db.withTransaction{
        val adopted=adopt(extension,refs.mapTo(HashSet()){it.id})
        val old=dao.all().associateBy{it.key}
        val wanted=refs.mapIndexed{i,r->key(extension,r.id) to (i to r)}.toMap()
        for((k,v) in wanted){
            val (rank,ref)=v;val before=old[k]
            if(before==null)dao.put(ExternalSeriesRow(k,rank,ref.title,"","","",language,true,0L,0L,seal(k,extension,ref.id)))
            else if(before.rank!=rank)dao.put(before.copy(rank=rank))
        }
        for(row in old.values)if(row.key !in wanted && row.rank!=FilmSeries.UNRANKED && origin(row)?.first==extension)dao.put(row.copy(rank=FilmSeries.UNRANKED))
        adopted
    }.forEach{(from,to)->moved(from,to)}
    suspend fun store(extension:String,s:ExternalSeries,language:String):String{
        require(s.valid());val k=key(extension,s.id)
        val (refs,adopted)=db.withTransaction{
            val adopted=if(dao.series(k)==null)adopt(extension,setOf(s.id)) else emptyList()
            val story=s.timeline.withIndex().associate{it.value.externalId to (it.index to it.value.label)}
            val refs=engine.putTitles(s.items)
            val now=clock()
            dao.clearItems(k)
            dao.putItems(s.items.mapIndexed{i,item->ExternalSeriesItemRow(k,refs[i],i,story[item.externalId]?.first,story[item.externalId]?.second.orEmpty())})
            dao.put(ExternalSeriesRow(k,dao.series(k)?.rank ?: FilmSeries.UNRANKED,s.title,s.description,s.note,s.attribution,language,s.complete,now,now,seal(k,extension,s.id)))
            refs to adopted
        }
        adopted.forEach{(from,to)->moved(from,to)}
        engine.resolve(refs)
        return k
    }
    /** Series whose mark differs from the last time are read again. Returns the marks to remember. */
    suspend fun changed(extension:String,marks:Map<String,String>,before:Map<String,String>):Map<String,String>{
        val now=marks.mapKeys{key(extension,it.key)}
        now.filter{(k,v)->before[k]!=v}.keys.chunked(200).forEach{dao.expire(it)}
        return now
    }
    /** Never read before or changed first, then announced titles older than [age]; null leaves complete series as they are. An incomplete answer is tried again after a day. */
    suspend fun due(extension:String,language:String,limit:Int,age:Long?=WEEK):List<Pair<ExternalSeriesRow,String>>{
        val now=clock()
        val announcements=if(age!=null)dao.announcedSeries().toSet() else emptySet()
        return dao.all().filter{r->(now-r.attemptedAt !in 0L..RETRY) && (r.fetchedAt<=1L || r.language!=language || if(r.complete)age!=null && r.key in announcements && now-r.fetchedAt !in 0L..age else now-r.fetchedAt !in 0L..DAY)}
            .sortedWith(compareBy({if(it.fetchedAt<=1L)0 else 1},{it.rank},{it.fetchedAt})).mapNotNull{r->origin(r)?.takeIf{it.first==extension}?.let{r to it.second}}.take(limit)
    }
    private class Known(val updatedAt:Long,val rating:Double?,val votes:Int?,val genres:List<String>,val backdrop:Boolean)
    private val opened=java.util.concurrent.ConcurrentHashMap<String,Known>()
    /** With what [profile] changed, or as the extension tells it. */
    suspend fun read(profile:String?=null):List<FilmSeries>{
        val rows=dao.known();if(rows.isEmpty())return emptyList()
        val links=dao.links().groupBy({it.ref},{PhysicalCatalogKey(it.source,it.id)})
        fun film(v:SeriesItemView):SeriesFilm{
            val more=opened[v.ref]?.takeIf{it.updatedAt==v.updatedAt} ?: (runCatching{ListsCodec.item(JSONObject(crypto.open("external-title:${v.ref}",v.sealed)))}.getOrNull()
                .let{Known(v.updatedAt,it?.rating,it?.votes,it?.genres.orEmpty(),it?.backdrop!=null)}).also{opened[v.ref]=it}
            val state=runCatching{Availability.valueOf(v.state)}.getOrDefault(Availability.MISSING)
            return SeriesFilm(ExternalEntry(v.ref,v.kind,v.title,v.titleKey,v.year,v.releaseDate,state),v.position,v.story,v.label,more.rating,more.votes,more.genres,more.backdrop,links[v.ref].orEmpty())
        }
        val films=dao.items().groupBy({it.seriesKey},::film)
        val added=if(profile==null)emptyMap() else dao.addedItems(profile).groupBy({it.seriesKey},::film)
        val removed=if(profile==null)emptyMap() else dao.edits(profile).filter{!it.added}.groupBy({it.seriesKey},{it.ref})
        return rows.mapNotNull{r->films[r.key]?.takeIf{it.size>1}?.let{editedSeries(FilmSeries(r.key,r.title,r.description,r.rank,r.note,r.attribution,it),added[r.key].orEmpty(),removed[r.key].orEmpty().toSet())}?.takeIf{it.films.isNotEmpty()}}
    }
    /** Puts a film in or leaves it out, for one profile. Undoing an earlier change leaves nothing behind. */
    suspend fun edit(profile:String,key:String,ref:String,present:Boolean)=db.withTransaction{
        if((dao.holds(key,ref)>0)==present)dao.removeEdit(profile,key,ref) else dao.putEdit(SeriesEditRow(profile,key,ref,present,clock()))
    }
    /** A film that was found by searching. */
    suspend fun add(profile:String,key:String,item:ExternalListItem){
        require(item.valid() && item.kind=="MOVIE")
        val ref=db.withTransaction{val ref=engine.keep(item);edit(profile,key,ref,true);ref}
        engine.resolve(listOf(ref))
    }
    fun ref(film:SharedFilm)=crypto.externalRef(film.namespace,"MOVIE",film.id)
    /** What the extension told about these films. */
    suspend fun items(refs:List<String>):List<Pair<String,ExternalListItem>> = db.collections().titles(refs).mapNotNull{t->runCatching{t.ref to ListsCodec.item(JSONObject(crypto.open("external-title:${t.ref}",t.sealed)))}.getOrNull()}
    /** All changes of a series at once, as another device made them. */
    suspend fun replace(profile:String,key:String,state:SharedSeries){
        val refs=db.withTransaction{
            dao.clearEdits(profile,key);val now=clock()
            state.removed.forEach{dao.putEdit(SeriesEditRow(profile,key,ref(it),false,now))}
            // What is known here already stays as it is.
            state.added.map{item->engine.ref(item).also{if(db.collections().titles(listOf(it)).isEmpty())engine.keep(item);dao.putEdit(SeriesEditRow(profile,key,it,true,now))}}
        }
        if(refs.isNotEmpty())engine.resolve(refs)
    }
    /** The films as the extension tells them again. The own order is a separate choice and stays. */
    suspend fun restore(profile:String,key:String)=dao.clearEdits(profile,key)
    fun observe(profile:String?=null):Flow<List<FilmSeries>> =db.invalidationTracker.createFlow("external_series","external_series_item","external_series_edit","external_title","external_link").conflate().map{read(profile)}.onEach{delay(400)}
    /** The card of a film: the version that was started, otherwise the first that a current source still offers. */
    suspend fun media(film:SeriesFilm,sources:List<String>,prefer:Set<PhysicalCatalogKey> =emptySet()):Media?{
        for(l in film.links.filter{it.source in sources}.sortedBy{if(it in prefer)0 else 1})db.catalog().playableRow(l.source,film.entry.kind,l.id)?.let{return crypto.media(it)}
        return null
    }
    companion object{
        const val DAY=86_400_000L
        const val WEEK=7*DAY
        const val RETRY=30*60_000L
    }
}

/** Process-wide access. The extension knows which series exist; everything about the catalog is decided here. */
internal object SeriesSync{
    @Volatile private var instance:SeriesLibrary?=null
    fun library(context:Context):SeriesLibrary=instance ?: synchronized(this){instance ?: context.applicationContext.let{app->
        SeriesLibrary(CatalogDb.open(app),Store(app).catalogCrypto(),Collections.engine(app),{from,to->SeriesOwnOrders.move(app,from,to);SeriesShare.move(app,from,to)}).also{instance=it}}}
    private fun prefs(context:Context)=context.getSharedPreferences("film_series_v1",Context.MODE_PRIVATE)
    fun order(context:Context,profile:ProfileContext)=runCatching{SeriesOrder.valueOf(profilePrefs(context,"discovery",profile).getString("series-order",null).orEmpty())}.getOrNull()?.takeIf{it!=SeriesOrder.OWN} ?: SeriesOrder.RELEASE
    fun setOrder(context:Context,profile:ProfileContext,value:SeriesOrder){profilePrefs(context,"discovery",profile).edit().putString("series-order",value.name).apply()}

    fun check(context:Context)=runCatching{SeriesCheck.valueOf(prefs(context).getString("check",null).orEmpty())}.getOrDefault(SeriesCheck.WEEKLY)
    fun check(context:Context,value:SeriesCheck){prefs(context).edit().putString("check",value.name).apply()}
    /** When the list of series was last read; 0 when that still has to happen. */
    fun checkedAt(context:Context)=prefs(context).getLong("at",0L)
    /** Everything again at the next pass, whatever the interval says. */
    suspend fun checkNow(context:Context){library(context).dao.let{d->d.all().map{it.key}.chunked(200).forEach{d.expire(it)}};prefs(context).edit().putLong("at",0L).apply()}
    private fun marks(raw:String?)=runCatching{JSONObject(raw ?: "{}").let{o->o.keys().asSequence().associateWith{o.getString(it)}}}.getOrDefault(emptyMap())

    /** The film as a stored series already links to it, or as its own metadata identifies it. */
    suspend fun film(context:Context,media:Media,record:MetadataRecord?):String?=withContext(Dispatchers.IO){
        library(context).dao.refOf(media.source,media.id) ?: record?.takeIf{it.kind=="MOVIE"}?.let{Store(context).catalogCrypto().externalRef(it.provider,it.kind,it.externalId)}
    }
    /**
     * Asks the extension for the series of a film that is in none yet. A film of a well-known series can also be in a smaller
     * collection of its own; that is the second question. Each at most once per month, and only what is not stored already.
     */
    suspend fun discover(context:Context,ref:String,record:MetadataRecord){
        if(record.kind!="MOVIE")return
        val library=library(context)
        while(true){
            val own=withContext(Dispatchers.IO){seriesQuestion(library.dao.seriesOf(ref),prefs(context).getBoolean("own",false),library.dao.checkedAt(ref),System.currentTimeMillis())} ?: return
            val extension=withContext(Dispatchers.IO){Collections.extension(context)} ?: return
            val language=Collections.language(context)
            val series=Collections.request(context){it.seriesOf(record.provider,record.externalId,language,own)}
            withContext(Dispatchers.IO){
                if(series!=null)library.store(extension.component.packageName,series,language)
                if(own || series==null)library.dao.checked(ExternalSeriesCheckRow(ref,System.currentTimeMillis()))
            }
            if(own || series==null)return
        }
    }
    /** False: which series is it in. True: which collection of its own does it have besides the well-known one. Null: nothing to ask. */
    internal fun seriesQuestion(places:List<SeriesPlace>,supported:Boolean,checkedAt:Long?,now:Long):Boolean?=when{
        checkedAt!=null && now-checkedAt in 0L..30*SeriesLibrary.DAY->null
        places.isEmpty()->false
        supported && places.none{it.rank==FilmSeries.UNRANKED}->true
        else->null
    }
    /** While StreamCore is on screen: contents of every series first, then the details of the films that can be played. */
    suspend fun run(context:Context)=coroutineScope{
        withContext(Dispatchers.IO){library(context).dao.pruneChecks(System.currentTimeMillis()-60*SeriesLibrary.DAY)}
        delay(3000)
        launch{complete(context)}
        while(isActive){
            val again=try{pass(context)}catch(e:TimeoutCancellationException){60_000L}catch(e:CancellationException){throw e}
                catch(e:MetadataServiceError){if(e.status==W.RATE_LIMIT)e.retrySeconds.coerceIn(5L,3600L)*1000L else 60_000L}catch(_:Exception){60_000L}
            delay(again)
        }
    }
    private suspend fun pass(context:Context):Long{
        if(ProcessTrace.executionPaused.value)return 5000L
        val choice=withContext(Dispatchers.IO){Collections.extension(context)} ?: return 30_000L
        val library=library(context);val language=Collections.language(context);val name=choice.component.packageName
        val stamp="$INDEX:$name:"+withContext(Dispatchers.IO){runCatching{context.packageManager.getPackageInfo(name,0).longVersionCode}.getOrDefault(0L)}
        val prefs=prefs(context)
        val check=check(context);val at=prefs.getLong("at",0L)
        // Reading the list is one local question to the extension, so a changed order is noticed within a day.
        if(prefs.getString("stamp",null)!=stamp || at==0L || check!=SeriesCheck.OFF && System.currentTimeMillis()-at !in 0L..(if(check==SeriesCheck.MONTHLY)check.days else 1)*SeriesLibrary.DAY){
            val (refs,revisions,own)=try{Collections.request(context){it.seriesOverview(language)}}
                // An older extension: nothing to do until it is updated.
                catch(e:MetadataServiceError){if(e.status!=W.INCOMPATIBLE)throw e;SeriesOverview(emptyList(),emptyMap(),false)}
            val known=withContext(Dispatchers.IO){library.storeIndex(name,refs,language);library.changed(name,revisions,marks(prefs.getString("marks",null)))}
            prefs.edit().putString("marks",JSONObject(known).toString()).putBoolean("own",own).putString("stamp",stamp).putLong("at",System.currentTimeMillis()).apply()
        }
        SeriesShare.settle(context)
        val due=withContext(Dispatchers.IO){library.due(name,language,BATCH,check.days.takeIf{it>0}?.times(SeriesLibrary.DAY) ?: MetadataRetention.REFRESH)}
        if(due.isEmpty())return 60_000L
        // One connection for the whole batch; the extension itself paces its requests.
        Collections.request(context){client->
            for((row,id) in due){
                while(!PriorityExecution.allowed(2)){currentCoroutineContext().ensureActive();delay(150)}
                PriorityExecution.run(2){ProcessTrace.run(TraceTask("series:${row.key}","P2",TraceType.METADATA,row.title),tr("Filmreeks ophalen"),{ok:Boolean->(if(ok)TraceResult.SUCCESS else TraceResult.FAILED) to if(ok)tr("Filmreeks bijgewerkt") else tr("Filmreeks niet bijgewerkt")}){
                    try{
                        val series=client.series(id,language)
                        withContext(Dispatchers.IO){if(series==null)library.dao.attempted(row.key,System.currentTimeMillis()) else library.store(name,series,language)}
                        series!=null
                    }catch(e:MetadataServiceError){
                        // One series that cannot be read does not hold up the others; a limit or refusal does.
                        if(e.status !in setOf(W.FAILED,W.INVALID))throw e
                        withContext(Dispatchers.IO){library.dao.attempted(row.key,System.currentTimeMillis())};false
                    }
                }}
            }
        }
        return 200L
    }
    /** Titles, ratings and pictures of the films themselves: the best known series first. */
    private suspend fun complete(context:Context){
        while(true){
            try{
                val sources=withContext(Dispatchers.IO){Store(context).sources().filter{it.enabled}.map{it.id}}
                val library=library(context)
                val films=withContext(Dispatchers.IO){library.read(SeriesShare.scope(context,LocalProfiles(context).read().active).id)}.flatMap{it.films}.distinctBy{it.ref}
                SeriesMetadata.recognise(context,films,sources,3)
                SeriesMetadata.complete(context,films.filter{it.available},sources,3)
            }catch(e:CancellationException){throw e}catch(_:Exception){}
            delay(60_000)
        }
    }
    private const val BATCH=20
    /** Raise when storing the overview changes, so an update applies it at once instead of within a day. */
    private const val INDEX=3
}

/**
 * Completes the metadata of films whose identity a series already proved. That saves the search: one request per film.
 * It follows the user's choice for automatic metadata, stores through the same guarded path and never touches a match
 * that exists.
 */
internal object SeriesMetadata{
    private val failed=java.util.concurrent.ConcurrentHashMap<String,Long>()
    /** The film that is being recognised now, for its card. */
    val checking=MutableStateFlow<String?>(null)
    /** Read actual local work, not the number of collections visited. No call to the add-on. */
    suspend fun pending(context:Context,films:List<SeriesFilm>,sources:List<String>):Set<String> = withContext(Dispatchers.IO){
        val prefs=MetadataPreferences(context)
        val choice=ExtensionPreference(context).read() ?: return@withContext emptySet()
        if(!prefs.visibleAutomatic())return@withContext emptySet()
        val language=prefs.language();val engine=MetadataEngine.open(context)
        val library=SeriesSync.library(context);val titles=Collections.engine(context)
        val learned=TitleRulePreferences(context).read()
        val now=android.os.SystemClock.elapsedRealtime()
        val result=linkedSetOf<String>()
        suspend fun needs(media:Media,recognise:Boolean):Boolean{
            if((failed[metadataCacheKey(media,language)] ?: 0L)>now)return false
            if(media.identity().conflict || media.presentationIdentity(learned).conflict)return false
            val subject=engine.subject(media,language,choice,learned,sources)
            return if(recognise)subject.query.valid() && subject.wantsLookup() && !engine.recentAutomatic(subject)
                else !requiresTitleReview(media,learned) && subject.state==null && subject.match==null
        }
        for(film in films.distinctBy{it.ref}){
            ensureActive()
            if(film.available){
                val media=library.media(film,sources)
                if(media!=null && needs(media,false))result+=film.ref
            }
            if(film.possible){
                for(link in titles.links(film.ref).filter{!it.confirmed && it.row.source in sources}.take(VERSIONS)){
                    if(needs(engine.crypto.media(link.row),true)){result+=film.ref;break}
                }
            }
        }
        result
    }
    /**
     * Looks up the titles that may be a film of a series, as their own card would do when it is on screen. Only what the
     * regular matching accepts turns "possible" into "available"; a title that proves to be another film is let go.
     */
    suspend fun recognise(context:Context,films:List<SeriesFilm>,sources:List<String>,priority:Int,onScreen:()->Set<String> ={emptySet()})=recogniseTitles(context,films.filter{it.possible}.map{it.ref},sources,priority,onScreen)
    /** The same for titles that come from elsewhere. False: it stopped early, because the extension needs a pause or this work is off. Only titles that are stored can be recognised. [onScreen] goes first, also after scrolling. */
    suspend fun recogniseTitles(context:Context,refs:List<String>,sources:List<String>,priority:Int,onScreen:()->Set<String> ={emptySet()}):Boolean{
        val prefs=MetadataPreferences(context)
        if(refs.isEmpty())return true
        if(!prefs.visibleAutomatic())return false
        val choice=withContext(Dispatchers.IO){ExtensionPreference(context).read()} ?: return false
        val language=prefs.language();val engine=MetadataEngine.open(context)
        return recogniseTitles(Collections.engine(context),refs.distinct(),sources,onScreen){ref,row->
            try{lookup(context,engine,choice,prefs,language,engine.crypto.media(row),sources,priority){checking.value=ref}}finally{checking.value=null}
        }
    }
    /** First one certain version of every film, then the other versions, so they join its bundle. [ask] tells whether to go on. */
    internal suspend fun recognise(titles:CollectionEngine,films:List<SeriesFilm>,sources:List<String>,ask:suspend (String,VisibleCatalog)->Boolean)=
        recogniseTitles(titles,films.filter{it.possible}.map{it.ref}.distinct(),sources,ask=ask)
    internal suspend fun recogniseTitles(titles:CollectionEngine,refs:List<String>,sources:List<String>,onScreen:()->Set<String> ={emptySet()},ask:suspend (String,VisibleCatalog)->Boolean):Boolean{
        // A match that was stored a moment ago needs no lookup.
        withContext(Dispatchers.IO){titles.resolve(refs)}
        suspend fun links(ref:String)=withContext(Dispatchers.IO){titles.links(ref)}.filter{it.row.source in sources}
        for(rest in listOf(false,true)){val left=refs.toMutableList();while(left.isNotEmpty()){
            val ref=takeOnScreenFirst(left,onScreen())
            val known=links(ref)
            if(known.any{it.confirmed}!=rest)continue
            for(link in known.filter{!it.confirmed}.take(VERSIONS)){
                currentCoroutineContext().ensureActive()
                val more=ask(ref,link.row)
                withContext(Dispatchers.IO){titles.resolve(listOf(ref))}
                if(!more)return false
                if(!rest && links(ref).any{it.confirmed})break
            }
        }}
        return true
    }
    private suspend fun lookup(context:Context,engine:MetadataEngine,choice:ExtensionChoice,prefs:MetadataPreferences,language:String,media:Media,
        sources:List<String>,priority:Int,started:()->Unit):Boolean{
        fun now()=android.os.SystemClock.elapsedRealtime()
        val key=metadataCacheKey(media,language)
        if((failed[key] ?: 0L)>now())return true
        if(DetailLookupGate.blocked(DetailLookupGate.rateKey(choice)))return false
        val learned=TitleRulePreferences(context).read()
        if(!presentationMetadataQuery(media,language,learned).valid() || media.identity().conflict || media.presentationIdentity(learned).conflict)return true
        val subject=engine.subject(media,language,choice,learned,sources)
        if(!subject.wantsLookup() || engine.recentAutomatic(subject) || DetailLookupGate.blocked(subject.gate))return true
        var again=true
        while(true){
            while(!PriorityExecution.allowed(priority)){currentCoroutineContext().ensureActive();if(!PriorityExecution.enabled(priority))return false;delay(150)}
            // Null: something more urgent came in between, so this title is asked again.
            val pause=PriorityExecution.run(priority){
                try{
                    MetadataEngine.session(context,choice,ProcessTrace.media(media,"P$priority",language),priority,tr("Mogelijke titel herkennen")){
                        val row=engine.row(subject)
                        if(row==null || !engine.unchanged(subject) || engine.recentAutomatic(subject))return@session
                        started();open()
                        val answer=lookupCard(context,engine,subject)
                        currentCoroutineContext().ensureActive()
                        if(answer is MetadataAnswer.Found)engine.commit(subject,answer,row){prefs.visibleAutomatic() && prefs.language()==language}
                        // The normal durable evidence keys also change when the catalog changes.
                        engine.unanswered(subject,answer)
                        if(answer is MetadataAnswer.Unsure && !answer.settled)failed[key]=now()+UNSURE
                        done(if(answer is MetadataAnswer.Found)tr("Metadata verwerkt") else tr("Geen zekere match"))
                    }
                    LookupPause()
                }catch(e:Exception){
                    if(e is CancellationException && e !is TimeoutCancellationException)throw e
                    lookupPause(e)
                }
            } ?: continue
            if(pause.again && again){again=false;continue}
            if(pause.title>0 || pause.again)failed[key]=now()+maxOf(pause.title,LOOKUP_PAUSE)
            if(pause.limited){DetailLookupGate.suppress(DetailLookupGate.rateKey(choice),pause.all);return false}
            if(pause.all>0){
                // A busy extension says nothing about this title.
                if(pause.title==0L && again){again=false;delay(pause.all);continue}
                return false
            }
            return true
        }
    }
    private const val VERSIONS=8
    private const val UNSURE=3_600_000L
    /** False: it stopped early, as with [recogniseTitles]. */
    suspend fun complete(context:Context,films:List<SeriesFilm>,sources:List<String>,priority:Int,onScreen:()->Set<String> ={emptySet()}):Boolean{
        val prefs=MetadataPreferences(context)
        if(films.isEmpty())return true
        if(!prefs.visibleAutomatic())return false
        val choice=withContext(Dispatchers.IO){ExtensionPreference(context).read()} ?: return false
        val language=prefs.language();val engine=MetadataEngine.open(context)
        val library=SeriesSync.library(context);val titles=Collections.engine(context)
        val byRef=films.associateBy{it.ref};val left=byRef.keys.toMutableList()
        while(left.isNotEmpty()){
            currentCoroutineContext().ensureActive()
            val film=byRef.getValue(takeOnScreenFirst(left,onScreen()))
            val now=android.os.SystemClock.elapsedRealtime()
            val media=withContext(Dispatchers.IO){library.media(film,sources)} ?: continue
            val key=metadataCacheKey(media,language)
            if((failed[key] ?: 0L)>now)continue
            if(DetailLookupGate.blocked(DetailLookupGate.rateKey(choice)))return false
            val learned=TitleRulePreferences(context).read()
            if(media.identity().conflict || requiresTitleReview(media,learned))continue
            val subject=engine.subject(media,language,choice,learned,sources)
            if(subject.state!=null || subject.match!=null)continue
            val item=withContext(Dispatchers.IO){titles.title(film.ref)}?.item ?: continue
            val match=RememberedMetadataMatch(choice.component.flattenToString(),choice.fingerprint,item.namespace,item.externalId,item.title,item.kind,item.year,media.identity().year,"AUTO_TITLE")
            if(!match.valid())continue
            while(!PriorityExecution.allowed(priority)){currentCoroutineContext().ensureActive();if(!PriorityExecution.enabled(priority))return false;delay(150)}
            val ran=PriorityExecution.run(priority){
                try{
                    MetadataEngine.session(context,choice,ProcessTrace.media(media,"P$priority",language),priority,tr("Filmreeks aanvullen")){
                        val row=engine.row(subject)
                        if(row!=null && engine.unchanged(subject)){
                            open()
                            engine.commit(subject,MetadataAnswer.Found(refresh(match,language),"AUTO_TITLE"),row){prefs.visibleAutomatic() && prefs.language()==language}
                        }
                        done(tr("Metadata verwerkt"))
                    }
                }catch(e:Exception){
                    if(e is CancellationException && e !is TimeoutCancellationException)throw e
                    val pause=lookupPause(e)
                    if(pause.title>0 || pause.again)failed[key]=now+600_000L
                    if(pause.limited)DetailLookupGate.suppress(DetailLookupGate.rateKey(choice),pause.all)
                }
            }
            // Something more urgent came in between, so this film is asked again.
            if(ran==null)left.add(0,film.ref)
            delay(150)
        }
        return true
    }
}
