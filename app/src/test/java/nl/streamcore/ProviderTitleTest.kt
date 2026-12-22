package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class ProviderTitleTest{
    @Test fun explicitClaimsAndTechnicalTokensDoNotRewritePhysicalIdentity(){
        val m=Media("id","source","NL SUBS | Example (2005) HEVC 4K HDR",MediaKind.MOVIE)
        val before=m.identity()
        val key=metadataCacheKey(m,"nl-NL")
        val locator=watchLocator(m)
        val parsed=providerTitle(m.title,m.group)
        assertEquals("Example (2005)",parsed.cleaned)
        assertEquals(setOf("HEVC","4K","HDR"),parsed.technical.toSet())
        assertEquals(listOf(ProviderLanguageClaim("NL",ProviderLanguageKind.SUBTITLE)),parsed.claims)
        assertEquals("Example",presentationMetadataQuery(m).title)
        assertEquals(2005,presentationMetadataQuery(m).year)
        assertEquals("Example",metadataCardText(m,null).title)
        assertTrue(requiresTitleReview(m))
        assertEquals(before,m.identity())
        assertEquals(key,metadataCacheKey(m,"nl-NL"))
        assertEquals(locator,watchLocator(m))
        assertEquals("NL SUBS | Example (2005) HEVC 4K HDR",m.title)
    }
    @Test fun separatesAudioSubtitlesBurnedInAndUnverifiedLabels(){
        for(tag in listOf("NL GESPROKEN","NL AUDIO","NL-AUDIO")){
            assertEquals(ProviderLanguageKind.AUDIO,providerTitle(tag+" | Example").claims.single().kind)
        }
        for(tag in listOf("NL SUB","NL SUBS","NL-SUB","NL ONDERTITELS")){
            assertEquals(ProviderLanguageKind.SUBTITLE,providerTitle(tag+" | Example").claims.single().kind)
        }
        assertEquals(ProviderLanguageKind.BURNED_IN,providerTitle("NL INGEBRAND | Example").claims.single().kind)
        assertEquals(ProviderLanguageKind.LABEL,providerTitle("NL | Example").claims.single().kind)
        assertEquals(listOf("NL sub"),providerVariantLabels("NL SUBS | Example",""))
        assertEquals(listOf("NL"),providerVariantLabels("Example","NL | Films"))
        assertEquals(listOf("Onbekend"),providerVariantLabels("Example","Films"))
    }
    @Test fun explicitLanguagePrefixDoesNotRequireManualMetadataReview(){
        for(tag in listOf("NL-AUDIO","NL SUBS","NL GESPROKEN")){
            val m=Media("id","source",tag+" | Example (2005)",MediaKind.MOVIE)
            assertFalse(requiresTitleReview(m))
            assertEquals("Example",presentationMetadataQuery(m).title)
            assertEquals(tag+" | Example (2005)",m.title)
        }
    }
    @Test fun retainsRealNamesAndRecognizesTechnicalVariants(){
        assertEquals("Blade Runner 2049",providerTitle("Blade Runner 2049").cleaned)
        assertEquals("Law & Order: UK",providerTitle("Law & Order: UK").cleaned)
        assertEquals("ABC | Film",providerTitle("ABC | Film").cleaned)
        assertEquals("Example",providerTitle("Example HVEC x265 HDR10+").cleaned)
        assertEquals("Sample",providerTitle("Sample [WEB-DL]").cleaned)
        assertEquals("NL",providerTitle("NL").cleaned)
    }
    @Test fun learningRequiresDistinctTitlesAndExplicitLiteralApproval(){
        val samples=listOf("[XYZ] One","[XYZ] Two","Three [XYZ]","[XYZ] One","[OTHER] One")
        assertEquals(listOf(TitleRuleSuggestion("XYZ",3)),suggestTitleRules(samples,emptySet()))
        assertTrue(suggestTitleRules(samples,setOf("XYZ")).isEmpty())
        val m=Media("id","source","[XYZ] Film",MediaKind.MOVIE)
        assertEquals("[XYZ] Film",presentationMetadataQuery(m).title)
        assertEquals("Film",presentationMetadataQuery(m,learned=setOf("XYZ")).title)
        assertTrue(requiresTitleReview(m,setOf("XYZ")))
        assertEquals("[XYZ] Film",presentationMetadataQuery(m).title)
        assertEquals("Film XYZ",providerTitle("Film XYZ",learned=setOf("XYZ")).cleaned)
        assertFalse(validTitleRule(".*"))
        assertFalse(validTitleRule("HEVC"))
        assertFalse(validTitleRule("2025"))
    }
    @Test fun summariesOnlyUseCompleteEligibleGroup(){
        val rows=listOf("MULTI | Film","EN | Film","NL | Film").map{SeamlessLanguageRow("g:film",3,it,"")}
        val summary=variantLanguageSummaries(rows).getValue("g:film")
        assertEquals(3,summary.first)
        assertEquals(listOf("Multi","EN","NL"),summary.second)
        val m=Media("id","source","Film",MediaKind.MOVIE,variantCount=3,variantLanguages=summary.second)
        assertEquals("3 versies: Multi, EN, NL",variantSummary(m,true))
        assertEquals("3 versies",variantSummary(m,false))
        assertTrue(variantLanguageSummaries(rows.take(2)).isEmpty())
    }
}
