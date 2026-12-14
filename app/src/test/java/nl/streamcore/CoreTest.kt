package nl.streamcore
import org.junit.Test
import org.junit.Assert.*
class CoreTest {
    private val source=Source(name="Demo",url="https://example.test/list.m3u")
    @Test fun xtreamCredentials() { val x=xtream(source.copy(url="https://example.test/get.php?username=a%2Bb&password=x%26y"))!!; assertEquals("a+b",x.user); assertEquals("x&y",x.password); assertTrue(x.api().contains("username=a%2Bb&password=x%26y")) }
    @Test fun noAccountForPlainM3u() { assertNull(xtream(source)) }
    @Test fun hlsSingleStream() { val p=M3u.parse("#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6,\na.ts",source); assertTrue(p.isHls); assertEquals(1,p.media.size) }
    @Test fun groupedSeries() { val p=M3u.parse("#EXTM3U\n#EXTINF:-1,Test S01E02\nseries/a.mp4",source); assertTrue(p.media.any { it.kind==MediaKind.SERIES }); assertTrue(p.media.any { it.episode==2 }) }
    @Test fun blocksHttpWithoutConsent() { assertTrue(runCatching{validateUrl("http://example.test",false)}.isFailure) }
    @Test fun expiry() { assertEquals(1813276800000L,expiryMillis("1813276800")); assertNull(expiryMillis("0")) }
}
