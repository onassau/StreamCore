package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class TitlePatternRulesTest {
    private fun rule(pattern:String,action:TitleRuleAction,lang:String="",strip:Boolean=true)=TitlePatternRule(pattern,action,lang,strip).encode()
    @Test fun literalBeforeWildcardAndPreserveRaw(){
        val raw="Robin Robin [NL GESPROKEN]"
        val rules=setOf(rule("[NL GESPROKEN]",TitleRuleAction.AUDIO,"NL"),rule("*[*]*",TitleRuleAction.ALTERNATIVE))
        val result=applyTitlePatterns(raw,rules)
        assertEquals("Robin Robin",result.cleaned)
        assertEquals(listOf(ProviderLanguageClaim("NL",ProviderLanguageKind.AUDIO)),result.claims)
        assertTrue(result.alternatives.isEmpty())
        assertEquals("[NL GESPROKEN]",raw.substring(result.removed.single()))
        assertEquals(raw,providerTitle(raw,learned=rules).raw)
    }
    @Test fun alternateAndYearCapture(){
        val rules=setOf(rule("*[*]*",TitleRuleAction.ALTERNATIVE),rule("* 20##*",TitleRuleAction.YEAR))
        val raw="Felicidades [Crappy Birthday To You] - 2026"
        val parsed=providerTitle(raw,learned=rules)
        assertEquals("Felicidades",parsed.cleaned)
        assertEquals(listOf("Crappy Birthday To You"),parsed.alternatives)
        assertEquals(setOf(2026),parsed.years)
        val media=Media("id","source",raw,MediaKind.MOVIE)
        assertEquals(2026,presentationMetadataQuery(media,learned=rules).year)
        assertEquals("Felicidades",presentationMetadataQuery(media,learned=rules).title)
        assertTrue(requiresTitleReview(media,rules))
    }
    @Test fun conflictingYearsAndNoDestructiveEntireTitle(){
        val rules=setOf(rule("* 20##*",TitleRuleAction.YEAR))
        val media=Media("id","source","Example 2026",MediaKind.MOVIE,providerYear=2025)
        assertTrue(media.presentationIdentity(rules).conflict)
        assertEquals("Example",applyTitlePatterns("Example",rules).cleaned)
        assertNull(TitlePatternRule.decode(rule(".*",TitleRuleAction.NONE)))
        assertEquals("Blade Runner 2049",providerTitle("Blade Runner 2049").cleaned)
        assertEquals("AB",applyTitlePatterns("AB",setOf(rule("AB",TitleRuleAction.NONE))).cleaned)
    }
}
