package nl.streamcore

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class EpisodeLogicTest{
    private val today=LocalDate.of(2026,12,25)
    private fun plan(season:Int,number:Int,date:LocalDate?)=PlannedEpisode(EpisodeKey(season,number),"",date)
    @Test fun missingUpcomingAndUndatedEpisodesAreToldApart(){
        val plan=(1..5).map{plan(1,it,today.minusDays(40L-it))}+plan(2,1,today)+plan(2,2,today.plusDays(7))+plan(2,3,null)+plan(3,1,null)
        val found=setOf(EpisodeKey(1,1),EpisodeKey(1,2),EpisodeKey(1,5),EpisodeKey(2,1),EpisodeKey(3,1),EpisodeKey(9,9))
        val s=seriesStatus(plan,found,today)
        assertEquals(listOf(listOf(3,4),emptyList<Int>(),emptyList()),s.seasons.map{it.missing})
        assertEquals("Released today counts, tomorrow does not",1,s.seasons[1].released)
        assertEquals("What a source already has is released",1,s.seasons[2].released)
        assertEquals(7 to 5,s.released to s.available);assertFalse(s.complete)
        assertEquals(EpisodeKey(2,2),s.next!!.key)
        assertFalse("Nothing released is not complete",seriesStatus(listOf(plan(1,1,today.plusDays(1))),emptySet(),today).complete)
    }
    @Test fun rangesAreShortAndOrdered(){
        assertEquals("A1–A3, A5, A7, A8",episodeRanges(listOf(8,7,5,3,1,2,2)));assertEquals("",episodeRanges(emptyList()))
    }
    @Test fun calendarGroupsADayAndNeverCallsUnknownMissing(){
        fun title(ref:String,kind:String,day:LocalDate,state:Availability)=ExternalEntry(ref,kind,ref,ref,null,dayMillis(day),state)
        fun episode(ref:String,n:Int,day:LocalDate)=CalendarEpisode(ref,ref,EpisodeKey(1,n),if(n==1)"Start" else "",day)
        val old=today.minusDays(1);val key=PhysicalCatalogKey("s","1")
        val rows=calendarEntries(listOf(title("a","SERIES",old,Availability.AVAILABLE),title("film","MOVIE",today.plusDays(3),Availability.SOON),title("oud","MOVIE",old,Availability.MISSING)),
            listOf(episode("a",1,old),episode("a",2,old),episode("b",1,old),episode("c",1,old),episode("b",2,today.plusDays(2))),
            mapOf("a" to EpisodeInventory(mapOf(EpisodeKey(1,1) to listOf(key)),setOf(key)),"b" to EpisodeInventory(unchecked=setOf(key))),today)
        assertEquals("One line for the premiere and its first episodes",1,rows.count{it.ref=="a"})
        assertEquals(mapOf("a" to CalendarState.PARTLY,"b" to CalendarState.UNKNOWN,"c" to CalendarState.MISSING,"oud" to CalendarState.MISSING),rows.filter{it.date==old}.associate{it.ref to it.state})
        assertEquals("S1 A1, A2",rows.first{it.ref=="a"}.detail);assertEquals("S1 A1 · Start",rows.first{it.ref=="c"}.detail)
        assertEquals(listOf("b","film"),rows.filter{it.state==CalendarState.UPCOMING}.map{it.ref})
        assertEquals(rows.map{it.date}.sorted(),rows.map{it.date});assertEquals(rows.size,rows.map{it.key}.toSet().size)
    }
}
