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
    @Test fun visualMetadataDoesNotInventValuesOrCrossKinds(){
        val enriched=metadataCardText(movie,record)
        assertEquals("Amelie",enriched.title)
        assertTrue(enriched.detail.contains("2001"))
        assertFalse(enriched.detail.contains("/10"))
        assertFalse(enriched.detail.contains(compactVotes(100)))
        assertTrue(enriched.accessibleDetail.contains("/10"))
        assertTrue(metadataCardText(movie,record,full=true).detail.contains("100 stemmen"))
        val fallback=metadataCardText(movie,null)
        assertEquals("Amélie",fallback.title)
        assertFalse(fallback.detail.contains("/10"))
        assertEquals(fallback,metadataCardText(movie,record.copy(kind="SERIES")))
        assertFalse(metadataCardText(movie,record.copy(votes=0)).detail.contains("/10"))
        assertFalse(record.copy(posterBase64="x".repeat(MetadataProtocol.MAX_POSTER_BASE64+1)).valid())
    }
    @Test fun localVersionRequiresApprovedOpaqueIdentity(){
        assertTrue(sameApprovedIdentity(record,record.copy(title="Translated")))
        assertFalse(sameApprovedIdentity(record,record.copy(provider="Another")))
        assertFalse(sameApprovedIdentity(record,record.copy(externalId="different")))
        assertFalse(sameApprovedIdentity(record,record.copy(year=2002)))
        assertFalse(sameApprovedIdentity(record,record.copy(kind="SERIES")))
    }
    @Test fun detailsValidateUnknownAndWrongKind(){
        assertTrue(MetadataDetails().valid("MOVIE"))
        assertTrue(MetadataDetails(runtime=90,originalLanguage="en",certification="12",certificationRegion="NL").valid("MOVIE"))
        assertFalse(MetadataDetails(runtime=0).valid("MOVIE"))
        assertFalse(MetadataDetails(certificationRegion="NL").valid("MOVIE"))
        val episode=MetadataEpisode(1,1,"Pilot")
        assertFalse(MetadataDetails(episodes=listOf(episode)).valid("MOVIE"))
        assertFalse(MetadataDetails(episodes=listOf(episode,episode)).valid("SERIES"))
        assertTrue(MetadataDetails(seasons=1,episodes=listOf(episode)).valid("SERIES"))
    }
    @Test fun extendedDataHasBoundedListsAndOpaqueIdentifiers(){
        val data=MetadataExtended(cast=listOf(MetadataCredit("Actor","Role")),
            related=listOf(MetadataRelated("Related","SERIES",2000)),
            identifiers=listOf(MetadataOpaqueId("example","abc")))
        assertTrue(record.copy(extended=data).valid())
        assertFalse(data.copy(cast=List(31){MetadataCredit("Actor","Role")}).valid())
        assertFalse(data.copy(related=listOf(MetadataRelated("Related","TV"))).valid())
        assertFalse(data.copy(trailers=listOf(MetadataTrailer("X","invalid"))).valid())
        assertFalse(data.copy(identifiers=listOf(MetadataOpaqueId("x","1"),MetadataOpaqueId("x","2"))).valid())
        assertFalse(data.copy(companies=listOf("x".repeat(121))).valid())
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
