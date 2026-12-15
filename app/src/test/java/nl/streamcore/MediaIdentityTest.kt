package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class MediaIdentityTest {
    @Test fun normalizesRecognizedPrefixAndSuffixWithoutMutatingSource(){
        val raw="\u200eEN\u00a0│ NL ｜ Safe House (2025) 4K"
        val m=Media("id","source",raw,MediaKind.MOVIE)
        assertEquals("Safe House",m.identity().title)
        assertEquals(2025,m.identity().year)
        assertEquals("safehouse",m.identity().key)
        assertEquals(raw,m.title)
        assertEquals("Safe House",metadataQuery(m).title)
        assertEquals("Safe House",metadataCardText(m,null).title)
        assertEquals("2025",metadataCardText(m,null).detail)
    }
    @Test fun preservesRealNumericTitlesAndUnknownYears(){
        assertEquals("1917",mediaIdentity("MOVIE","EN | 1917",null).title)
        assertNull(mediaIdentity("MOVIE","EN | 1917",null).year)
        assertEquals("2012",mediaIdentity("MOVIE","2012 (2009)",null).title)
        assertEquals(2009,mediaIdentity("MOVIE","2012 (2009)",null).year)
        assertEquals("Blade Runner 2049",mediaIdentity("MOVIE","Blade Runner 2049",null).title)
        assertEquals("2001: A Space Odyssey",mediaIdentity("MOVIE","2001: A Space Odyssey",null).title)
        assertEquals("Film",mediaIdentity("MOVIE","Film 2026",null,2026).title)
        assertEquals("EN | RTL 7",mediaIdentity("TV","EN | RTL 7",null).title)
        assertEquals("ABC | Film",mediaIdentity("MOVIE","ABC | Film",null).title)
    }
    @Test fun multipleYearEvidenceIsNotSilentlyGuessed(){
        assertNull(mediaIdentity("MOVIE","Film (2025)",null,2026).year)
        assertTrue(mediaIdentity("MOVIE","Film (2025)",null,2026).conflict)
        assertEquals(2026,mediaIdentity("SERIES","DE | Show [2026]",null).year)
        assertEquals(2025,mediaIdentity("MOVIE","UK | Safe House - 2025",null).year)
    }
}
