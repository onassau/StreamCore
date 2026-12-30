package nl.streamcore

import android.content.Context
import androidx.paging.PagingSource
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import okhttp3.mockwebserver.*
import okio.Buffer
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import java.io.File
import java.security.Security
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** The usual clock of Robolectric stands still. */
@Implements(android.os.SystemClock::class) class RealClock{
    companion object{
        @JvmStatic @Implementation fun elapsedRealtimeNanos()=System.nanoTime()
        @JvmStatic @Implementation fun elapsedRealtime()=System.nanoTime()/1_000_000
        @JvmStatic @Implementation fun uptimeMillis()=System.nanoTime()/1_000_000
    }
}
/** A made-up provider at the scale that the owner reported. Everything runs through the code of the app itself. */
@RunWith(RobolectricTestRunner::class) @Config(sdk=[35],application=android.app.Application::class,shadows=[RealClock::class])
@SQLiteMode(SQLiteMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
class SpeedBench{
    private val app:Context get()=ApplicationProvider.getApplicationContext()
    private val scale=(System.getProperty("bench.scale") ?: "1").toDouble()
    private val tv=(10_374*scale).toInt();private val movies=(58_710*scale).toInt();private val series=(21_467*scale).toInt();private val shows=(88_905*scale).toInt()
    private val words="Shadow River Golden Night Silent Storm Lost Kingdom Broken Crown Winter Garden Iron Valley Crimson Harbor Hidden Mirror Distant Echo Burning Empire Paper Moon Velvet Horizon Wild Orchard Frozen Compass Secret Lantern".split(' ')
    private fun title(n:Int)=words[n%words.size]+" "+words[(n/words.size)%words.size]+" "+words[(n*7+3)%words.size]+" "+(n/900+1)
    private val genres="Actie,Drama,Komedie,Thriller,Familie,Horror,Documentaire,Romantiek".split(',')
    private val langs="NL,EN,DE,FR,MULTI".split(',')
    private var round=0
    private fun media(kind:String,count:Int,b:Buffer){
        b.writeUtf8("[")
        for(i in 0 until count){
            if(i>0)b.writeUtf8(",")
            // One in a hundred changes between two synchronizations.
            val changed=round>0 && i%100==0
            val year=1980+i%46
            when(kind){
                "TV"->b.writeUtf8("""{"num":$i,"name":"${langs[i%5]} | Zender ${words[i%words.size]} $i HD","stream_type":"live","stream_id":$i,"stream_icon":"http://img.invalid/logo/$i.png","epg_channel_id":"${if(i<2000)"zender$i.nl" else ""}","added":"${1600000000+i}","category_id":"${i%120}","tv_archive":0}""")
                // A third of the films exist two or three times, in another language.
                "MOVIE"->b.writeUtf8("""{"num":$i,"name":"${langs[i%5]} | ${title(i%(count*2/3))} ($year)${if(changed)" 4K" else ""}","stream_type":"movie","stream_id":$i,"stream_icon":"https://img.invalid/t/p/w600/$i.jpg","rating":"7.1","rating_5based":3.5,"added":"${1500000000L+i*1500L}","category_id":"${i%150}","container_extension":"mkv","custom_sid":"","direct_source":""}""")
                else->b.writeUtf8("""{"num":$i,"name":"${title(i)} ($year)","series_id":$i,"cover":"https://img.invalid/t/p/w600/s$i.jpg","plot":"${"Een verhaal over ${words[i%30]} en ${words[(i+7)%30]} dat steeds verder gaat. ".repeat(4)}","cast":"A, B, C","director":"D","genre":"Drama","releaseDate":"$year-03-0${1+i%9}","last_modified":"${1600000000L+i*1000L}","rating":"6","category_id":"${i%90}"}""")
            }
        }
        b.writeUtf8("]")
    }
    private val stamp=DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC)
    private fun guide(b:Buffer){
        val from=System.currentTimeMillis()/3600000*3600000-6*3600000L;val channels=minOf(2000,tv).coerceAtLeast(1)
        b.writeUtf8("<?xml version=\"1.0\" encoding=\"UTF-8\"?><tv>")
        for(i in 0 until shows){
            val c=i%channels;val n=i/channels;val s=from+n*3600000L
            b.writeUtf8("""<programme start="${stamp.format(Instant.ofEpochMilli(s))} +0000" stop="${stamp.format(Instant.ofEpochMilli(s+3600000L))} +0000" channel="zender$c.nl"><title lang="nl">${title(i%5000)}</title><sub-title>Deel $n</sub-title><desc lang="nl">${"Vandaag gaat het over ${words[i%30]} en ${words[(i+5)%30]}. ".repeat(4)}</desc><category>Serie</category></programme>""")
        }
        b.writeUtf8("</tv>")
    }
    private fun times(name:String,runs:Int=5,warm:Int=2,block:suspend ()->Any?):Double{
        val all=(0 until runs+warm).map{val t=System.nanoTime();val r=runBlocking{withContext(Dispatchers.IO){block()}};((System.nanoTime()-t)/1e6) to r}
        val ms=all.drop(warm).map{it.first}.sorted();val mid=ms[ms.size/2]
        println("BENCH|$name|"+n(mid)+"|first "+n(all.first().first)+"|"+all.last().second.toString().take(60))
        return mid
    }
    private fun n(v:Double)="%.2f".format(java.util.Locale.ROOT,v)
    private fun source(server:MockWebServer)=Source("bench","Bench","http://localhost:${server.port}",SourceKind.XTREAM,"u","p",allowHttp=true)
    @Test fun speed(){
        Security.removeProvider("AndroidKeyStore");Security.addProvider(RenderKeys())
        val server=MockWebServer()
        val bodies=HashMap<String,Buffer>()
        fun fill(){for((a,k,n) in listOf(Triple("get_live_streams","TV",tv),Triple("get_vod_streams","MOVIE",movies),Triple("get_series","SERIES",series)))bodies[a]=Buffer().also{media(k,n,it)}}
        fill();bodies["guide"]=Buffer().also{guide(it)}
        for((a,n) in listOf("get_live_categories" to 120,"get_vod_categories" to 150,"get_series_categories" to 90))
            bodies[a]=Buffer().writeUtf8((0 until n).joinToString(",","[","]"){"""{"category_id":"$it","category_name":"${langs[it%5]} | ${genres[it%8]} $it","parent_id":0}"""})
        server.dispatcher=object:Dispatcher(){override fun dispatch(r:RecordedRequest):MockResponse{
            val action=r.requestUrl!!.queryParameter("action")
            val body=when{r.path!!.contains("xmltv")->bodies["guide"];action==null->Buffer().writeUtf8("""{"user_info":{"status":"Active","auth":1,"allowed_output_formats":["ts"]}}""");else->bodies[action]}
            return MockResponse().setBody(body?.clone() ?: Buffer().writeUtf8("[]"))
        }}
        server.start()
        val s=source(server)
        val file=app.getDatabasePath("streamcore-catalog.db")
        fun sync(name:String,selection:Int){
            val m=ImportMetrics();val t=System.nanoTime()
            val ok=runBlocking{withContext(Dispatchers.IO){CatalogEngine(app,m).sync(s,SyncSelection(selection))}}
            println("BENCH|$name|"+n((System.nanoTime()-t)/1e6)+"|ok=$ok")
            m.report("ok").lines().forEach{println("  $it")}
            println("  db=${file.length()/1048576}MB wal=${File(file.path+"-wal").length()/1048576}MB")
        }
        sync("warmup (tv only)",SyncSelection.TV)
        runBlocking{CatalogEngine(app).clear("bench")}
        sync("import: first, all media",SyncSelection.CATALOG)
        round=1;fill()
        sync("import: again, 1% changed",SyncSelection.CATALOG)
        sync("import: guide first",SyncSelection.EPG)
        sync("import: guide again",SyncSelection.EPG)
        server.shutdown()
        System.getProperty("bench.db")?.let{to->
            CatalogEngine(app).db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use{it.moveToFirst()}
            file.copyTo(File(to),true)
        }
        browse()
    }
    private fun browse(){
        val engine=CatalogEngine(app);val db=engine.db;val dao=db.catalog();val crypto=engine.crypto;val ids=listOf("bench")
        fun scope(kind:MediaKind,search:String="",sort:BrowseSort=BrowseSort.ADDED_NEW,group:String="")=CatalogBrowseScope(ids,kind,BrowseChoice(group=group,sort=sort),search,null,Long.MAX_VALUE,null)
        fun page(sc:CatalogBrowseScope,offset:Int,nav:String?=null)=db.readPhysicalWindow(sc,null,nav,offset,41).map(crypto::media).size
        times("page: films newest, first 40"){page(scope(MediaKind.MOVIE),0)}
        times("page: films newest, at 2000"){page(scope(MediaKind.MOVIE),2000)}
        PhysicalPages(db,scope(MediaKind.MOVIE),null,null).let{p->times("page: scroll, page 2 on",7,1){p.read(40,41).map(crypto::media).size}}
        times("page: films A-Z, first 40"){page(scope(MediaKind.MOVIE,sort=BrowseSort.TITLE_ASC),0)}
        times("page: films manual order, first 40"){page(scope(MediaKind.MOVIE,sort=BrowseSort.MANUAL),0)}
        times("page: channels, first 40"){page(scope(MediaKind.TV,sort=BrowseSort.PROVIDER_ORDER),0)}
        times("page: channels one group"){page(scope(MediaKind.TV,sort=BrowseSort.PROVIDER_ORDER),0,"NL | Actie 0")}
        times("search: films 'silent storm'"){page(scope(MediaKind.MOVIE,"silent storm"),0)}
        times("search: films 'cr'"){page(scope(MediaKind.MOVIE,"cr"),0)}
        times("count: films"){dao.resultCount(ids,"MOVIE","","",false).first()}
        times("groups: films"){dao.browseGroups(ids,"MOVIE").first().size}
        times("groups: channels"){dao.browseGroups(ids,"TV").first().size}
        times("counts: all sources"){dao.counts().first().size}
        index(engine,ids)
        val session=IdentityPublication.session.value;val sc=identitySourceScope(ids)
        var rows:List<RailProjectionRow> =emptyList()
        times("rails: read films, bundled"){rows=db.readRailProjection(scope(MediaKind.MOVIE),session,sc,true);rows.size}
        times("rails: read films, search 'silent'"){db.readRailProjection(scope(MediaKind.MOVIE,"silent"),session,sc,true).size}
        times("rails: read series, bundled"){db.readRailProjection(scope(MediaKind.SERIES),session,sc,true).size}
        var collapsed:List<CatalogRailRow> =emptyList()
        times("rails: collapse"){collapsed=collapseRailProjection(rows);collapsed.size}
        println("  bundles: "+collapsed.count{it.variantCount>1})
        val rules=parseGenreRules(defaultGenreRulesText)!!
        times("rails: build"){buildCatalogRails(collapsed,rules,emptyMap(),"MOVIE",defaultChannelRules,ranking=CatalogRanking(System.currentTimeMillis(),emptyMap())).channels.size}
        times("rails: one card"){db.readRailCard(collapsed[500],MediaKind.MOVIE)?.let(crypto::media)?.title}
        times("bundles: count films",3,1){dao.groupedCount(ids,"MOVIE","","",false,session=session,sourceScope=sc).first()}
        val shown=db.readPhysicalWindow(scope(MediaKind.MOVIE),null,null,0,160)
        times("bundles: 160 loaded films",3,1){dao.seamlessMembers(ids,"MOVIE","","",false,session=session,sourceScope=sc,titles=shown.map{it.identityTitle}.distinct(),loadedIds=shown.map{it.id}).first().size}
        val now=System.currentTimeMillis()/86400000*86400000
        suspend fun guide(search:String)=dao.guidePage(ids,search,now,now+86400000,sort="PROVIDER_ORDER").let{(it.load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page).data.size}
        times("guide: first channels"){guide("")}
        times("guide: search 'silent'"){guide("silent")}
        times("guide: hit times 'silent'"){dao.guideHitTimes(ids,"silent",now,now+86400000).first().size}
        times("guide: one channel's day"){dao.programmes("bench","zender7.nl",now,now+86400000).first().map(crypto::programme).size}
        metadata(engine,shown.map(crypto::media))
    }
    private fun index(engine:CatalogEngine,ids:List<String>){
        val dao=engine.db.identityIndex();val index=ProgressiveIdentityIndex(engine.db,MetadataCacheDb.get(app),engine.crypto){0}
        val sc=identitySourceScope(ids)
        runBlocking(Dispatchers.IO){
            val t=System.nanoTime();var n=0;var spent=0L
            var last=""
            while(n<400){val batch=dao.categoryBuckets(ids,"MOVIE",last,64,false);if(batch.isEmpty())break
                for(b in batch){val a=System.nanoTime();index.process(b,ids,IndexBudget(500*MIB,0));spent+=System.nanoTime()-a;n++};last=batch.last().identityTitle}
            println("BENCH|identity: one title (of $n)|%.2f|with finding work %.2f".format(java.util.Locale.ROOT,spent/1e6/n,(System.nanoTime()-t)/1e6/n))
        }
        times("identity: next 64 titles to do"){dao.categoryBuckets(ids,"MOVIE","m",64,false).size}
        times("identity: estimated size"){dao.estimatedBytes()}
        times("identity: prune after import",3,1){index.prune()}
        // Publish the rest in one go, so that the bundle queries see a finished index.
        val session=IdentityPublication.session.value
        engine.db.openHelper.writableDatabase.apply{
            execSQL("DELETE FROM logical_member");execSQL("DELETE FROM logical_media");execSQL("DELETE FROM logical_publication")
            execSQL("INSERT INTO logical_member SELECT source,id,kind,identityTitle,'canonical:'||identityTitle,'CONFIRMED','e' FROM visible_catalog WHERE kind='MOVIE' AND identityTitle IN (SELECT identityTitle FROM visible_catalog WHERE kind='MOVIE' GROUP BY identityTitle HAVING COUNT(*)>1)")
            execSQL("INSERT INTO logical_media SELECT DISTINCT kind,identityTitle,'e',7,2,2,0,0 FROM logical_member")
            execSQL("INSERT INTO logical_publication SELECT DISTINCT kind,identityTitle,'e','$session',($ACTIVE_IDENTITY_STAMP),'$sc',1 FROM logical_member")
        }
    }
    private fun metadata(engine:CatalogEngine,media:List<Media>){
        val db=MetadataCacheDb.get(app);val cache=MetadataCache(db,engine.crypto,engine.db);val lang="nl-NL"
        val poster=java.util.Base64.getEncoder().encodeToString(ByteArray(42*1024).also{java.util.Random(1).nextBytes(it)})
        val backdrop=java.util.Base64.getEncoder().encodeToString(ByteArray(60*1024).also{java.util.Random(2).nextBytes(it)})
        val list=runBlocking{engine.db.readPhysicalWindow(CatalogBrowseScope(listOf("bench"),MediaKind.MOVIE,BrowseChoice(sort=BrowseSort.TITLE_ASC),"",null,Long.MAX_VALUE,null),null,null,0,1000).map(engine.crypto::media)}
        fun record(i:Int)=MetadataRecord("tmdb",i.toString(),"Titel $i","MOVIE",2000,"Omschrijving ".repeat(30),7.0,1000,poster,MetadataDetails(genres=listOf("Drama","Actie"),backdropBase64=backdrop))
        check(record(1).valid()){"record"}
        val t=System.nanoTime()
        runBlocking{list.forEachIndexed{i,m->cache.save(metadataCacheKey(m,lang),record(i),identity=MetadataFilterIdentity.from(m),language=lang)}}
        println("BENCH|metadata: save one|%.2f|${list.size} records".format(java.util.Locale.ROOT,(System.nanoTime()-t)/1e6/list.size))
        times("metadata: save one more"){cache.save(metadataCacheKey(list[3],lang),record(3),identity=MetadataFilterIdentity.from(list[3]),language=lang)}
        times("metadata: one card (record)"){cache.readState(metadataCacheKey(list[5],lang))?.record?.title}
        times("metadata: 62 cards, is it there"){list.take(62).count{cache.readState(metadataCacheKey(it,lang))?.stale==false}}
        times("metadata: genres of all, every 30 s",3,1){cache.digests(cache.stamps().first()).size}
        times("metadata: genres of all, after a start",3,1){db.digestMemory.clear();cache.digests(cache.stamps().first()).size}
        times("metadata: 1000 cache keys"){list.map{metadataCacheKey(it,lang)}.size}
        times("text: 1000 card texts"){list.map{metadataCardText(it,null)}.size}
    }
}
