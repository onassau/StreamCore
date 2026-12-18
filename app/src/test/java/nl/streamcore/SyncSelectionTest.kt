package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class SyncSelectionTest {
    @Test fun legacyRequestsKeepTheirOriginalMeaning() {
        assertEquals(listOf("TV","MOVIE","SERIES","EPISODE"),SyncSelection.fromInput(null,false).catalogKinds)
        assertTrue(SyncSelection.fromInput(null,true).epg)
        assertTrue(SyncSelection.fromInput(null,true).mediaKinds.isEmpty())
    }
    @Test fun seriesIncludesEpisodesButLeavesOtherKindsUntouched() {
        val plan=SyncSelection(SyncSelection.SERIES or SyncSelection.EPG)
        assertEquals(listOf(MediaKind.SERIES),plan.mediaKinds)
        assertEquals(listOf("SERIES","EPISODE"),plan.catalogKinds)
        assertTrue(plan.epg)
        assertFalse(SyncSelection(SyncSelection.TV).epg)
    }
    @Test fun invalidRequestsAreRejected() {
        assertTrue(runCatching{SyncSelection(0)}.isFailure)
        assertTrue(runCatching{SyncSelection(16)}.isFailure)
    }
}
