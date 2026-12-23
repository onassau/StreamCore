package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class KnowledgeWireTest {
    @Test fun syntheticRecordsRejectMalformedAndDuplicates() {
        val valid = "a".repeat(64) + ":nl:fixture-001"
        assertEquals(listOf(valid), KnowledgeWire.syntheticRecords(listOf(valid)))
        assertTrue(runCatching { KnowledgeWire.syntheticRecords(listOf(valid, valid)) }.isFailure)
        assertTrue(runCatching { KnowledgeWire.syntheticRecords(listOf(valid.replace("fixture-001", "other"))) }.isFailure)
        assertTrue(runCatching { KnowledgeWire.syntheticRecords(List(17) { valid }) }.isFailure)
        assertTrue(runCatching { KnowledgeWire.syntheticRecords(listOf("bad")) }.isFailure)
    }
}
