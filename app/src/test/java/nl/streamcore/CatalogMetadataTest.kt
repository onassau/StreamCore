package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class CatalogMetadataTest {
    @Test fun onlyExplicitValidMetadataIsParsed() {
        assertEquals(1700000000000L,providerAddedMillis("1700000000"))
        assertNull(providerAddedMillis("0"))
        assertNull(providerAddedMillis("999999999999999999"))
        assertNull(providerAddedMillis("unknown"))
        assertEquals(1704067200000L,providerReleaseMillis("2024-01-01"))
        assertNull(providerReleaseMillis("2024"))
        assertNull(providerReleaseMillis("2024-02-30"))
        assertNull(providerReleaseMillis("Movie 2024"))
    }
}
