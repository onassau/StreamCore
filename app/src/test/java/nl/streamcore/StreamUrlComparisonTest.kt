package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class StreamUrlComparisonTest {
    @Test fun comparesExactLocalHttpUrlsWithoutNormalizing(){
        val first="https://example.test/assets/100.mp4?quality=hd"
        assertEquals(true,streamUrlComparison(first,first))
        assertEquals(false,streamUrlComparison(first,first.replace("100.mp4","101.mp4")))
        assertEquals(false,streamUrlComparison(first,first.replace("quality=hd","quality=sd")))
        assertNull(streamUrlComparison(first,""))
        assertNull(streamUrlComparison("file:///movie.mp4","file:///movie.mp4"))
        assertEquals("https://example.test/…",safeStreamOrigin(first))
        assertFalse(streamUrlComparisonLabel(first,first).contains("100.mp4"))
    }
}
