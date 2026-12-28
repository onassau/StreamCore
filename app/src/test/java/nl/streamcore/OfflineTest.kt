package nl.streamcore

import nl.streamcore.ipc.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** What this app does for titles on the device: which stream, which content and which episode comes next. */
class OfflineTest{
    private val server=MockWebServer()
    @Before fun start()=server.start()
    @After fun stop()=server.shutdown()
    private fun address()=server.url("/movie/1.mkv").toString()
    private fun open(offset:Long=0)=openOfflineStream(address(),true,offset)
    private fun halt(answer:MockResponse,offset:Long=0):OfflineReason{
        server.enqueue(answer)
        return (runCatching{open(offset).close()}.exceptionOrNull() as? OfflineHalt)?.reason ?: throw AssertionError("Was accepted")
    }

    @Test fun continuesWhereItStopped(){
        server.enqueue(MockResponse().setResponseCode(206).setHeader("Content-Range","bytes 4-9/10").setBody("456789"))
        open(4).use{assertEquals(4L,it.offset);assertEquals(10L,it.total);assertTrue(it.resumable);assertEquals("456789",it.input.reader().readText())}
        assertEquals("bytes=4-",server.takeRequest().getHeader("Range"))
    }
    @Test fun serverWithoutRangesStartsAgainFromZero(){
        server.enqueue(MockResponse().setBody("0123456789"))
        open(4).use{assertEquals(0L,it.offset);assertEquals(10L,it.total);assertFalse(it.resumable)}
    }
    @Test fun aShorterFileThanBeforeStartsAgain(){
        server.enqueue(MockResponse().setResponseCode(416));server.enqueue(MockResponse().setResponseCode(206).setHeader("Content-Range","bytes 0-1/2").setBody("ab"))
        open(4).use{assertEquals(0L,it.offset);assertEquals(2L,it.total)}
    }
    @Test fun anotherPlaceThanAskedIsNeverStored(){
        assertEquals(OfflineReason.UNSUPPORTED,halt(MockResponse().setResponseCode(206).setHeader("Content-Range","bytes 0-9/10").setBody("0123456789"),4))
        assertEquals(OfflineReason.UNSUPPORTED,halt(MockResponse().setResponseCode(206).setBody("0123456789")))
    }
    @Test fun playlistsPagesAndEndlessStreamsAreNotFilms(){
        for(type in listOf("application/vnd.apple.mpegurl","application/x-mpegURL","application/dash+xml","text/html; charset=utf-8"))
            assertEquals(type,OfflineReason.UNSUPPORTED,halt(MockResponse().setHeader("Content-Type",type).setBody("x")))
        assertEquals(OfflineReason.UNSUPPORTED,halt(MockResponse().setChunkedBody("live",2)))
    }
    @Test fun refusalsTellWhetherWaitingHelps(){
        fun code(n:Int)=halt(MockResponse().setResponseCode(n))
        assertEquals(OfflineReason.DENIED,code(403));assertEquals(OfflineReason.GONE,code(404));assertEquals(OfflineReason.LIMIT,code(429));assertEquals(OfflineReason.SERVER,code(503))
        assertEquals(OfflineReason.NETWORK,halt(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)))
        assertTrue(OfflineReason.LIMIT.again && OfflineReason.SERVER.again && OfflineReason.NETWORK.again)
        assertFalse(OfflineReason.DENIED.again || OfflineReason.GONE.again)
    }
    @Test fun plainHttpNeedsPermission(){
        assertEquals(OfflineReason.DENIED,(runCatching{openOfflineStream(address(),false,0)}.exceptionOrNull() as OfflineHalt).reason)
        assertEquals(0,server.requestCount)
    }
    @Test fun failuresNeverNameTheAddress(){
        server.enqueue(MockResponse().setResponseCode(403))
        val e=runCatching{openOfflineStream(server.url("/movie/person/secret/1.mkv").toString(),true,0)}.exceptionOrNull()!!
        assertFalse(e.stackTraceToString().contains("secret"));assertNull(e.cause)
    }

    private val account=Source("s","Home","https://tv.example",user="person",password="first")
    @Test fun ticketKeepsNoPasswordAndFollowsANewOne(){
        val stream=xtream(account)!!.stream("movie","77","mkv")
        val ticket=OfflineTicket.of(Media("77","s","Film",MediaKind.MOVIE,stream),account)
        assertFalse(ticket.encode().contains("first") || ticket.encode().contains("person"))
        val back=OfflineTicket.decode(ticket.encode());assertEquals(ticket,back);assertEquals(stream,back.address(account))
        assertEquals(xtream(account.copy(password="second"))!!.stream("movie","77","mkv"),back.address(account.copy(password="second")))
    }
    @Test fun ticketOfAPlaylistKeepsTheAddressItself(){
        val list=Source("p","List","https://list.example/films.m3u",kind=SourceKind.M3U);val film=Media("1","p","Film",MediaKind.MOVIE,"https://list.example/1.mp4")
        assertEquals(film.url,OfflineTicket.decode(OfflineTicket.of(film,list).encode()).address(list))
    }

    private val show=Media("9","s","Show",MediaKind.SERIES,"")
    private fun episode(season:Int,number:Int,series:String="9")=Media("$series-$season-$number","s","Show S0${season}E0$number",MediaKind.EPISODE,"https://tv.example/episode/$season$number.mkv",seriesId=series,season=season,episode=number)
    private fun item(m:Media,state:OfflineState=OfflineState.READY)=OfflineItem(offlineId(m),offlineCard(m,show),state,null,1,1)
    @Test fun nextEpisodeIsTheNextOneThatIsHere(){
        val items=listOf(item(episode(2,1)),item(episode(1,3)),item(episode(1,2),OfflineState.LOADING),item(episode(1,1)),item(episode(1,2,"8")))
        assertEquals(offlineId(episode(1,3)),nextStored(episode(1,1),items)?.id)
        assertEquals(offlineId(episode(2,1)),nextStored(episode(1,3),items)?.id)
        assertNull(nextStored(episode(2,1),items));assertNull(nextStored(episode(5,1),items))
    }
    @Test fun cardGivesTheSameTitleBackWithoutItsAddress(){
        val m=episode(1,2);val card=offlineCard(m,show)
        assertFalse(card.encode().contains("tv.example") || card.encode().contains("episode/12"));assertEquals("mkv",card.extension)
        val back=offlineMedia(item(m),m.url)!!
        assertEquals("Progress of the stored and the streamed title is one",watchLocator(m),watchLocator(back))
        assertNull("A card of another title is not trusted",offlineMedia(item(m).copy(id=offlineId(episode(1,3)))))
    }
    @Test fun episodesOfOneSeriesShareOnePoster(){
        val film=Media("1","s","Film",MediaKind.MOVIE,"https://tv.example/1.mkv")
        val tiles=offlineTiles(listOf(item(episode(1,2)),OfflineItem(offlineId(film),offlineCard(film,null),OfflineState.READY,null,1,1),item(episode(1,1))))
        assertEquals(2,tiles.size);assertEquals(listOf(1,2),tiles.first{it.series}.items.map{it.card.episode});assertFalse(tiles.first{it.title=="Film"}.series)
    }
}
