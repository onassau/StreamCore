package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class MediaIdentityTest {
    /** No translated title: the original one can be in a script that says nothing to somebody who chose a Latin language. */
    @Test fun aTitleInAnotherScriptGivesWayToTheOneOfTheSource(){
        val m=Media("a","one","NL | Harbor Lights 2 (2024)",MediaKind.MOVIE)
        fun shown(title:String,media:Media=m)=metadataCardText(media,MetadataRecord("Example","42",title,"MOVIE",2024,"",5.8,12)).title
        assertEquals("Harbor Lights 2",shown("\ud56d\uad6c 2"))
        assertEquals("Les Lumières du port 2",shown("Les Lumières du port 2"))
        assertEquals("Half of it can be read","Harbor \ud56d\uad6c",shown("Harbor \ud56d\uad6c"))
        assertEquals("1917",shown("1917"))
        assertEquals("The source has nothing better","\ud56d\uad6c 2",shown("\ud56d\uad6c 2",m.copy(title="\ud56d\uad6c \ub458")))
    }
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
    @Test fun allMediaKindsUseOneConservativeTitleTagParser(){
        val examples=mapOf(
            "EN | Mayday" to "Mayday", "MULTI │ Triumph of the Heart - 2025" to "Triumph of the Heart",
            "NL | Little Children - 2006" to "Little Children", "NL | Assepoester" to "Assepoester",
            "EN | Safe House (2025)" to "Safe House", "NL | L'infermiera di notte" to "L'infermiera di notte",
            "DE ｜ NL | Frank en Frey" to "Frank en Frey", "PT-BR | Filme" to "Filme"
        )
        for((raw,expected) in examples){
            for(kind in listOf(MediaKind.MOVIE,MediaKind.SERIES)){
                val m=Media("id","source",raw,kind,group="NL | Films")
                assertEquals(raw,expected,m.displayTitle())
                assertEquals(expected,metadataQuery(m).title)
                assertEquals(SearchNormalizer.normalize(expected),m.identity().key)
                assertEquals(raw,m.title)
                assertEquals("NL",RegionClassifier.classify(m.group))
            }
        }
        val channel=Media("channel","source","NL │ RTL 7 HD",MediaKind.TV,group="NL | TV")
        assertEquals("RTL 7 HD",channel.displayTitle())
        assertEquals("RTL 7 HD",metadataCardText(channel,null).title)
        assertEquals(channel.title,channel.identity().title)
        val episode=Media("ep","source","MULTI | Lost S02E03",MediaKind.EPISODE)
        assertEquals("Lost S02E03",episode.displayTitle())
        assertEquals(EpisodeNumber(2,3),episodeNumber(episode))
        assertEquals(episode.title,episode.identity().title)
    }
    @Test fun ordinaryNamesAndUnknownTagsAreNotDestroyed(){
        val titles=listOf("It","Us","NL","ABC | Film","EN |","EN |   ","National Geographic","BBC One HD","FRANCE 24","Blade Runner 2049","2001: A Space Odyssey","Law & Order: UK")
        for(raw in titles)assertEquals(raw,stripMediaTitleTags(raw))
        assertEquals("RTL 7 HD",stripMediaTitleTags("NL | RTL 7 HD"))
        assertEquals("  ＢＢＣ One ",stripMediaTitleTags("  ＢＢＣ One "))
        assertEquals("2026",stripMediaTitleTags("EN | 2026"))
        assertEquals("EN | 2026",mediaIdentity("TV","EN | 2026",null).title)
    }
    @Test fun multipleYearEvidenceIsNotSilentlyGuessed(){
        assertNull(mediaIdentity("MOVIE","Film (2025)",null,2026).year)
        assertTrue(mediaIdentity("MOVIE","Film (2025)",null,2026).conflict)
        assertEquals(2026,mediaIdentity("SERIES","DE | Show [2026]",null).year)
        assertEquals(2025,mediaIdentity("MOVIE","UK | Safe House - 2025",null).year)
    }
}
