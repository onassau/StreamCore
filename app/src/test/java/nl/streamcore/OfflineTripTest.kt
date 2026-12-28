package nl.streamcore

import nl.streamcore.ipc.*
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class OfflineTripTest{
    private val hour=3_600_000L
    private fun film(id:String,state:OfflineState=OfflineState.READY,have:Long=100,total:Long=100)=OfflineItem(id,OfflineCard("Film $id"),state,null,have,total)
    private fun part(n:Int,state:OfflineState=OfflineState.READY)=OfflineItem("e$n",OfflineCard("Deel $n","Serie",1,n),state,null,100,100)
    private fun seen(at:Long,done:Boolean=false,length:Long=20*60_000L,place:Long=0)=WatchProgress("s","x",MediaKind.EPISODE,"l",place,length,at,"t",seen=done)

    @Test fun planAndChecksComeBackAsTheyWere(){
        val travel=OfflineTravel(OfflineTrip("Oostenrijk",10*hour,360,setOf("a","b")),mapOf("a" to OfflineCheck(true,5_400_000,listOf("nl","en"),100)),true)
        assertEquals(travel,OfflineTravel.decode(travel.encode()))
        assertEquals(OfflineTravel(loaded=true),OfflineTravel.decode(OfflineTravel().encode()))
    }
    @Test fun newTripLeavesTheNextMorningAndLeavesOutWhatFailed(){
        val zone=ZoneId.of("Europe/Amsterdam");val now=ZonedDateTime.of(2026,12,31,23,30,0,0,zone).toInstant().toEpochMilli()
        val trip=newTrip(listOf(film("a"),film("b",OfflineState.LOADING),film("c",OfflineState.FAILED)),now,zone)
        assertEquals(ZonedDateTime.of(2027,1,1,7,0,0,0,zone).toInstant().toEpochMilli(),trip.departure);assertEquals(setOf("a","b"),trip.titles)
    }
    @Test fun aTripIsBeforeUnderWayAndOver(){
        val trip=OfflineTrip("",10*hour,120)
        assertFalse(trip.under(10*hour-1));assertTrue(trip.under(10*hour));assertTrue(trip.under(12*hour-1));assertFalse(trip.under(12*hour));assertTrue(trip.over(12*hour))
    }
    @Test fun watchingTimeCountsRealLengthsAndSaysWhenItGuesses(){
        val travel=OfflineTravel(checks=mapOf("a" to OfflineCheck(true,90*60_000L,emptyList(),100)))
        val length={i:OfflineItem->offlineMinutes(i,travel,null)}
        assertEquals(OfflineSpan(90,true),offlineSpan(listOf(film("a")),length))
        assertEquals("A film and an episode of unknown length",OfflineSpan(90+100+30,false),offlineSpan(listOf(film("a"),film("b"),part(1)),length))
        assertEquals(20,offlineMinutes(film("b"),travel,seen(1)))
    }
    @Test fun onlyWhatPlayedIsReadyToLeave(){
        val travel=OfflineTravel(checks=mapOf("good" to OfflineCheck(true,1,emptyList(),100),"bad" to OfflineCheck(false,0,emptyList(),100),"old" to OfflineCheck(true,1,emptyList(),70)))
        assertEquals(OfflineVerdict.GOOD,offlineVerdict(film("good"),travel));assertEquals(OfflineVerdict.BAD,offlineVerdict(film("bad"),travel))
        assertEquals("Another file than the one that was checked",OfflineVerdict.CHECK,offlineVerdict(film("old"),travel))
        assertEquals(OfflineVerdict.CHECK,offlineVerdict(film("new"),travel));assertEquals(OfflineVerdict.BUSY,offlineVerdict(film("good",OfflineState.LOADING),travel))
        assertEquals(OfflineVerdict.BAD,offlineVerdict(film("new",OfflineState.FAILED),travel))
    }
    @Test fun spaceCountsWhatStillHasToComeIn(){
        assertEquals(70L to true,offlineToCome(listOf(film("a"),film("b",OfflineState.LOADING,30,100))))
        assertEquals("A title without a size makes it a minimum",0L to false,offlineToCome(listOf(film("a"),film("b",OfflineState.QUEUED,0,-1))))
    }
    @Test fun childSeesOnlyWhatWasChosenAndWhatPlays(){
        val items=listOf(film("a"),film("b"),film("c",OfflineState.LOADING),part(1))
        assertEquals(listOf("a"),kidsTiles(items,setOf("a","c")).map{it.key});assertTrue(kidsTiles(items,emptySet()).isEmpty())
    }
    @Test fun lastWatchedComesFirstAndGoesOnWithTheNextEpisode(){
        val tiles=offlineTiles(listOf(film("a"),film("b"),part(1),part(2)));val series=tiles.single{it.series}
        val progress=mapOf("a" to seen(50,done=true),"b" to seen(10),"e1" to seen(40,done=true))
        assertEquals(series,kidsFirst(tiles){progress[it.id]});assertEquals("e2",kidsNext(series){progress[it.id]}?.id)
        assertEquals("Everything seen starts over","e1",kidsNext(series){seen(1,true)}?.id)
        assertNull(kidsFirst(emptyList()){null})
    }
    @Test fun arrivalIsToldInFilmsAndEpisodes(){
        val travel=OfflineTravel(OfflineTrip("",0,120));val series=offlineTiles(listOf(part(1),part(2))).single();val progress={_:OfflineItem->seen(1)}
        assertEquals(tr("Nog {0} afleveringen, dan zijn we er",3),kidsArrival(series,series.items[0],travel,60*60_000L,progress))
        assertEquals(tr("Nog 1 aflevering, dan zijn we er"),kidsArrival(series,series.items[0],travel,95*60_000L,progress))
        assertEquals(tr("We zijn er bijna!"),kidsArrival(series,series.items[0],travel,110*60_000L,progress))
        assertNull("Not on the road",kidsArrival(series,series.items[0],travel,120*60_000L,progress));assertNull("Length unknown",kidsArrival(series,series.items[0],travel,1){null})
        val film=offlineTiles(listOf(film("a"))).single();val half={_:OfflineItem->seen(1,length=100*60_000L,place=70*60_000L)}
        assertEquals("Thirty minutes are left of it",tr("Past nog voor we er zijn"),kidsArrival(film,film.items[0],travel,85*60_000L,half))
        assertEquals(tr("We zijn er al voor het einde"),kidsArrival(film,film.items[0],travel,100*60_000L,half))
    }
}
