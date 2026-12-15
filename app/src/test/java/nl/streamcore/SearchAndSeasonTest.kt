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
}
