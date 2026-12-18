package nl.streamcore

import org.junit.Assert.*
import org.junit.Test
import okhttp3.HttpUrl.Companion.toHttpUrl

class ArtworkPolicyTest {
    private val source=Source(id="source",name="Test",url="https://example.test")
    private val media=Media("id","source","Film",MediaKind.MOVIE,logo="https://images.example.test/poster.jpg")
    @Test fun onlyProviderSuppliedHttpOrHttpsArtworkIsAllowed() {
        assertEquals(media.logo,artworkUrl(media,source))
        assertNull(artworkUrl(media,null))
        assertNull(artworkUrl(media,source.copy(id="other")))
        assertNull(artworkUrl(media,source.copy(enabled=false)))
        for(url in listOf("","file:///etc/passwd","content://media/1","data:image/png;base64,abc","https://user:pass@example.test/a","https://example.test/a#fragment","/relative.jpg")){
            assertNull(url,artworkUrl(media.copy(logo=url),source))
        }
        val http=media.copy(logo="http://example.test/logo.png")
        assertNull(artworkUrl(http,source))
        assertEquals(http.logo,artworkUrl(http,source.copy(allowHttp=true)))
    }
    @Test fun vodAliasesSkipInvalidPrimaryAndLimitDistinctFallbacks(){
        val cover="https://images.example.test/cover.jpg"
        val poster="https://images.example.test/poster.png"
        val row=mapOf("stream_icon" to "null","cover" to cover,"movie_image" to cover,"cover_big" to poster,"poster" to "https://images.example.test/third.jpg","poster_url" to "https://images.example.test/fourth.jpg")
        assertEquals(listOf(cover,poster,"https://images.example.test/third.jpg"),movieArtwork(row,false))
        assertEquals(listOf(cover),movieArtwork(mapOf("stream_icon" to "http://example.test/unsafe.jpg","cover" to cover),false))
        assertEquals(listOf("http://example.test/unsafe.jpg",cover),movieArtwork(mapOf("stream_icon" to "http://example.test/unsafe.jpg","cover" to cover),true))
        val movie=media.copy(logo="null",artworkAlternatives=listOf(cover,poster,"file:///bad"))
        assertEquals(listOf(cover,poster),artworkUrls(movie,source))
        assertTrue(artworkUrls(movie,source.copy(enabled=false)).isEmpty())
        assertTrue(artworkUrls(movie.copy(kind=MediaKind.TV),source).isEmpty())
    }
    @Test fun artworkRedirectNeverLeavesOriginalOrigin(){
        val origin="https://images.example.test/start.jpg".toHttpUrl()
        assertEquals("https://images.example.test/new.jpg",artworkRedirect(origin,origin,"/new.jpg").toString())
        for(target in listOf("https://other.example.test/a","http://images.example.test/a","https://images.example.test:444/a","https://user:pass@images.example.test/a","/a#fragment","file:///etc/passwd","//other.example.test/a")){
            assertNull(target,artworkRedirect(origin,origin,target))
        }
    }
    @Test fun cacheIdentityIsHashedAndSourceScoped(){
        val url="https://example.test/a?password=secret"
        val key=artworkCacheKey(media,url)
        assertEquals(64,key.length)
        assertFalse(key.contains("secret"))
        assertNotEquals(key,artworkCacheKey(media.copy(source="other"),url))
    }
}
