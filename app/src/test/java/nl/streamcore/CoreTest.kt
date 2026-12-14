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

    @Test fun categoryMergePreservesOtherMediaAndRemovesOldEntries() {
        val tv=Media("tv","s","TV",MediaKind.TV)
        val movie=Media("old","s","Old",MediaKind.MOVIE)
        val fresh=Media("new","s","New",MediaKind.MOVIE)
        assertEquals(listOf(tv,fresh),mergeCategory(listOf(tv,movie),MediaKind.MOVIE,listOf(fresh,fresh)))
    }
    @Test fun streamingPlaylistMatchesTextParser() {
        val lines=listOf("#EXTM3U","#EXTINF:-1,Demo","live/a.ts")
        assertEquals(M3u.parse(lines.joinToString("\n"),source),M3u.parseLines(lines.asSequence(),source))
    }
    @Test fun diagnosticDoesNotExposeCredentials() {
        val msg=syncError("TV",java.io.IOException("https://example.test/secret?password=secret"))
        assertFalse(msg.contains("secret"))
        assertFalse(msg.contains("https"))
    }

    @Test fun pastedLinkPreservesEncodedCredentials() {
        val x=parseXtreamLink(" https://example.test:8443/panel/get.php?type=m3u_plus&password=p%26%2B&username=u%40mail&output=ts ")!!
        assertEquals("https://example.test:8443/panel",x.base)
        assertEquals("u@mail",x.user)
        assertEquals("p&+",x.password)
    }
    @Test fun pastedLinkRejectsAmbiguousAndOrdinaryUrls() {
        assertNull(parseXtreamLink("https://example.test/list.m3u8?username=u&password=p"))
        assertNull(parseXtreamLink("https://example.test/get.php?username=u&username=v&password=p"))
        assertNull(parseXtreamLink("https://example.test/get.php?username=u"))
        assertNull(parseXtreamLink("https://example.test/get.php?username=%ZZ&password=p"))
    }
    @Test fun parsedHttpStillRequiresConsent() {
        val x=parseXtreamLink("http://example.test:8080/get.php?username=u&password=p")!!
        assertTrue(runCatching { validateUrl(x.base,false) }.isFailure)
    }
}
