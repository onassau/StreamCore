package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class MetadataFilterTest {
    private val record=MetadataRecord("Example","42","Test","MOVIE",2001,"",8.0,100,
        details=MetadataDetails(listOf("Drama"),90,"en","12","NL"))
    @Test fun allPredicatesAreCombinedAndUnknownIsNotInvented(){
        val choice=MetadataFilterChoice("drama",8.0,100,80,100,"en","12","NL")
        assertTrue(choice.valid())
        assertTrue(choice.matches(record))
        assertFalse(choice.matches(record.copy(votes=99)))
        assertFalse(choice.matches(record.copy(details=null)))
        assertFalse(MetadataFilterChoice(minRating=0.0).matches(record.copy(rating=null)))
        assertFalse(MetadataFilterChoice(minRating=0.0).matches(record.copy(votes=0)))
        assertFalse(choice.matches(record.copy(details=record.details!!.copy(certificationRegion="US"))))
        assertFalse(MetadataFilterChoice(minRuntime=100,maxRuntime=90).valid())
        assertFalse(MetadataFilterChoice(certification="12").valid())
        assertFalse(MetadataFilterChoice(minRating=Double.NaN).valid())
    }
    @Test fun locatorMatchesExistingKeyAndSeparatesSourcesAndRevisions(){
        val m=Media("id","source","Title, é",MediaKind.MOVIE)
        val identity=MetadataFilterIdentity.from(m)
        assertEquals(metadataCacheKey(m,"nl-NL"),identity.key("nl-NL"))
        assertNotEquals(identity.key("nl-NL"),identity.key("en-US"))
        assertNotEquals(identity.token(),identity.copy(source="other").token())
        assertNotEquals(identity.token(),identity.copy(title="New").token())
        // Whatever a provider puts in a title, it stays one name in a list.
        assertEquals(1,KeyList.of(identity.token()).size)
        assertEquals(KeyList.of(listOf("a","é,'\u001F")),KeyList.of("a","é,'\u001F"))
        assertNotEquals(KeyList.of("ab","c"),KeyList.of("a","bc"))
        assertEquals(KeyList.NONE,KeyList.of(emptyList()))
    }
}
