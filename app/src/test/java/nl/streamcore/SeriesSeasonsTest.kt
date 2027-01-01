package nl.streamcore

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class SeriesSeasonsTest{
    private val source=Source(id="one",name="Example",url="https://example.test")
    private val series=Media("s","one","Example Series",MediaKind.SERIES,seriesId="7")
    private val today=LocalDate.of(2027,1,1)
    private fun episode(season:Int,number:Int)=Media("$season-$number","one","S${season}E$number",MediaKind.EPISODE,"https://example.test/$season-$number",seriesId="s",season=season,episode=number)
    private fun plan(season:Int,numbers:IntRange,date:LocalDate?=LocalDate.of(2024,1,1))=numbers.map{PlannedEpisode(EpisodeKey(season,it),"",date)}
    private val other=PhysicalCatalogKey("two","x")

    @Test fun seasonsShowWithoutAnAddOn(){
        val list=listOf(episode(2,1),episode(1,1),episode(1,2),Media("special","one","Season 0 Episode 1",MediaKind.EPISODE,"https://example.test/0",seriesId="s"))
        val rows=seasonRows(list,emptyList(),emptyMap(),today)
        assertEquals(listOf(1,2,0),rows.map{it.number})
        assertEquals(listOf("2 afleveringen","1 aflevering"),rows.take(2).map(::seasonText))
        assertTrue(rows.none{it.complete})
        assertEquals("2 seizoenen · 4 afleveringen",seriesSize(list))
        assertEquals("",seriesSize(emptyList()))
    }
    @Test fun completeCountsOnlyWhatOpensHere(){
        val list=listOf(episode(1,1),episode(1,2),episode(2,1),episode(4,1))
        val rows=seasonRows(list,plan(1,1..2)+plan(2,1..3)+plan(3,1..2)+plan(4,1..2)+plan(5,1..8,LocalDate.of(2027,3,1)),
            mapOf(EpisodeKey(2,2) to listOf(other),EpisodeKey(3,1) to listOf(other),EpisodeKey(1,1) to listOf(other)),today).associateBy{it.number}
        assertTrue(rows[1]!!.complete);assertEquals("2 afleveringen · compleet",seasonText(rows[1]!!))
        assertFalse(rows[2]!!.complete);assertEquals("1 van 3 afleveringen · meer bij een andere bron",seasonText(rows[2]!!));assertEquals(listOf(3),rows[2]!!.missing)
        assertEquals(other,rows[3]!!.elsewhere);assertEquals("1 van 2 bij een andere bron",seasonText(rows[3]!!))
        assertEquals("1 van 2 afleveringen",seasonText(rows[4]!!));assertNull(rows[4]!!.elsewhere)
        assertTrue(seasonText(rows[5]!!).startsWith("Nog niet uit · "))
    }
    @Test fun manySeasonsStartWhereSomebodyIs(){
        val rows=seasonRows((1..12).map{episode(it,1)},emptyList(),emptyMap(),today)
        assertEquals(listOf(4,5,6,7,8,9),shownSeasons(rows,"4",false).map{it.number})
        assertEquals((7..12).toList(),shownSeasons(rows,"12",false).map{it.number})
        assertEquals((1..6).toList(),shownSeasons(rows,null,false).map{it.number})
        assertEquals(12,shownSeasons(rows,"4",true).size)
    }
    @Test fun aListIsKeptForAMomentAndOnlyForTheSameSource(){
        var now=1_000L;val lists=EpisodeLists{now};val list=listOf(episode(1,1))
        lists.put(source,series,emptyList());assertNull(lists.get(source,series))
        lists.put(source,series,list);assertEquals(list,lists.get(source,series))
        assertNull(lists.get(source.copy(password="other"),series))
        now+=EpisodeLists.KEEP;assertNull(lists.get(source,series))
    }
}
