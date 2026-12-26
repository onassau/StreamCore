package nl.streamcore

import kotlinx.coroutines.*
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.Executors

/** The demo provider against the real Demo-data folder, through a real OkHttp client. */
class DemoProviderTest{
    private val root=listOf(File("../Demo-data"),File("Demo-data")).first{it.isDirectory}
    private val files=object:DemoFiles{
        override fun size(path:String)=File(root,path).also{if(!it.isFile)throw IOException(path)}.length()
        override fun open(path:String,from:Long):InputStream=File(root,path).inputStream().also{it.skip(from)}
    }
    private val zone=ZoneId.of("Europe/Amsterdam")
    private val counts=HashMap<String,Int>()
    private var now=ZonedDateTime.of(2027,3,10,20,15,0,0,zone).toInstant().toEpochMilli()
    private val server=DemoServer(files,{kind->counts.merge(kind,1,Int::plus)!!},{now},zone)
    private val http=OkHttpClient.Builder().addInterceptor{server.handle(it.request())}.build()
    private val base="https://${DemoProvider.HOST}"
    private val login="${DemoProvider.USER}/${DemoProvider.USER}"
    private fun DemoServer(files:DemoFiles,next:(String)->Int,clock:()->Long,zone:ZoneId)=nl.streamcore.DemoServer(files,object:DemoRounds{override fun next(kind:String)=next(kind)},clock,zone)
    private fun get(path:String,range:String?=null)=http.newCall(Request.Builder().url("$base/$path").apply{if(range!=null)header("Range",range)}.build()).execute()
    private fun api(action:String?,extra:String="",user:String=DemoProvider.USER)=get("player_api.php?username=$user&password=$user"+(action?.let{"&action=$it"} ?: "")+extra).use{it.body!!.string()}
    private fun JSONArray.rows()=(0 until length()).map(::getJSONObject)

    @Test fun theSourceIsAnOrdinaryXtreamAccount(){
        val source=DemoProvider.source();validateUrl(source.url,false)
        assertTrue(DemoProvider.matches(source));assertFalse(DemoProvider.matches(source.copy(url="https://example.test")))
        assertNotNull(xtream(source));assertNotNull(ProviderIntersection.domain(source.url))
        val user=JSONObject(api(null)).getJSONObject("user_info")
        assertEquals("Active",user.getString("status"));assertTrue(user.getString("exp_date").toLong()*1000>now)
        assertEquals(0,JSONObject(api(null,user="other")).getJSONObject("user_info").getInt("auth"))
        assertEquals(403,get("movie/x/y/1001.mp4").use{it.code})
    }
    @Test fun theCatalogueIsRichAndItsReferencesExist(){
        val c=server.catalog
        assertTrue(c.movies.size>=20);assertTrue(c.series.size>=10);assertTrue(c.movies.any{it.streams.size>=6})
        val ids=c.movies.flatMap{it.streams}.map{it.id};assertEquals(ids.size,ids.toSet().size)
        val shows=c.series.flatMap{it.listings}.map{it.id};assertEquals(shows.size,shows.toSet().size)
        val categories=c.categories.mapValues{(_,v)->v.map{it.first}.toSet()}
        assertTrue(c.movies.all{m->m.streams.all{it.category in categories.getValue("movie") && it.video in c.videos}})
        assertTrue(c.series.all{m->m.listings.all{it.category in categories.getValue("series")} && m.seasons.all{it.episodes.size in 1..99}})
        for(p in c.movies.mapNotNull{it.poster}+c.series.mapNotNull{it.poster}+c.channels.map{it.logo})assertEquals(p,200,get("art/$p.jpg").use{it.code})
        assertTrue(c.companions.isNotEmpty() && c.companions.all{BundleWire.validPeer(it.id)})
        assertEquals(404,get("art/none.jpg").use{it.code});assertEquals(404,get("art/%2e%2e%2fcatalog.json").use{it.code})
    }
    @Test fun aLaterRoundAddsAndRemovesTitles(){
        fun names(action:String)=JSONArray(api(action)).rows().map{it.getString("name")}.toSet()
        val rounds=(1..3).map{names("get_vod_streams")}
        assertTrue((rounds[1]-rounds[0]).isNotEmpty());assertTrue((rounds[1]-rounds[2]).isNotEmpty())
        val series=(1..2).map{names("get_series")};assertTrue((series[1]-series[0]).isNotEmpty())
    }
    @Test fun aRunningSeriesGrowsEveryWeek(){
        val running=server.catalog.series.first{s->s.seasons.any{it.weekly!=null}}
        fun episodes()=JSONObject(api("get_series_info","&series_id=${running.listings.first().id}")).getJSONObject("episodes").let{o->o.keys().asSequence().sumOf{o.getJSONArray(it).length()}}
        val before=episodes();now+=3*86_400_000L;assertTrue(episodes()>=before)
        val monday=LocalDate.of(2027,3,8)
        assertEquals(LocalDate.of(2027,3,11),DemoServer.weeklyDate(0 to 4,0,monday));assertEquals(LocalDate.of(2027,3,11),DemoServer.weeklyDate(0 to 4,0,monday.plusDays(6)))
        assertEquals(LocalDate.of(2027,3,18),DemoServer.weeklyDate(-1 to 4,2,monday))
    }
    @Test fun everyListedEpisodePlays(){
        for(s in server.catalog.series)for(l in s.listings){
            val all=JSONObject(api("get_series_info","&series_id=${l.id}")).getJSONObject("episodes")
            for(k in all.keys())for(e in all.getJSONArray(k).rows()){
                val url="series/$login/${e.getString("id")}.${e.getString("container_extension")}"
                assertEquals(s.title+" "+url,206,get(url,"bytes=0-0").use{it.code})
            }
        }
    }
    @Test fun theGuideCoversTheWeekWithoutHoles(){
        val xml=get("xmltv.php?username=demo&password=demo").use{it.body!!.string()}
        val rows=Regex("start=\"(\\d{14}) \\+0000\" stop=\"(\\d{14}) \\+0000\" channel=\"([^\"]+)\"").findAll(xml).map{it.groupValues}.groupBy{it[3]}
        assertEquals(server.catalog.channels.map{it.epgId}.toSet(),rows.keys)
        for((channel,list) in rows){list.zipWithNext{a,b->assertEquals(channel,a[2],b[1])};assertTrue(list.first()[1]<"20270310191500" && list.last()[2]>"20270317000000")}
        assertTrue(javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream()).documentElement.childNodes.length>500)
    }
    @Test fun seekingReturnsTheRequestedBytes(){
        val stream=server.catalog.movies.flatMap{it.streams}.first{it.fault==null}
        val file=File(root,server.catalog.videos.getValue(stream.video).getString("file")).readBytes();val url="movie/$login/${stream.id}.mp4"
        get(url).use{assertEquals(200,it.code);assertArrayEquals(file,it.body!!.bytes())}
        get(url,"bytes=1000-1999").use{assertEquals(206,it.code);assertEquals("bytes 1000-1999/${file.size}",it.header("Content-Range"));assertArrayEquals(file.copyOfRange(1000,2000),it.body!!.bytes())}
        get(url,"bytes=${file.size-5}-").use{assertArrayEquals(file.copyOfRange(file.size-5,file.size),it.body!!.bytes())}
        get(url,"bytes=${file.size}-").use{assertEquals(416,it.code)}
    }
    @Test fun faultsBehaveLikeAFailingServer(){
        val all=server.catalog.movies.flatMap{it.streams};val drops=all.first{it.fault=="drops"};val gone=all.first{it.fault=="gone"}
        assertEquals(404,get("movie/$login/${gone.id}.mp4").use{it.code})
        get("movie/$login/${drops.id}.mp4").use{r->assertEquals(200,r.code);assertThrows(IOException::class.java){r.body!!.bytes()}}
    }
    @Test fun liveIsAnEndlessSlidingPlaylist(){
        val id=server.catalog.channels.first().id
        fun list()=get("live/$login/$id.m3u8").use{it.body!!.string()}
        fun sequence(t:String,k:String)=Regex("#EXT-X-$k:(\\d+)").find(t)!!.groupValues[1].toLong()
        var last=list();assertFalse(last.contains("ENDLIST"))
        repeat(40){
            now+=4000;val next=list()
            assertEquals(sequence(last,"MEDIA-SEQUENCE")+1,sequence(next,"MEDIA-SEQUENCE"))
            // A discontinuity counts from the moment its segment has left the window.
            val left=if(last.substringAfter("DISCONTINUITY-SEQUENCE").substringBefore("#EXTINF").contains("#EXT-X-DISCONTINUITY\n"))1 else 0
            assertEquals(sequence(last,"DISCONTINUITY-SEQUENCE")+left,sequence(next,"DISCONTINUITY-SEQUENCE"));last=next
        }
        for(u in last.lines().filter{it.startsWith("https")})http.newCall(Request.Builder().url(u).build()).execute().use{val b=it.body!!.bytes();assertEquals(0x47,b[0].toInt());assertEquals(0,b.size%188)}
    }
    @Test fun demoPartnersJoinSwipeAndFinish(){
        val thread=Executors.newSingleThreadExecutor().asCoroutineDispatcher();val scope=CoroutineScope(SupervisorJob()+thread)
        try{runBlocking{
            val events=java.util.concurrent.LinkedBlockingQueue<LiveLinkEvent>();val people=server.catalog.companions.take(1).map{it.copy(likes=1.0)};val key=ByteArray(32){7}
            val partners=DemoSwipePartners(scope,{people},{events+=it});val room=java.util.UUID.randomUUID().toString();val id=people.single().id
            fun next()=events.poll(12,java.util.concurrent.TimeUnit.SECONDS)!!
            assertTrue(partners.knows(id));assertFalse(partners.knows("0123456789abcdef"))
            withContext(thread){partners.open(room,listOf(id))};assertEquals(LiveEventType.CONNECTED,next().type)
            val token=ProviderIntersection.providerToken(base,key)!!
            withContext(thread){partners.send(room,id,LiveSwipeWire.encode(LiveMessage.Offer("MOVIE",key,3,listOf("ab".repeat(32),token),listOf(LiveMessage.Code(0,1,"cd".repeat(16)),LiveMessage.Code(1,0,"cd".repeat(16)),LiveMessage.Code(2,1,"cd".repeat(16))))))}
            assertEquals(LiveMessage.Join(setOf(0,2)),LiveSwipeWire.decode(next().data!!))
            withContext(thread){partners.send(room,id,LiveSwipeWire.encode(LiveMessage.Start(1,listOf("","Demo"),listOf(0,2))));partners.send(room,id,LiveSwipeWire.encode(LiveMessage.State(mapOf(1 to mapOf(0 to 1)))))}
            assertEquals(LiveMessage.Vote(1,1,SwipeSession.LIKE),LiveSwipeWire.decode(next().data!!))
            withContext(thread){partners.close(room)}
        }}finally{scope.cancel();thread.close()}
    }
}
