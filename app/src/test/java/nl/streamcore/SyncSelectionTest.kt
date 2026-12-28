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
    @Test fun theGuideFollowsTheChannelsOnce(){
        val tv=SyncSelection(SyncSelection.TV)
        assertTrue(guideFollows(tv,channels=true,wanted=true))
        assertTrue(guideFollows(SyncSelection(SyncSelection.CATALOG),channels=true,wanted=true))
        assertFalse("Switched off for this source",guideFollows(tv,channels=true,wanted=false))
        assertFalse("The channels failed or were not asked for",guideFollows(tv,channels=false,wanted=true))
        assertFalse("Already part of this sync",guideFollows(SyncSelection(SyncSelection.TV or SyncSelection.EPG),channels=true,wanted=true))
        assertFalse("A trial portion",guideFollows(SyncSelection(SyncSelection.TV,portion=true),channels=true,wanted=true))
    }
}
