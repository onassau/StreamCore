package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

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
    @Test fun cacheIdentityIsHashedAndSourceScoped(){
        val url="https://example.test/a?password=secret"
        val key=artworkCacheKey(media,url)
        assertEquals(64,key.length)
        assertFalse(key.contains("secret"))
        assertNotEquals(key,artworkCacheKey(media.copy(source="other"),url))
    }
}
