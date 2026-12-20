package nl.streamcore

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SeriesIntelligenceDeviceTest {
    @Test fun observationPayloadRoundTripsWithoutRawUrls(){
        val parent=Media("series","source","Test show",MediaKind.SERIES,"")
        val a=Media("episode","source","Test S1E1",MediaKind.EPISODE,"https://example.test/episode",seriesId=parent.id,season=1,episode=1)
        val first=observeSeries(parent,listOf(a),null,1)!!
        val b=a.copy(id="episode2",episode=2,url="https://example.test/episode2")
        val next=observeSeries(parent,listOf(a,b),first,2)!!
        val map=mapOf(next.parent to next)
        val raw=encodeSeriesObservations(map)
        assertFalse(raw.contains("example.test"))
        assertEquals(map,decodeSeriesObservations(raw))
        // Store uses Android Keystore and AtomicFile; load through a separate instance.
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val initial=Store(context).seriesObservations()
        try{
            Store(context).saveSeriesObservations(map)
            assertEquals(map,Store(context).seriesObservations())
        }finally{Store(context).saveSeriesObservations(initial)}
    }
}
