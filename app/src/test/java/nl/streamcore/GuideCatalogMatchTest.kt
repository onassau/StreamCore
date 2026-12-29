package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

/** What stands in the guide and in the own catalog may be called the same without being the same. */
class GuideCatalogMatchTest{
    private fun programme(title:String,minutes:Int)=VisibleProgramme("s","g","p","c",title,0,minutes*60_000L,ByteArray(0))
    private fun film(title:String)=Media(title,"s",title,MediaKind.MOVIE,"https://example.test/a.mp4")
    private fun series(title:String)=Media(title,"s",title,MediaKind.SERIES)

    @Test fun titleAndYearTogetherAreCertain(){
        val own=listOf(film("NL | Koraal (1987)"),film("NL | Koraal (2021) [4K]"))
        val match=guideMatch(programme("Koraal",85),ProgrammeDetails(date="2021"),own)!!
        assertTrue(match.certain);assertEquals(2021,match.media.identity().year)
        assertTrue("A premiere abroad a year earlier",guideMatch(programme("Koraal",85),ProgrammeDetails(date="20200911"),own)!!.certain)
        assertTrue("The year in the title of the guide",guideMatch(programme("Koraal (2021)",85),ProgrammeDetails(),own)!!.certain)
    }
    @Test fun withoutAYearItIsOnlyPossible(){
        assertNull(guideMatch(programme("Koraal",50),ProgrammeDetails(),listOf(film("Koraal (2021)"))))
        assertTrue(guideMatch(programme("Koraal",50),ProgrammeDetails(date="2021"),listOf(film("Koraal (2021)")))!!.certain)
        assertFalse(guideMatch(programme("Koraal",85),ProgrammeDetails(),listOf(film("Koraal (2021)")))!!.certain)
        assertFalse(guideMatch(programme("Koraal",85),ProgrammeDetails(date="2021"),listOf(film("Koraal")))!!.certain)
    }
    @Test fun anotherYearAShortProgrammeOrAnotherTitleIsNoFilm(){
        assertNull(guideMatch(programme("Koraal",85),ProgrammeDetails(date="1987"),listOf(film("Koraal (2021)"))))
        assertNull(guideMatch(programme("Koraal",25),ProgrammeDetails(date="2021"),listOf(film("Koraal (2021)"))))
        assertNull(guideMatch(programme("Koraal 2",85),ProgrammeDetails(date="2021"),listOf(film("Koraal (2021)"))))
    }
    @Test fun anEpisodeIsNeverAFilm(){
        val own=listOf(film("Duinhuis (2019)"),series("Duinhuis"))
        val match=guideMatch(programme("Duinhuis",90),ProgrammeDetails(subTitle="De storm",date="2019"),own)!!
        assertEquals(MediaKind.SERIES,match.media.kind);assertTrue(match.certain)
        assertFalse(guideMatch(programme("Duinhuis",50),ProgrammeDetails(),own)!!.certain)
    }
}
