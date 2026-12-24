package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class ProviderIntersectionTest {
    private val session = ByteArray(32) { (it + 1).toByte() }
    @Test fun exactConfiguredHostname() {
        assertEquals("provider.example", ProviderIntersection.domain("https://PROVIDER.example.:8443/a?x=1"))
        assertEquals("xn--bcher-kva.example", ProviderIntersection.domain("https://xn--bcher-kva.example"))
        assertNull(ProviderIntersection.domain("file:///playlist.m3u"))
        assertNull(ProviderIntersection.domain("https://127.0.0.1"))
        assertNull(ProviderIntersection.domain("https://[::1]"))
        assertNull(ProviderIntersection.domain("https://localhost"))
        assertNull(ProviderIntersection.domain("https://provider..example"))
        assertNull(ProviderIntersection.domain("https://bücher.example"))
        assertEquals("other.example", ProviderIntersection.domain("https://provider.example@other.example"))
    }
    @Test fun opaqueTokensAndIntersection() {
        val a = ProviderIntersection.providerToken("https://provider.example/a", session)!!
        val b = ProviderIntersection.providerToken("http://PROVIDER.example.:8080/b", session)!!
        assertEquals(a, b)
        assertNotEquals(a, ProviderIntersection.providerToken("https://sub.provider.example", session))
        assertNotEquals(a, ProviderIntersection.providerToken("https://provider.example", ByteArray(32) { 2 }))
        val x = ProviderIntersection.itemToken(a, "MOVIE:2025:synthetic-x", session)
        val y = ProviderIntersection.itemToken(a, "MOVIE:2025:synthetic-y", session)
        val z = ProviderIntersection.itemToken(a, "MOVIE:2024:synthetic-x", session)
        assertEquals(setOf(x), ProviderIntersection.common(setOf(x, y), setOf(x, z)))
        assertNotEquals(x, ProviderIntersection.itemToken(ProviderIntersection.providerToken("https://other.example", session)!!, "MOVIE:2025:synthetic-x", session))
        assertTrue(runCatching { ProviderIntersection.common(setOf("not-a-token"), setOf(x)) }.isFailure)
        assertTrue(runCatching { ProviderIntersection.providerToken("https://provider.example", ByteArray(1)) }.isFailure)
    }
    /** The receiver scans its whole catalog inside one bounded call. */
    @Test fun catalogScanGivesTheSameTokensAndIsFast() {
        val key = ByteArray(32) { it.toByte() }
        val provider = ProviderIntersection.providerToken("https://provider-a.invalid", key)!!
        val maker = ProviderIntersection.ItemTokens(provider, key)
        for (title in listOf("MOVIE|0|film", "MOVIE|2014|één film", "x")) org.junit.Assert.assertEquals(ProviderIntersection.itemToken(provider, title, key), maker.token(title))
        val started = System.nanoTime()
        val distinct = HashSet<String>()
        repeat(200_000) { distinct.add(maker.token(portableItem("MOVIE", 2014, "NL | Voorbeeldfilm nummer $it (2014)")!!)) }
        org.junit.Assert.assertEquals(200_000, distinct.size)
        val seconds = (System.nanoTime() - started) / 1e9
        println("200000 items in $seconds s")
        org.junit.Assert.assertTrue("$seconds s", seconds < 10)
    }
}
