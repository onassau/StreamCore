package nl.streamcore

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class AdvancedFilterTest {
    @Test fun yearUsesProviderDateOrExplicitUnambiguousTitle(){
        assertEquals(2020,catalogReleaseYear("MOVIE","Film (1999)",Instant.parse("2020-01-01T00:00:00Z").toEpochMilli()))
        assertEquals(2001,catalogReleaseYear("MOVIE","Amélie (2001)",null))
        assertEquals(1993,catalogReleaseYear("MOVIE","Jurassic Park - 1993",null))
        assertNull(catalogReleaseYear("MOVIE","2001 A Space Odyssey",null))
        assertNull(catalogReleaseYear("MOVIE","Film (1990) (2020)",null))
        assertNull(catalogReleaseYear("TV","News (2020)",null))
    }
    @Test fun periodsAndResetKeepLayout(){
        assertNull(AddedPeriod.ALL.cutoff(123L))
        assertEquals(1000L,AddedPeriod.WEEK.cutoff(7*86_400_000L+1000L))
        val choice=BrowseChoice(layout=CatalogLayout.GRID,density=CardDensity.COMPACT,yearFrom=2000,yearTo=2026,addedPeriod=AddedPeriod.WEEK,favorites=true)
        assertEquals(BrowseChoice(layout=CatalogLayout.GRID,density=CardDensity.COMPACT),choice.resetFilters())
    }
}
