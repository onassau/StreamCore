package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class BrowseRegionSelectionTest {
    @Test fun defaultSortIsProviderAddedNewestFirst(){
        assertEquals(BrowseSort.ADDED_NEW,BrowseChoice().sort)
    }
    @Test fun regionToggleAndSingleGroupSelectionRetainOtherPreferences(){
        val initial=BrowseChoice(sort=BrowseSort.MANUAL,layout=CatalogLayout.GRID,favorites=true)
        val hidden=initial.toggleRegion("DE").toggleRegion("NL")
        assertEquals(setOf("DE","NL"),hidden.excludedRegions)
        val selected=hidden.selectGroup(BrowseGroup("DE","DE | Films",3))
        assertEquals("DE | Films",selected.group)
        assertEquals("DE",selected.groupRegion)
        assertEquals(setOf("NL"),selected.excludedRegions)
        val restored=selected.toggleRegion("NL")
        assertEquals(initial,restored)
    }
}
