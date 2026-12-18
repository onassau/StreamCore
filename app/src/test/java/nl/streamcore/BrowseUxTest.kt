package nl.streamcore

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class BrowseUxTest {
    @Test fun compactScoresRoundAndPromoteWithoutChangingRawValues(){
        val nl=Locale.forLanguageTag("nl-NL")
        val en=Locale.US
        for((n,expected) in listOf(0 to "0",99 to "99",100 to "0,1k",450 to "0,5k",
            950 to "1k",1000 to "1k",1250 to "1,3k",4487 to "4,5k",11000 to "11k",
            12400 to "12,4k",999949 to "999,9k",999950 to "1m",1250000 to "1,3m")){
            assertEquals(expected,compactVotes(n,nl))
            assertEquals(expected.replace(',','.'),compactVotes(n,en))
        }
    }
    @Test fun exactProgressSamplingHasBoundedBatchAndTimeCadence(){
        val cadence=ImportProgressCadence()
        assertTrue(cadence.due(0))
        repeat(7){assertFalse(cadence.due(10L+it))}
        assertTrue(cadence.due(18))
        assertFalse(cadence.due(767))
        assertTrue(cadence.due(768))
        assertTrue(cadence.due(769,force=true))
    }
    @Test fun navigationOnlyIntersectsExistingFilters(){
        val groups=listOf(BrowseGroup("NL","NL | Basis",3),BrowseGroup("NL","",1),BrowseGroup("DE","DE | Sport",2))
        val choice=BrowseChoice(excludedRegions=setOf("DE"))
        assertEquals(2,allowedTvGroups(groups,choice).size)
        assertEquals(listOf(groups[1]),allowedTvGroups(groups,choice.copy(groupRegion="NL")))
        assertEquals(listOf(groups[0]),allowedTvGroups(groups,choice.copy(groupRegion="NL",group="NL | Basis")))
        assertEquals(TvNavigation(),TvNavigation("DE","DE | Sport",setOf("DE")).reconcile(allowedTvGroups(groups,choice)))
        assertEquals("NL",TvNavigation("NL","Removed").reconcile(groups).country)
        assertNull(TvNavigation("NL","Removed").reconcile(groups).category)
        assertEquals("",TvNavigation("NL","").reconcile(groups).category)
        assertEquals("Basis",tvGroupLabel("NL | Basis"))
        assertEquals("NPO START",tvGroupLabel("NPO START"))
    }
}
