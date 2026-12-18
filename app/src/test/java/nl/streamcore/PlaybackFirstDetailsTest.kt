package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class PlaybackFirstDetailsTest{
    private val a=Media("a","source-a","EN | Safe House (2025)",MediaKind.MOVIE,"https://example.test/a")
    private val b=a.copy(id="b",source="source-b",title="NL | Safe House [2025]",url="https://example.test/b")
    private fun record(id:String,year:Int=2025)=MetadataRecord("Example",id,"Safe House","MOVIE",year,"",8.0,100)
    @Test fun localCandidatesDoNotRequireExternalMetadata(){
        assertEquals(LocalVersionConfidence.POSSIBLE,localVersionConfidence(a,b,null,null))
        assertEquals(LocalVersionConfidence.POSSIBLE,localVersionConfidence(a,b,record("1"),null))
        assertEquals(LocalVersionConfidence.CONFIRMED,localVersionConfidence(a,b,record("1"),record("1")))
        assertNull(localVersionConfidence(a,b,record("1"),record("2")))
        assertNull(localVersionConfidence(a,b.copy(title="Safe House (2012)"),null,null))
        assertNull(localVersionConfidence(a,b.copy(kind=MediaKind.SERIES),null,null))
        assertNull(localVersionConfidence(a,b.copy(title="Other"),null,null))
        assertNotEquals(detailVersionKey(a),detailVersionKey(b))
    }
    @Test fun unknownYearIsPossibleAndConflictingEvidenceIsNot(){
        assertEquals(LocalVersionConfidence.POSSIBLE,localVersionConfidence(a,b.copy(title="Safe House"),null,null))
        assertNull(localVersionConfidence(a,b.copy(providerYear=2012),null,null))
        assertNull(localVersionConfidence(a,b,null,record("old",2012)))
    }
    @Test fun playbackSourceMustBeEnabledAndUseAllowedUrl(){
        val s=Source(id=a.source,name="Example",url="https://example.test")
        assertTrue(playableDetailSource(a,s))
        assertFalse(playableDetailSource(a,s.copy(enabled=false)))
        assertFalse(playableDetailSource(a.copy(url=""),s))
        assertFalse(playableDetailSource(a.copy(url="http://example.test/a"),s))
        assertTrue(playableDetailSource(a.copy(url="http://example.test/a"),s.copy(allowHttp=true)))
        assertTrue(playableDetailSource(a.copy(kind=MediaKind.SERIES,url=""),s))
    }
    @Test fun observedTracksAreScopedAndExpire(){
        assertNotEquals(streamTrackKey(a),streamTrackKey(a.copy(url="https://example.test/new")))
        assertNotEquals(streamTrackKey(a),streamTrackKey(a.copy(source="other")))
        assertNotEquals(streamTrackKey(a),streamTrackKey(b))
        assertEquals("en-us",normalizeTrackLanguageTag("EN-US"))
        assertEquals("und",normalizeTrackLanguageTag(null))
        assertEquals("und",normalizeTrackLanguageTag("not a language"))
        assertEquals("Onbekend",trackSummary(null))
        assertEquals("Geen waargenomen",trackSummary(emptyList()))
        assertEquals("EN · Taal onbekend",trackSummary(listOf("en","und")))
        val s=StreamTrackSnapshot(1000L,listOf("en"),emptyList())
        assertTrue(s.fresh(2000L))
        assertFalse(s.fresh(1000L+7*24*60*60*1000L))
        assertFalse(s.fresh(999L))
    }
}
