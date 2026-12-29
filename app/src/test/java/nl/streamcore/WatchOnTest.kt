package nl.streamcore

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class WatchOnTest{
    private val id="00000000-0000-4000-8000-000000000001";private val hour=60*60_000L;private val now=100*hour
    private fun ask(revision:Int=1,at:Long=now,stop:Boolean=false,episode:EpisodeKey?=null)=WatchAsk(id,revision,WatchSpot(episode,43*60_000L,2*hour),at,"Telefoon",stop)
    private fun sent(ask:WatchAsk=ask(),reply:WatchReply?=null)=WatchSent(ask,"0123456789abcdef","Tablet","MOVIE","s","m","Film",reply)
    private fun place(at:Long=now,position:Long=43*60_000L,seen:Boolean=false,device:String="00112233aabbccdd",episode:EpisodeKey?=null)=WatchPlace(device,"Tablet",WatchSpot(episode,position,2*hour),at,seen,WatchOnWire.who("Sam"))
    private fun known(place:WatchPlace=place(),kind:String="MOVIE",media:String="m",others:List<Pair<String,String>> = emptyList(),profile:String=DEFAULT_WATCH_PROFILE)=WatchKnown(place,kind,"s",media,"Titel",others,profile)
    private fun row(at:Long,media:String="m",kind:MediaKind=MediaKind.MOVIE,series:String="")=WatchProgress("s",media,kind,"l",1,100,at,"t",seriesId=series)

    @Test fun messagesAndBookComeBackAsTheyWere(){
        for(a in listOf(ask(),ask(episode=EpisodeKey(2,5)),ask(stop=true)))assertEquals(a,WatchAsk.decode(a.encode()))
        val answer=WatchAnswer(id,2,WatchReply.LATER);assertEquals(answer,WatchAnswer.decode(answer.encode()));assertEquals(place(),WatchPlace.decode(place().encode()))
        val book=WatchBook(listOf(sent(),sent(reply=WatchReply.WATCHING)),listOf(WatchCall(ask(),"MOVIE","s","m","Film",now,WatchReply.UNABLE)),listOf(known(others=listOf("s2" to "x"))),listOf(known()),true)
        assertEquals(book,WatchBook.decode(book.encode()))
    }
    /** A film is named by the bundle, as a token. The message itself has no title, source or address. */
    @Test fun messageNamesOnlyThePlaceAndTheDevice(){
        assertEquals(setOf("v","id","rev","at","from","stop","position","duration"),JSONObject(String(ask().encode())).keys().asSequence().toSet())
        assertEquals(setOf("v","device","from","at","seen","who","position","duration"),JSONObject(String(place().encode())).keys().asSequence().toSet())
    }
    @Test fun laterFieldsAreIgnoredAndStrangeMessagesRefused(){
        val good=JSONObject(String(ask().encode()));assertEquals(ask(),WatchAsk.decode(JSONObject(good.toString()).put("room","woonkamer").toString().toByteArray()))
        for((name,value) in listOf("v" to 2,"id" to "x","rev" to 0,"at" to 0,"position" to -1,"position" to 3*hour,"episode" to "1x1; DROP"))
            assertTrue(name,runCatching{WatchAsk.decode(JSONObject(good.toString()).put(name,value).toString().toByteArray())}.isFailure)
        assertTrue(runCatching{WatchAnswer.decode("""{"v":1,"id":"$id","rev":1,"reply":"SOLD"}""".toByteArray())}.isFailure)
        assertTrue(runCatching{WatchPlace.decode(JSONObject(String(place().encode())).put("device","Tablet van Kelly").toString().toByteArray())}.isFailure)
    }
    /** Every kind of message has tokens of its own, so an earlier StreamCore finds nothing in common and stops there. */
    @Test fun keysAndRowsAreToldApart(){
        val session=ByteArray(32){7};val keys=(listOf(session)+Parcel.namespaces.values.map{it(session)}).map{ProviderIntersection.providerToken("https://provider-a.invalid",it)}
        assertEquals(3,Parcel.namespaces.size);assertEquals("Every kind has a key of its own",keys.size,keys.toSet().size)
        for(type in listOf(WatchOnWire.ASK,WatchOnWire.ANSWER,WatchOnWire.PLACE)){val row=WatchOnWire.row(type,id);assertEquals(type to id,WatchOnWire.parse(row));assertNull(AwayWire.parse(row));assertTrue(Parcel.known(row))}
        assertNull(WatchOnWire.parse(AwayWire.wishRow(id)));assertNull(WatchOnWire.parse("watch:film-1"));assertFalse(Parcel.known("film-1"))
        assertTrue(BundleWire.uuid(WatchOnWire.answerRef(id)));assertTrue(BundleWire.uuid(WatchOnWire.placeRef("MOVIE","s","m","a")));assertNotEquals(WatchOnWire.placeRef("MOVIE","s","m","a"),WatchOnWire.placeRef("SERIES","s","m","a"));assertNotEquals(WatchOnWire.placeRef("MOVIE","s","m","a"),WatchOnWire.placeRef("MOVIE","s","m","b"))
    }
    @Test fun aQuestionWaitsForSomeTimeAndCanBeTakenBack(){
        val (one,fresh)=watchReceive(WatchBook(loaded=true),ask(),"MOVIE","s","m","Film",now);assertTrue(fresh);assertEquals(id,one.call(now)!!.id)
        assertFalse("The same message twice",watchReceive(one,ask(),"MOVIE","s","m","Film",now).second)
        assertNull("Nobody answered tonight",one.call(now+13*hour))
        val late=watchReceive(WatchBook(loaded=true),ask(at=now-13*hour),"MOVIE","s","m","Film",now);assertFalse("Arrived when it no longer matters",late.second);assertNull(late.first.call(now))
        val (gone,told)=watchReceive(one,ask(2,stop=true),"MOVIE","s","m","Film",now);assertTrue(told);assertNull(gone.call(now))
        assertFalse("Nothing to take back",watchReceive(WatchBook(loaded=true),ask(stop=true),"MOVIE","s","m","Film",now).second)
        val refused=one.copy(calls=one.calls.map{it.copy(reply=WatchReply.LATER)});assertNull(refused.call(now))
        assertNotNull("Sent again, asked again",watchReceive(refused,ask(2),"MOVIE","s","m","Film",now).first.call(now))
    }
    @Test fun onlyTheDeviceThatAskedTakesTheReply(){
        assertNull(watchAnswer(WatchBook(loaded=true),WatchAnswer(id,1,WatchReply.LATER)).second)
        val (book,changed)=watchAnswer(WatchBook(listOf(sent())),WatchAnswer(id,1,WatchReply.WATCHING));assertEquals(true,changed);assertEquals(WatchReply.WATCHING,book.sent.single().reply)
        assertEquals(false,watchAnswer(book,WatchAnswer(id,1,WatchReply.WATCHING)).second);assertEquals("A reply to an earlier question",false,watchAnswer(WatchBook(listOf(sent(ask(2)))),WatchAnswer(id,1,WatchReply.LATER)).second)
    }
    @Test fun statusSaysWhatHelps(){
        assertEquals(tr("Wacht tot dit toestel bereikbaar is"),watchText(sent(),PeerSyncState.WAITING,now));assertEquals(tr("Staat daar op het scherm, wacht op antwoord"),watchText(sent(),PeerSyncState.APPLIED,now))
        assertEquals(tr("Nu niet, zegt iemand daar"),watchText(sent(reply=WatchReply.LATER),PeerSyncState.APPLIED,now));assertEquals(tr("Geen antwoord gekregen"),watchText(sent(),PeerSyncState.APPLIED,now+13*hour))
        assertTrue(watchPending(sent(),null,now));assertTrue(watchPending(sent(),PeerSyncState.APPLIED,now))
        for(s in listOf(PeerSyncState.NO_MATCH,PeerSyncState.NO_KNOWLEDGE,PeerSyncState.FAILED))assertFalse("Can be sent again after $s",watchPending(sent(),s,now))
        assertFalse(watchPending(sent(reply=WatchReply.LATER),PeerSyncState.APPLIED,now))
    }
    @Test fun aPlaceIsOfferedUntilThisDeviceKnowsBetter(){
        val (book,fresh)=watchKeep(WatchBook(loaded=true),known());assertTrue(fresh);assertEquals(1,watchOffers(book,emptyList()).size)
        assertEquals("Watched here before",1,watchOffers(book,listOf(row(now-1))).size);assertTrue("Watched here after",watchOffers(book,listOf(row(now+1))).isEmpty());assertEquals("Another film",1,watchOffers(book,listOf(row(now+1,"other"))).size)
        assertFalse("An older place never wins",watchKeep(book,known(place(now-1))).second)
        val done=watchKeep(book,known(place(now+5,seen=true))).first;assertEquals(1,done.far.size);assertTrue("Finished there",watchOffers(done,emptyList()).isEmpty())
        assertTrue("Hardly begun",watchOffers(watchKeep(WatchBook(),known(place(position=20_000))).first,emptyList()).isEmpty())
        assertEquals("Two devices, two places",2,watchKeep(book,known(place(device="ffffffffffffffff"))).first.far.size)
        val series=watchKeep(WatchBook(),known(place(episode=EpisodeKey(1,2)),"SERIES","show")).first
        assertTrue("Another episode here, later",watchOffers(series,listOf(row(now+1,"e3",MediaKind.EPISODE,"show"))).isEmpty())
    }
    @Test fun everyProfileHasItsOwnPlaces(){
        assertEquals("The same name is the same person",WatchOnWire.who("Sam"),WatchOnWire.who(" sam "));assertNotEquals(WatchOnWire.who("Sam"),WatchOnWire.who("Kim"))
        assertFalse("The name itself stays here",String(place().encode()).contains("Sam"))
        val kim=ProfileContext(id);val book=watchKeep(watchKeep(WatchBook(),known()).first,known(place(now-1),profile=id)).first
        assertEquals(2,book.far.size);assertEquals(now-1,watchOffers(book,emptyList(),kim).single().place.at);assertEquals(now,watchOffers(book,emptyList()).single().place.at)
        fun first(name:String)=LocalProfile(ProfileContext.LOCAL,name,true)
        assertFalse("Everybody's first name",WatchOn.named(first("Eigenaar")));assertFalse(WatchOn.named(first("owner")));assertTrue(WatchOn.named(first("Sam")));assertTrue(WatchOn.named(LocalProfile(kim,"Kim",false)))
    }
    @Test fun aPlaceBelongsToEveryStreamOfTheTitle(){
        val k=known(others=listOf("s" to "m2"))
        fun film(id:String,kind:MediaKind=MediaKind.MOVIE)=Media(id,"s","Film",kind)
        assertTrue(k.of(film("m")));assertTrue(k.of(film("m2")));assertFalse(k.of(film("m3")));assertFalse(k.of(film("m",MediaKind.SERIES)))
    }
    @Test fun notEverySecondIsTold(){
        val first=place();assertTrue(watchMoved(null,first));assertFalse(watchMoved(first,place(now+1,first.spot.position+30_000)));assertTrue(watchMoved(first,place(now+1,first.spot.position+90_000)))
        assertTrue(watchMoved(first,place(seen=true)));assertTrue(watchMoved(place(episode=EpisodeKey(1,1)),place(episode=EpisodeKey(1,2))))
    }
    @Test fun onlyFilmsAndNumberedEpisodesCanBeNamedElsewhere(){
        assertEquals(Triple("MOVIE","m",null),watchTitle(Media("m","s","Film",MediaKind.MOVIE)))
        assertEquals(Triple("SERIES","show",EpisodeKey(1,2)),watchTitle(Media("e","s","Serie S01E02",MediaKind.EPISODE,seriesId="show")))
        assertNull(watchTitle(Media("t","s","Zender",MediaKind.TV)));assertNull(watchTitle(Media("e","s","Los deel",MediaKind.EPISODE,seriesId="show")));assertNull(watchTitle(Media("show","s","Serie",MediaKind.SERIES)))
    }
    /** Only the order between devices depends on it: a question first, then what somebody pressed, then the background. */
    @Test fun whatSomebodyWaitsForGoesBeforeTheBackground(){
        val id="00000000-0000-0000-0000-000000000001"
        for(row in listOf(WatchOnWire.row(WatchOnWire.ASK,id),WatchOnWire.row(WatchOnWire.ANSWER,id)))assertEquals(row,2,KnowledgeSync.priority(row))
        for(row in listOf("film-1",AwayWire.wishRow(id)))assertEquals(row,1,KnowledgeSync.priority(row))
        for(row in listOf(KnowledgeBatch.id(listOf("film-1")),SeriesShareWire.row("f.saga"),WatchOnWire.row(WatchOnWire.PLACE,id),AwayWire.reportRow(id)))assertEquals(row,0,KnowledgeSync.priority(row))
    }
}
