package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class MetadataContractTest {
    private val movie=Media("id","source","NL | Amélie (2001)",MediaKind.MOVIE,url="https://example.test/secret")
    private val record=MetadataRecord("Example","42","Amelie","MOVIE",2001,"Overview",8.0,100)
    @Test fun normalizedQueryIsSeparateFromSourceAndStream(){
        val q=metadataQuery(movie)
        assertEquals("Amélie",q.title)
        assertEquals(2001,q.year)
        assertTrue(q.valid())
        assertFalse(q.toString().contains("secret"))
        assertTrue(metadataMatches(q,record))
        assertFalse(metadataMatches(q,record.copy(year=2002)))
        assertFalse(metadataMatches(q,record.copy(kind="SERIES")))
    }
    @Test fun supportedLanguagePreferencesFallBackSafely(){
        assertEquals("nl-NL",metadataLanguage(null))
        assertEquals("nl-NL",metadataLanguage("invalid"))
        assertEquals("es-ES",metadataLanguage("es-ES"))
        assertEquals("en-US",metadataQuery(movie,metadataLanguage("en-US")).language)
    }
    @Test fun invalidResultsAndCrossSourceCacheKeysAreRejected(){
        assertFalse(record.copy(rating=Double.NaN).valid())
        assertFalse(record.copy(rating=11.0).valid())
        assertFalse(record.copy(overview="x".repeat(2001)).valid())
        assertFalse(record.copy(votes=-1).valid())
        assertNotEquals(metadataCacheKey(movie,"nl-NL"),metadataCacheKey(movie.copy(source="other"),"nl-NL"))
        assertNotEquals(metadataCacheKey(movie,"nl-NL"),metadataCacheKey(movie,"en-US"))
    }
}
