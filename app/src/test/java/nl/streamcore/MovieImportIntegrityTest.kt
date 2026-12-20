package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class MovieImportIntegrityTest {
    private val movie=Media("first","demo","Film (2026)",MediaKind.MOVIE,"https://example.test/movie/synthetic/100.mp4","NL | Films")
    private fun key(media:Media)=movieImportKey(media){it.joinToString("\u0000")}
    @Test fun exactEndpointAliasCannotConsumePortionQuota(){
        val guard=MovieImportIntegrity()
        guard.seed(key(movie))
        val quota=PortionMediaLimiter(mapOf("MOVIE" to mutableSetOf(movie.id)),limit=1)
        fun admit(m:Media):Boolean {
            val k=key(m)
            if(!guard.isNew(k) || !quota.accept(m))return false
            guard.admitted(k)
            return true
        }
        assertFalse(admit(movie.copy(id="alias",title="Renamed film")))
        assertTrue(admit(movie.copy(id="new",url=movie.url.replace("100","101"))))
        assertEquals(1,guard.incomingAliases)
        assertEquals(1,guard.differentEndpoints)
    }
    @Test fun fullImportDoesNotDuplicateEndpointEvenIfTitleAndIdDiffer(){
        val guard=MovieImportIntegrity()
        guard.admitted(key(movie))
        assertFalse(guard.isNew(key(movie.copy(id="alias",title="Another label"))))
        assertFalse(guard.isNew(key(movie.copy(url=movie.url+"?quality=HD"))))
        assertEquals(1,guard.incomingAliases)
        assertEquals(1,guard.repeatedIds)
    }
    @Test fun differentPathQueryHostOrGroupRemainDistinct(){
        val guard=MovieImportIntegrity()
        guard.admitted(key(movie))
        val alternatives=listOf(
            movie.copy(id="path",url=movie.url.replace("100","101")),
            movie.copy(id="query",url=movie.url+"?quality=SD"),
            movie.copy(id="host",url=movie.url.replace("example.test","other.example.test")),
            movie.copy(id="group",group="BE | Films")
        )
        for(m in alternatives){assertTrue(guard.isNew(key(m)));guard.admitted(key(m))}
        assertEquals(3,guard.differentEndpoints)
        assertEquals(0,guard.incomingAliases)
        assertNotEquals(key(movie).endpoint,key(movie.copy(source="other")).endpoint)
        assertNull(key(movie.copy(url="")).endpoint)
    }
    @Test fun existingAliasesAreCountedButNotSilentlyDeleted(){
        val guard=MovieImportIntegrity()
        guard.seed(key(movie))
        guard.seed(key(movie.copy(id="legacy-alias")))
        assertEquals(1,guard.existingAliases)
        assertFalse(guard.isNew(key(movie.copy(id="third"))))
        assertEquals(1,guard.incomingAliases)
    }
    @Test fun m3uTitleChangeReallyCreatesDifferentLocalId(){
        val source=Source("demo","Fixture","https://example.test/list.m3u",SourceKind.M3U)
        fun parse(title:String)=M3u.parse("#EXTM3U\n#EXTINF:-1 group-title=\"NL | Films\",$title\n"+movie.url,source).media.single()
        val first=parse("Film (2026)")
        val second=parse("Film (2026) HD")
        assertNotEquals(first.id,second.id)
        val guard=MovieImportIntegrity()
        guard.seed(key(first))
        assertFalse(guard.isNew(key(second)))
    }
}
