package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class SearchAndSeasonTest {
    @Test fun normalizedSearchMatchesCommonVariations(){
        assertEquals(SearchNormalizer.normalize("Mr. Bean"),SearchNormalizer.normalize("mr bean"))
        assertEquals(SearchNormalizer.normalize("Spider-Man"),SearchNormalizer.normalize("spiderman"))
        assertEquals(SearchNormalizer.normalize("Fast & Furious"),SearchNormalizer.normalize("Fast and Furious"))
        assertEquals("amelie",SearchNormalizer.normalize("Amélie"))
    }
    @Test fun tokenSearchPreservesCompactIdentityAndRequiresEveryTerm(){
        assertEquals("spiderman",SearchNormalizer.normalize("Spider-Man"))
        assertTrue(SearchNormalizer.matches("potter harry", "Harry Potter en de Vuurbeker"))
        assertTrue(SearchNormalizer.matches("GOBLET potter vuurbeker", "Harry Potter en de Vuurbeker", "Harry Potter and the Goblet of Fire"))
        assertTrue(SearchNormalizer.matches("cafe amelie","Amélie au café"))
        assertTrue(SearchNormalizer.matches("Spider Man","Spiderman"))
        assertFalse(SearchNormalizer.matches("potter vuurbeker","Harry Potter en de Steen der Wijzen"))
        assertFalse(SearchNormalizer.matches("potter goblet","Harry Potter and the Chamber of Secrets"))
        assertEquals("potter,harry,",SearchNormalizer.encodedTerms("Potter, Harry Potter"))
        assertFalse(SearchNormalizer.matches("a".repeat(257),"a".repeat(300)))
        assertTrue(SearchNormalizer.matches("","anything"))
    }
    @Test fun aliasSearchFailsClosedOnConflictingEvidence(){
        val row=SearchAliasRow(MetadataFilterIdentity("s","1","Harry Potter and the Goblet of Fire","MOVIE",null),2005)
        fun evidence(title:String,external:String="work-1",year:Int=2005,fingerprint:String="fingerprint",of:SearchAliasRow=row)=
            SearchAliasEvidence(of,"component",fingerprint,"generic",external,year,listOf(of.identity.title,title))
        val base=evidence("Harry Potter and the Goblet of Fire");val dutch="Harry Potter en de Vuurbeker"
        val documents=searchAliasDocuments(listOf(base,evidence(dutch)))
        assertEquals(KeyList.of(row.token()),searchAliasKeys("goblet vuurbeker",documents))
        assertEquals(KeyList.NONE,searchAliasKeys("goblet phoenix",documents))
        assertTrue(searchAliasDocuments(listOf(base,evidence(dutch,external="work-2"))).isEmpty())
        assertTrue(searchAliasDocuments(listOf(base,evidence(dutch,year=2002))).isEmpty())
        assertTrue(searchAliasDocuments(listOf(base,evidence(dutch,fingerprint="different"))).isEmpty())
        // Without another title there is nothing to add to a search in the catalog itself.
        assertTrue(searchAliasDocuments(listOf(base)).isEmpty())
    }
    @Test fun seasonMetadataAndCommonTitlePatterns(){
        fun episode(title:String,season:Int=0,number:Int=0)=Media(title,"source",title,MediaKind.EPISODE,seriesId="s",season=season,episode=number)
        val one=episode("Lost S01E02")
        val two=episode("Lost 2x03")
        val three=episode("Season 3 Episode 4")
        assertEquals(EpisodeNumber(1,2),episodeNumber(one))
        assertEquals(EpisodeNumber(2,3),episodeNumber(two))
        assertEquals(EpisodeNumber(3,4),episodeNumber(three))
        assertEquals(EpisodeNumber(4,5),episodeNumber(episode("Seizoen 4 Aflevering 5")))
        assertEquals(EpisodeNumber(9,8),episodeNumber(episode("Lost S01E02",9,8)))
        assertEquals(EpisodeNumber(0,1),episodeNumber(episode("Lost S00E01")))
        assertEquals(EpisodeNumber(null,null),episodeNumber(episode("Lost (2004)")))
        assertEquals(listOf(1,2,3,null),seasonSections(listOf(three,episode("Unknown"),one,two)).map{it.number})
        assertEquals(two,followingEpisode(one,listOf(three,two,one)))
    }
    @Test fun multilingualSeasonAndEpisodeLabels(){
        val examples=listOf(
            "Season 2 Episode 7","Seizoen 2 Aflevering 7","Staffel 2 Folge 7",
            "Saison 2 Épisode 7","Temporada 2 Episodio 7","Temporada 2 Episódio 7",
            "Stagione 2 Puntata 7","Sezon 2 Odcinek 7","Sezon 2 Bölüm 7",
            "Säsong 2 Avsnitt 7","Sesong 2 Episode 7","Sæson 2 Afsnit 7","Kausi 2 Jakso 7",
            "Sezóna 2 Epizoda 7","Sezonă 2 Episod 7","Сезон 2 Серия 7",
            "Σεζόν 2 Επεισόδιο 7","الموسم 2 الحلقة 7","فصل 2 قسمت 7",
            "第2季 第7集","第2期 第7話","시즌 2 7화","シーズン2 第7話",
            "2. Staffel Folge 7","2. Sezon 7. Bölüm","T02E07","T02C07"
        )
        for(title in examples){
            val media=Media(title,"source",title,MediaKind.EPISODE)
            assertEquals(title,EpisodeNumber(2,7),episodeNumber(media))
        }
        val lone=Media("a","source","Saison 2",MediaKind.EPISODE)
        assertEquals(EpisodeNumber(2,null),episodeNumber(lone))
        assertEquals(EpisodeNumber(4,9),episodeNumber(lone.copy(season=4,episode=9)))
        assertEquals(EpisodeNumber(null,null),episodeNumber(lone.copy(title="Lost (2004)")))
        assertEquals(EpisodeNumber(null,null),episodeNumber(lone.copy(title="T2 Trainspotting")))
    }
}
