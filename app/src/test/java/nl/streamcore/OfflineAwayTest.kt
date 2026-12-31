package nl.streamcore

import nl.streamcore.ipc.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class OfflineAwayTest{
    private val id="00000000-0000-4000-8000-000000000001"
    private fun ask(revision:Int=1,episodes:Set<EpisodeKey> = setOf(EpisodeKey(1,1),EpisodeKey(1,2)),stop:Boolean=false)=AwayAsk(id,revision,episodes,stop=stop)
    private fun wish(ask:AwayAsk=ask(),report:AwayReport?=null)=AwayWish(ask,"0123456789abcdef","Tablet","SERIES","s","m","Serie",5,report)

    @Test fun messagesAndBookComeBackAsTheyWere(){
        val asked=ask().copy(trip=OfflineTrip("Reis",1_000,240,language="nl"));assertEquals(asked,AwayAsk.decode(asked.encode()))
        val report=AwayReport(id,1,mapOf("1x1" to AwayState.READY,"1x2" to AwayState.MISSING));assertEquals(report,AwayReport.decode(report.encode()))
        val book=AwayBook(listOf(wish(asked,report)),listOf(AwayTask(ask(),"SERIES","s","m",7,mapOf("1x1" to "abc"),mapOf("1x1" to AwayState.READY),true,true)),true)
        assertEquals(book,AwayBook.decode(book.encode()))
    }
    @Test fun messagesNameOnlyTheEpisodesTheTripAndTheWish(){
        val text=String(ask().copy(trip=OfflineTrip("Reis",1_000,240,setOf("shelf-id"))).encode())
        assertEquals(setOf("v","id","rev","episodes","stop","trip"),org.json.JSONObject(text).keys().asSequence().toSet());assertFalse("shelf-id" in text)
    }
    @Test fun strangeMessagesAreRefused(){
        for(bad in listOf("{}","""{"v":2,"id":"$id","rev":1,"episodes":[]}""","""{"v":1,"id":"x","rev":1,"episodes":[]}""","""{"v":1,"id":"$id","rev":0,"episodes":[]}""","""{"v":1,"id":"$id","rev":1,"episodes":["1x1; DROP"]}"""))
            assertTrue(bad,runCatching{AwayAsk.decode(bad.toByteArray())}.isFailure)
        for(bad in listOf("""{"v":1,"id":"$id","rev":1,"items":{}}""","""{"v":1,"id":"$id","rev":1,"items":{"1x1":"SOLD"}}""","""{"v":1,"id":"$id","rev":1,"items":{"title":"READY"}}"""))
            assertTrue(bad,runCatching{AwayReport.decode(bad.toByteArray())}.isFailure)
    }
    /** An earlier StreamCore knows only the tokens of its own key, so it shares nothing and stops there. */
    @Test fun earlierVersionFindsNothingInCommon(){
        val session=ByteArray(32){7};val away=AwayWire.key(session)
        val plain=ProviderIntersection.providerToken("https://provider-a.invalid",session)!!;val own=ProviderIntersection.providerToken("https://provider-a.invalid",away)!!
        assertNotEquals(plain,own);assertEquals(32,away.size);assertTrue(ProviderIntersection.validToken(own))
        assertNotEquals("Another key in every session",own,ProviderIntersection.providerToken("https://provider-a.invalid",AwayWire.key(ByteArray(32){8})))
    }
    @Test fun requestRowsAreToldApart(){
        assertEquals(AwayWire.WISH to id,AwayWire.parse(AwayWire.wishRow(id)));assertEquals(AwayWire.REPORT to id,AwayWire.parse(AwayWire.reportRow(id)))
        assertNull(AwayWire.parse("film-1"));assertNull(AwayWire.parse("away:film-1"));assertTrue(BundleWire.uuid(AwayWire.reportRef(id)));assertNotEquals(id,AwayWire.reportRef(id))
    }
    @Test fun newestWishCountsAndARepeatChangesNothing(){
        val (one,first)=awayReceive(AwayBook(loaded=true),ask(),"SERIES","s","m",1,emptySet());assertTrue(first)
        assertFalse(awayReceive(one,ask(),"SERIES","s","m",2,emptySet()).second)
        val busy=one.copy(tasks=one.tasks.map{it.copy(stored=mapOf("1x1" to "here","1x2" to "gone"),closed=true)})
        val (two,again)=awayReceive(busy,ask(2,setOf(EpisodeKey(1,1),EpisodeKey(1,2),EpisodeKey(1,3))),"SERIES","s","m",3,setOf("here"))
        assertTrue(again);assertEquals("Asked again: what was removed here comes back",mapOf("1x1" to "here"),two.tasks.single().stored);assertFalse(two.tasks.single().closed)
        assertFalse("Nothing to stop",awayReceive(AwayBook(loaded=true),ask(stop=true),"SERIES","s","m",1,emptySet()).second)
    }
    @Test fun onlyTheDeviceThatAskedTakesTheAnswer(){
        val report=AwayReport(id,1,mapOf("1x1" to AwayState.READY,"1x2" to AwayState.QUEUED))
        assertNull(awayAnswer(AwayBook(loaded=true),report).second)
        val (book,changed)=awayAnswer(AwayBook(listOf(wish()),loaded=true),report);assertEquals(true,changed);assertEquals(1,book.wishes.single().current!!.ready)
        assertEquals(false,awayAnswer(book,report).second);assertEquals("An answer to an earlier wish",false,awayAnswer(AwayBook(listOf(wish(ask(2)))),report).second)
    }
    @Test fun everyPartHasAStateAndOnlyNewsIsTold(){
        val task=AwayTask(ask(episodes=(1..5).map{EpisodeKey(1,it)}.toSet()),"SERIES","s","m",0,mapOf("1x1" to "a","1x2" to "b","1x3" to "c"))
        val states=awayStates(task,setOf("1x4"),mapOf("a" to OfflineState.READY,"b" to OfflineState.LOADING))
        assertEquals(mapOf("1x1" to AwayState.READY,"1x2" to AwayState.LOADING,"1x3" to AwayState.REMOVED,"1x4" to AwayState.MISSING,"1x5" to AwayState.SEARCHING),states)
        assertEquals(awayNews(states),awayNews(states+("1x2" to AwayState.WAITING)));assertNotEquals(awayNews(states),awayNews(states+("1x2" to AwayState.READY)))
        assertEquals(setOf(""),AwayTask(ask(),"MOVIE","s","m",0).codes)
    }
    @Test fun shelfBecomesOneWishForEachSeries(){
        fun item(m:Media,series:Media?)=OfflineItem(offlineId(m),offlineCard(m,series),OfflineState.READY,null,1,1)
        val show=Media("show","s","Serie",MediaKind.SERIES);val film=Media("film","s","Film",MediaKind.MOVIE)
        val parts=(1..2).map{Media("e$it","s","Serie S01E0$it",MediaKind.EPISODE,seriesId="show",season=1,episode=it)}
        val titles=awayTitles(listOf(item(film,null))+parts.map{item(it,show)})
        assertEquals(listOf(MediaKind.MOVIE to "film",MediaKind.SERIES to "show"),titles.map{it.media.kind to it.media.id});assertEquals(setOf(EpisodeKey(1,1),EpisodeKey(1,2)),titles[1].episodes)
    }
    @Test fun statusSaysWhatHelps(){
        assertEquals(tr("Wacht tot dit toestel bereikbaar is"),awayText(wish(),PeerSyncState.WAITING));assertEquals(tr("Offline kijken staat daar nog niet aan"),awayText(wish(),PeerSyncState.NO_KNOWLEDGE))
        val half=AwayReport(id,1,mapOf("1x1" to AwayState.READY,"1x2" to AwayState.QUEUED))
        assertEquals(tr("{0} van {1} staan klaar",1,2),awayText(wish(report=half),PeerSyncState.APPLIED))
        assertEquals("The answer belongs to an earlier wish",tr("Wordt gevraagd…"),awayText(wish(ask(2),half),PeerSyncState.ACTIVE))
    }
    @Test fun placesTravelWithTheAnswerAndMayBeMissing(){
        val report=AwayReport(id,1,mapOf("1x1" to AwayState.READY),mapOf("1x1" to AwayPlace(5,10,7,false)));assertEquals(report,AwayReport.decode(report.encode()))
        assertTrue(AwayReport.decode(report.copy(places=emptyMap()).encode()).places.isEmpty())
        for(bad in listOf("""{"title":[1,2,3,0]}""","""{"1x1":[5,2,3,0]}""","""{"1x1":[-1,2,3,0]}""","""{"1x1":[1]}"""))assertTrue(bad,runCatching{AwayPlace.map(org.json.JSONObject(bad))}.isFailure)
        val task=AwayTask(ask(),"SERIES","s","m",7,places=report.places);val book=AwayBook(listOf(wish(report=report).copy(taken=3)),listOf(task),true);assertEquals(book,AwayBook.decode(book.encode()))
    }
    @Test fun onlyWhatWasWatchedSinceTheWishIsToldAndNotEverySecond(){
        val minute=60_000L;val task=AwayTask(ask(),"SERIES","s","m",10,mapOf("1x1" to "a","1x2" to "b"))
        fun row(at:Long,place:Long,seen:Boolean=false)=WatchProgress("s","x",MediaKind.EPISODE,"l",place,100,at,"t",seen=seen)
        assertTrue("Watched before it was asked",awayPlaces(task,mapOf("a" to row(9,50))).isEmpty())
        val going=awayPlaces(task,mapOf("a" to row(20,50),"other" to row(20,50)));assertEquals(mapOf("1x1" to AwayPlace(50,100,20,false)),going)
        assertFalse("Still watching",awayMoved(emptyMap(),going,20+minute));assertTrue("Stopped for a while",awayMoved(emptyMap(),going,20+11*minute));assertFalse("Told already",awayMoved(going,going,20+11*minute))
        assertTrue("Finished counts at once",awayMoved(going,awayPlaces(task,mapOf("a" to row(30,100,true))),31))
    }
    @Test fun aPlaceIsOfferedOnceAndNeverReplacesSomethingNewer(){
        val got=wish(report=AwayReport(id,1,mapOf("1x1" to AwayState.READY),mapOf("1x1" to AwayPlace(50,100,20,false))))
        assertEquals(1,got.news.size);assertTrue(got.copy(taken=20).news.isEmpty())
        val m=Media("e","s","Deel",MediaKind.EPISODE,"https://a.invalid/1.mkv",seriesId="m",season=1,episode=1);val place=AwayPlace(50,100,20,false)
        val taken=awayWatch(m,place,null)!!;assertEquals(50L,taken.resume());assertFalse(taken.seen);assertTrue(taken.matches(m))
        assertNull("Watched here later",awayWatch(m,place,taken.copy(lastPlayed=21)));assertTrue("Seen stays seen",awayWatch(m,place,taken.copy(lastPlayed=5,seen=true))!!.seen)
    }
}
