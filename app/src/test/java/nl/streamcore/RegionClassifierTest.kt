package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class RegionClassifierTest {
    @Test fun providerLabelsNormalizeWithoutChangingMeaning() {
        val examples=mapOf(
            "NL │ ACTIE" to "NL", "NL｜SPORT" to "NL", "BE┃STREAMZ" to "BE",
            "DE\u00A0| NEWS" to "DE", "IE: TV" to "IE", "UK - NEWS" to "GB",
            "[FR] JEUNESSE" to "FR", "(BE) Films" to "BE", "NL-SPORT" to "NL",
            "\u200FNL\u202F│ Film" to "NL", "Belgium | Cinema" to "BE",
            "EN | ACTION" to "EN", "MULTI | PRIME" to "MULTI", "FOR ADULTS" to "ADULT",
            "XXX | 18+" to "ADULT", "WORLD | NEWS" to "INT", "AR | Cinema" to "AR_LABEL",
            "Unclassified" to "UNKNOWN", "NEWS FROM NL" to "UNKNOWN", "Films" to "UNKNOWN",
            "" to "UNKNOWN"
        )
        examples.forEach{(label,expected)->assertEquals(label,expected,RegionClassifier.classify(label))}
    }
}
