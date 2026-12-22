package nl.streamcore

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CatalogTimelineTest {
    @Test fun startupRespectsScopeAndFullCursor(){
        val now=100L*DAY_MILLIS
        val cursors=listOf(TimelineCursor("demo","MOVIE",now-3600000),TimelineCursor("demo","SERIES",now-3600000))
        assertEquals(0,dueTimelineMask(0,cursors,now,12))
        assertEquals(SyncSelection.SERIES,dueTimelineMask(SyncSelection.MOVIES or SyncSelection.SERIES,cursors,now,12))
        assertEquals(SyncSelection.MOVIES,dueTimelineMask(SyncSelection.MOVIES,cursors,now,1))
        assertEquals(SyncSelection.EPG,dueTimelineMask(SyncSelection.EPG,cursors,now,12))
    }
    @Test fun languageHintsDoNotClaimUnobservedAudioOrSubtitleTracks(){
        assertTrue(timelinePreferredClaims("NL | Example","",listOf("nl"),emptyList()).isEmpty())
        assertTrue(timelinePreferredClaims("Multi | Example","",listOf("nl"),listOf("nl")).isEmpty())
        assertEquals(listOf("NL audio (provider)"),timelinePreferredClaims("Example NL AUDIO","",listOf("nld"),emptyList()))
        assertTrue(timelinePreferredClaims("Example NL SUBS","",listOf("nl"),emptyList()).isEmpty())
        assertEquals(listOf("NL ondertiteling (provider, techniek onbekend)"),timelinePreferredClaims("Example NL SUBS","",emptyList(),listOf("nl")))
    }
    @Test fun daysFollowLocalTimezoneNotFixed24Hours(){
        val zone=ZoneId.of("Europe/Amsterdam")
        val spring=timelineBounds(LocalDate.of(2026,3,29),zone)
        val autumn=timelineBounds(LocalDate.of(2026,10,25),zone)
        assertEquals(23L*3600000,spring.second-spring.first)
        assertEquals(25L*3600000,autumn.second-autumn.first)
        assertEquals(LocalDate.of(2026,3,29),timelineDay(spring.first,zone))
    }
}
