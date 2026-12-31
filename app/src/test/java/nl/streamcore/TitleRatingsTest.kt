package nl.streamcore

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.delay
import nl.streamcore.ipc.*
import nl.streamcore.ipc.MetadataWire as W
import org.junit.Assert.*
import org.junit.Test

class TitleRatingsTest{
    private val own=RatingSourceInfo("own","First","");private val other=RatingSourceInfo("other","Second","Notice","other_id","1")
    private val record=MetadataRecord("P","1","Title","MOVIE",2020,"",6.5,40)
    private fun state(vararg sources:RatingSourceInfo,rating:Double=8.1)=RatingState(sources.toList(),mapOf("k" to mapOf("other" to RatingView("k","other",rating,9000,1))))

    @Test fun theFirstSourceWithAScoreGivesRatingAndVotes(){
        assertEquals(listOf<Any?>(8.1,9000,"Second"),state(other,own).apply("k",record).let{listOf(it.rating,it.votes,it.scoreSource)})
        assertEquals(listOf<Any?>(6.5,40,"First"),state(own,other).apply("k",record).let{listOf(it.rating,it.votes,it.scoreSource)})
        // Nothing known, or no votes, falls through to the next one.
        assertEquals("First",state(other,own).apply("unknown",record).scoreSource)
        assertEquals(8.1,state(own,other).apply("k",record.copy(votes=0)).rating!!,0.0)
        assertEquals(8.1,state(own,other).apply("k",record.copy(rating=null,votes=null)).rating!!,0.0)
    }
    @Test fun aScoreThatIsStillExpectedLeavesItsPlaceOpen(){
        val linked=record.copy(extended=MetadataExtended(identifiers=listOf(MetadataOpaqueId("other_id","x1"))))
        val open=state(other,own).copy(scores=emptyMap());val media=Media("1","s","Title (2020)",MediaKind.MOVIE,"https://example.invalid/1","")
        open.apply("k",linked,wait=true).let{
            assertTrue(it.scorePending);assertNull(it.rating);assertNull(it.votes)
            assertEquals("2020 · ★ …",metadataCardText(media,it).detail);assertFalse("★" in metadataCardText(media,it).accessibleDetail)
        }
        // The answer, also when it is that there is no score, ends it.
        assertEquals(8.1,state(other,own).apply("k",linked,wait=true).rating!!,0.0)
        assertEquals(6.5,open.copy(without=mapOf("k" to setOf("other"))).apply("k",linked,wait=true).rating!!,0.0)
        // Filters never wait, and nobody waits for an add-on that is away, a source without scores, a title it cannot know or a source further down.
        for(known in listOf(open.apply("k",linked),open.copy(waits=false).apply("k",linked,wait=true),open.apply("k",record,wait=true),
            state(other.copy(revision=""),own).copy(scores=emptyMap()).apply("k",linked,wait=true),state(own,other).copy(scores=emptyMap()).apply("k",linked,wait=true)))
            assertEquals(6.5,known.rating!!,0.0)
    }
    @Test fun withoutASecondSourceNothingChanges(){
        assertSame(record,state(own).apply("k",record));assertSame(record,RatingState().apply("k",record))
    }
    @Test fun aFilterUsesTheScoreThatIsShown(){
        val filter=MetadataFilterChoice(minRating=8.0,minVotes=1000)
        assertFalse(filter.matches(record));assertTrue(filter.matches(state(other,own).apply("k",record)));assertFalse(filter.matches(state(own,other).apply("k",record)))
    }
    @Test fun theSourceIsNamedOnlyInTheExpandedText(){
        val media=Media("1","s","Title (2020)",MediaKind.MOVIE,"https://example.invalid/1","")
        val scored=state(other,own).apply("k",record)
        assertTrue(metadataCardText(media,scored,full=true).detail.endsWith("Second"));assertFalse("Second" in metadataCardText(media,scored).detail)
        assertFalse("First" in metadataCardText(media,record,full=true).detail)
    }
    @Test fun anUnknownSourceInTheOrderIsSkippedAndANewOneIsAddedAtTheEnd(){
        assertEquals(listOf("own","other"),orderedRatingSources(listOf("gone","own"),listOf(other,own)).map{it.id})
        assertEquals(listOf("other","own"),orderedRatingSources(emptyList(),listOf(other,own)).map{it.id})
    }
    @Test fun whatIsStoredAndSharedNeverHoldsTheChosenScore(){
        val scored=state(other,own).apply("k",record)
        assertFalse("Second" in MetadataCache.encodeJson(scored).toString())
        val content=KnowledgeContent("nl-NL",record,123L,PeerScores(listOf(other,own),listOf(RatingView("","other",8.1,9000,77))))
        val back=KnowledgeContent.decode(content.encode()!!)!!
        assertEquals(record,back.record);assertEquals(123L,back.fetchedAt);assertEquals(content.scores,back.scores)
    }
    @Test fun aDescriptionSurvivesScoresThatCannotBeRead(){
        val text=String(KnowledgeContent("nl-NL",record,123L,PeerScores(listOf(other),listOf(RatingView("","other",8.1,9000,77)))).encode()!!)
        assertNull(KnowledgeContent.decode(text.replace("8.1","81").toByteArray())!!.scores)
        // An older device sends neither.
        KnowledgeContent.decode(KnowledgeContent("nl-NL",record).encode()!!)!!.let{assertNull(it.fetchedAt);assertNull(it.scores)}
    }
    @Test fun oneRuleDecidesWhatAFailureMeans(){
        assertTrue(lookupPause(MetadataServiceError(W.EXPIRED)).again)
        assertEquals(LookupPause(all=1500),lookupPause(MetadataServiceError(W.BUSY)))
        assertEquals(LookupPause(all=20_000,title=LOOKUP_PAUSE,limited=true),lookupPause(MetadataServiceError(W.RATE_LIMIT,20)))
        assertEquals(LookupPause(all=20_000,title=20_000,limited=true),lookupPause(MetadataServiceError(W.RATE_LIMIT,20),detail=true))
        assertEquals(LookupPause(all=3_600_000,title=3_600_000,limited=true),lookupPause(MetadataServiceError(W.RATE_LIMIT,99_999)))
        assertEquals(LookupPause(title=LOOKUP_PAUSE),lookupPause(MetadataServiceError(W.EXPIRED),detail=true))
        assertEquals(LookupPause(all=30_000,title=LOOKUP_PAUSE),lookupPause(IllegalStateException()))
        val late=runBlocking{runCatching{withTimeout(1){delay(1000)}}.exceptionOrNull() as Exception}
        assertEquals(LookupPause(title=LOOKUP_PAUSE),lookupPause(late))
    }
    @Test fun aRefreshKeepsPicturesOnlyOfTheSameTitle(){
        val match=RememberedMetadataMatch("c","f","P","1","Title","MOVIE",2020,2020)
        val known=record.copy(posterBase64="old",details=MetadataDetails(backdropBase64="wide"))
        keepArtwork(record,known,match).let{assertEquals("old",it.posterBase64);assertEquals("wide",it.details?.backdropBase64)}
        assertEquals("new",keepArtwork(record.copy(posterBase64="new"),known,match).posterBase64)
        assertNull(keepArtwork(record,known.copy(externalId="2"),match).posterBase64)
    }
}
