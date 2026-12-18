package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class StreamDiagnosticsTest {
    @Test fun frameRateUsesElapsedWallTime() {
        assertEquals(24.0,frameOutputRate(100,148,2000)!!,0.001)
        assertEquals(0.0,frameOutputRate(100,100,2000)!!,0.001)
        assertNull(frameOutputRate(100,5,2000))
        assertNull(frameOutputRate(0,20,500))
    }
    @Test fun transferUsesBitsNotBytes() {
        assertEquals(8_000_000.0,transferRate(1_000_000,1000)!!,0.001)
        assertNull(transferRate(0,1000))
        assertNull(transferRate(1000,0))
    }
    @Test fun missingBitratesRemainUnknown() {
        assertEquals("Niet gemeld",formatBitrate(null))
        assertEquals("Niet gemeld",formatBitrate(-1.0))
        assertEquals("Niet gemeld",formatBitrate(Double.NaN))
        assertEquals("2,50 Mbit/s",formatBitrate(2_500_000.0))
    }
}
