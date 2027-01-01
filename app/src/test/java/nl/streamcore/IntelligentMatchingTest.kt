package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class IntelligentMatchingTest{
    private val q=MetadataQuery("Safe House","MOVIE",null,"nl-NL")
    private fun c(id:String,title:String="Safe House",year:Int?=2025,kind:String="MOVIE",alias:String?=null)=
        HeadlessCandidate(id,title,kind,year,alias,"",7.0,100)
    @Test fun exactSeriesWithKnownYearNeedsNoPoster(){
        for((title,year) in listOf("112 Hulp is onderweg" to 2024,"Animal Babies: First Year On Earth" to 2019)){
            val media=Media("a","demo","BE | $title ($year)",MediaKind.SERIES,providerYear=year)
            val query=presentationMetadataQuery(media)
            val correct=c("correct",title,year,"SERIES")
            assertEquals(correct,automaticTextMetadataMatch(media,emptySet(),query,rankMetadataMatches(query,listOf(correct))))
            assertNull(automaticTextMetadataMatch(media,emptySet(),query,rankMetadataMatches(query,listOf(correct,c("other",title,year,"SERIES")))))
            val conflict=media.copy(providerYear=year+1)
            assertNull(automaticTextMetadataMatch(conflict,emptySet(),query,rankMetadataMatches(query,listOf(correct))))
        }
    }
    @Test fun uniqueRecommendedBuiltInLanguageCleanupWithoutSourceYearIsAccepted(){
        val media=Media("a","s","NL | Harry Potter en de Steen der Wijzen (NL GESPROKEN)",MediaKind.MOVIE)
        val query=presentationMetadataQuery(media)
        val correct=c("correct","Harry Potter en de Steen der Wijzen",2001)
        assertEquals(correct,automaticTextMetadataMatch(media,emptySet(),query,rankMetadataMatches(query,listOf(correct))))
        assertNull(automaticTextMetadataMatch(media,emptySet(),query,rankMetadataMatches(query,listOf(correct,c("other",correct.title,2025)))))
    }
    @Test fun unknownYearRetainsOlderAndDoesNotRecommendByRecency(){
        val recent=c("recent");val older=c("old",year=2012)
        val r=rankMetadataMatches(q,listOf(older,c("unrelated","Other",2026),recent))
        assertEquals(listOf(recent,older),r.choices);assertNull(r.recommended);assertNull(r.automatic)
    }
    @Test fun knownYearAndAliasWinOverRecency(){
        val old=c("old","Veilig huis",2012,alias="Safe House")
        val r=rankMetadataMatches(q.copy(year=2012),listOf(c("new"),old,c("series",kind="SERIES")))
        assertEquals(old,r.automatic)
    }
    @Test fun weakAndConflictingCandidatesRequireChoice(){
        assertNull(rankMetadataMatches(q,listOf(c("other","Other"))).automatic)
        assertNull(rankMetadataMatches(q.copy(year=2012),listOf(c("new"))).automatic)
        assertNull(rankMetadataMatches(q.copy(year=2025),listOf(c("new"),c("unknown",year=null))).automatic)
        assertEquals(c("only"),rankMetadataMatches(q,listOf(c("only"))).automatic)
    }
    @Test fun aNamesakeWithoutAYearOnlyCountsWhenItIsKnown(){
        val film=c("new").copy(votes=0)
        for(votes in listOf(null,0))assertEquals(film,rankMetadataMatches(q.copy(year=2025),listOf(film,c("unknown",year=null).copy(votes=votes))).automatic)
        assertNull(rankMetadataMatches(q.copy(year=2025),listOf(film,c("unknown",year=null).copy(votes=1))).automatic)
    }
    @Test fun theOnlyTitleOfTheYearMayHaveASubtitle(){
        val query=q.copy(year=2025)
        fun automatic(title:String,vararg others:HeadlessCandidate,asked:MetadataQuery=query)=rankMetadataMatches(asked,listOf(c("a",title),*others)).automatic?.handle
        assertEquals("a",automatic("Safe House: The Return"))
        assertEquals("a",automatic("Safe House",asked=q.copy(title="Safe House - The Return",year=2025)))
        assertEquals("Another year does not compete","a",automatic("Safe House: The Return",c("old","Safe House Stories",2012)))
        for(other in listOf("Safe House 2","Safe House II","Safe House Part Two","The Safe House","Safe Houses","House"))assertNull(other,automatic(other))
        assertNull("One word says too little",automatic("Safe House",asked=q.copy(title="Safe",year=2025)))
        assertNull(automatic("Safe House: The Return",c("b","Other",2025)));assertNull(automatic("Safe House: The Return",c("b","Other",null)))
        assertNull("The same title from another year may be meant",automatic("Safe House: The Return",c("b",year=2024)))
        assertNull("Without a year of the stream",automatic("Safe House: The Return",asked=q))
    }
    @Test fun aRuleOfTheUserLeadsToATitleOnlyWithTheYearOfTheStream(){
        val rules=setOf("XYZ")
        fun pick(media:Media,vararg found:HeadlessCandidate)=presentationMetadataQuery(media,learned=rules).let{automaticTextMetadataMatch(media,rules,it,rankMetadataMatches(it,found.toList()))}
        val media=Media("a","s","[XYZ] Safe House",MediaKind.MOVIE,providerYear=2025)
        assertTrue(requiresTitleReview(media,rules));assertFalse(allowsAutomaticVisualMetadata(media,rules))
        assertEquals(c("a"),pick(media,c("a")))
        assertNull("Two of them",pick(media,c("a"),c("b")));assertNull("Another year",pick(media,c("a",year=2024)))
        assertNull("Only exact titles after a rule",pick(media,c("a","Safe House: The Return")))
        assertNull("No year",pick(media.copy(providerYear=null),c("a")))
    }
    @Test fun strongArtworkOfTheSameYearConfirmsAnotherTitle(){
        val query=q.copy(title="Veilig huis",year=2025);val a=PosterFingerprint(List(6){0x123456789abcdefL},67)
        // The top of the picture is changed, as by a language banner: strong, but not nearly the same.
        val banner=a.copy(hashes=a.hashes.mapIndexed{i,h->if(i==0)h xor 255L else h})
        assertTrue(PosterMatching.strong(a,banner))
        assertEquals(c("a"),rankPosterMatches(query,listOf(c("a")),a,mapOf("a" to banner)).automatic)
        assertNull("Year unknown",rankPosterMatches(query.copy(year=null),listOf(c("a")),a,mapOf("a" to banner)).automatic)
        assertNull("Two with that artwork",rankPosterMatches(query,listOf(c("a"),c("b")),a,mapOf("a" to banner,"b" to a)).automatic)
    }
    @Test fun sharedSearchFallbackKeepsOriginalYearSafety()=kotlinx.coroutines.runBlocking{
        val asked=mutableListOf<MetadataQuery>()
        val query=q.copy(year=2012)
        val correct=c("correct",year=2012)
        val wrong=c("wrong",year=2025)
        val result=searchRankedMetadata(query){request->
            asked+=request
            HeadlessSearch("test",if(request.year==null)listOf(wrong,correct) else emptyList())
        }
        assertEquals(listOf(query,query.copy(year=null)),asked)
        assertEquals(correct,result.ranking.automatic)
        val incompatible=searchRankedMetadata(query){HeadlessSearch("test",listOf(wrong))}
        assertNull(incompatible.ranking.automatic)
    }
    @Test fun aChoiceSurvivesAnExtensionThatForgotItsResults()=kotlinx.coroutines.runBlocking{
        val expired=nl.streamcore.ipc.MetadataWire.EXPIRED
        fun answer(round:Int,vararg titles:String)=HeadlessSearch("s$round",titles.mapIndexed{i,t->c("r$round-$i").copy(title=t,overview="About "+t,votes=round)})
        suspend fun status(block:suspend ()->Unit)=try{block();null}catch(e:MetadataServiceError){e.status}
        val query=q.copy(year=null);val asked=mutableListOf<MetadataQuery>();val valid=mutableSetOf<String>()
        var titles=arrayOf("Ashes","Embers")
        val searches=RepeatableSearches{asked+=it;answer(asked.size,*titles).also{s->valid+=s.session}}
        val first=answer(0,"Ashes","Embers");searches.remember(query,first)
        suspend fun fetch(pick:HeadlessCandidate)=searches.withCandidate(first,pick){s,chosen->if(s.session !in valid)throw MetadataServiceError(expired);chosen}
        // Forgotten: the same question once more, and the same title out of the new answer, wherever it stands.
        titles=arrayOf("Embers","Ashes")
        assertEquals("r1-1",fetch(first.candidates[0]).handle);assertEquals(listOf(query),asked)
        // The new answer serves the next request too.
        assertEquals("r1-0",fetch(first.candidates[1]).handle);assertEquals(1,asked.size)
        // No longer there, or two that look the same: the user chooses, nothing is guessed.
        valid.clear();titles=arrayOf("Embers");assertEquals(expired,status{fetch(first.candidates[0])})
        valid.clear();titles=arrayOf("Ashes","Ashes");assertEquals(expired,status{fetch(first.candidates[0])})
        // An extension that forgets everything at once is not asked for ever, and another failure is not repeated.
        valid.clear();asked.clear();titles=arrayOf("Ashes")
        assertEquals(expired,status{searches.withCandidate(first,first.candidates[0]){_,_->throw MetadataServiceError(expired)}});assertEquals(2,asked.size)
        asked.clear();assertEquals("failed",status{searches.withCandidate(first,first.candidates[0]){_,_->throw MetadataServiceError("failed")}});assertTrue(asked.isEmpty())
    }
    @Test fun knownCleanupNeedsFullStrongPosterAndLearnedRulesRemainManual(){
        val media=Media("a","s","NL SUBS | Safe House (2025) HEVC",MediaKind.MOVIE)
        assertTrue(requiresTitleReview(media))
        assertTrue(allowsAutomaticVisualMetadata(media,emptySet()))
        assertFalse(allowsAutomaticVisualMetadata(media.copy(title="[XYZ] Safe House"),setOf("XYZ")))
        val best=c("best")
        val ref=PosterFingerprint(List(6){0L},67)
        val possible=PosterFingerprint(List(6){255L},67)
        val query=presentationMetadataQuery(media)
        assertNull(rankPosterMatches(query,listOf(best),listOf(ref),mapOf("best" to possible),true,requireFullPoster=true).automatic)
        assertEquals(best,rankPosterMatches(query,listOf(best),listOf(ref),mapOf("best" to ref),true,requireFullPoster=true).automatic)
    }
    @Test fun visualSelectionRequiresDistinctEvidenceAndAllCompetitors(){
        val recent=c("recent");val older=c("old",year=2012);val unknown=c("unknown",year=null)
        val a=PosterFingerprint(List(6){0x123456789abcdefL},67)
        val b=PosterFingerprint(List(6){0x123456789abcdefL.inv()},67)
        val images=mapOf("recent" to a,"old" to b)
        assertEquals(recent,rankPosterMatches(q,listOf(recent,older),a,images).automatic)
        assertNull(rankPosterMatches(q,listOf(recent,older),a,mapOf("recent" to a)).automatic)
        assertEquals(recent,rankPosterMatches(q,listOf(recent,older),a,mapOf("recent" to a),prefetchComplete=true).automatic)
        assertNull(rankPosterMatches(q,listOf(recent,older,unknown),a,mapOf("recent" to a),prefetchComplete=true).automatic)
        assertNull(rankPosterMatches(q,listOf(recent,older,unknown),a,images).automatic)
        assertNull(rankPosterMatches(q,listOf(recent,older),a,mapOf("recent" to a,"old" to a)).automatic)
        assertNull(rankPosterMatches(q.copy(year=2012),listOf(recent,older),a,images).automatic)
    }
    @Test fun possibleExactTitleCanBeAutomaticButAmbiguityRemainsBlocked(){
        val a=PosterFingerprint(List(6){0L},67)
        val possible=PosterFingerprint(List(6){255L},67)
        val unrelated=PosterFingerprint(List(6){-1L},67)
        val best=c("best");val other=c("other",year=2012)
        assertTrue(PosterMatching.possible(a,possible));assertFalse(PosterMatching.strong(a,possible))
        assertEquals(best,rankPosterMatches(q,listOf(best,other),a,mapOf("best" to possible,"other" to unrelated)).automatic)
        assertNull(rankPosterMatches(q,listOf(best,other),a,mapOf("best" to possible,"other" to possible)).automatic)
        assertEquals(best,rankPosterMatches(q,listOf(best,other),a,mapOf("best" to a,"other" to possible)).automatic)
    }
    @Test fun alternateTitleRequiresFullPosterAndUniqueCompatibleCandidate(){
        val query=MetadataQuery("Synthetic long title","MOVIE",null,"nl-NL")
        val alias=c("alias","Synthetic abbreviation",2025)
        val competitor=c("other","Another movie",2025)
        val a=PosterFingerprint(List(6){0x123456789abcdefL},67)
        assertEquals(alias,rankPosterMatches(query,listOf(alias),a,mapOf("alias" to a)).automatic)
        assertNull(rankPosterMatches(query,listOf(alias,competitor),a,mapOf("alias" to a)).automatic)
        assertNull(rankPosterMatches(query.copy(year=2012),listOf(alias),a,mapOf("alias" to a)).automatic)
        val changed=a.copy(hashes=a.hashes.mapIndexed{i,h->if(i==0)h xor 255L else h})
        assertNull(rankPosterMatches(query,listOf(alias),a,mapOf("alias" to changed)).automatic)
    }
    @Test fun confirmedVariantsCorroborateDistinctVisualCandidate(){
        val anchor=PosterFingerprint(List(6){0L},67)
        val alternate=PosterFingerprint(List(6){1L},67)
        val image=PosterFingerprint(List(6){255L},67)
        val target=c("target");val older=c("old",year=2009);val unknown=c("unknown",year=null)
        val images=mapOf("target" to image)
        assertNull(rankPosterMatches(q,listOf(target,older),anchor,images,true).automatic)
        assertEquals(target,rankPosterMatches(q,listOf(target,older),listOf(anchor,alternate),images,true).automatic)
        assertNull(rankPosterMatches(q,listOf(target,older),listOf(anchor,anchor),images,true).automatic)
        assertNull(rankPosterMatches(q,listOf(target,older),listOf(anchor,alternate),images,false).automatic)
        val blocked=rankPosterMatches(q,listOf(target,unknown),listOf(anchor,alternate),images,true)
        assertNull(blocked.automatic)
        assertTrue(blocked.reason.contains("Posterbewijs ontbreekt"))
        assertNull(rankPosterMatches(q,listOf(target,older),listOf(anchor,alternate),images+("old" to image),true).automatic)
    }
    @Test fun sameNamedProductionsDoNotRecommendNewestAndPosterEvidenceSelectsOlder(){
        val query=MetadataQuery("Ad Vitam","MOVIE",null,"nl-NL")
        val older=c("old","Ad Vitam",2025)
        val newer=c("new","Ad Vitam",2026)
        val r=rankMetadataMatches(query,listOf(newer,older))
        assertNull(r.recommended);assertNull(r.automatic)
        val reference=PosterFingerprint(List(6){0L},67)
        val wrong=PosterFingerprint(List(6){-1L},67)
        assertEquals(older,rankPosterMatches(query,r.choices,reference,mapOf("old" to reference,"new" to wrong),true).automatic)
    }
    @Test fun originalTitleCanIdentifyUniqueLocalizedCandidateWithUnknownSourceYear(){
        val query=MetadataQuery("A Copenhagen Love Story","MOVIE",null,"en-US")
        val localized=c("alias","Sult",2025,alias="A Copenhagen Love Story")
        assertEquals(localized,rankMetadataMatches(query,listOf(localized)).automatic)
        assertNull(rankMetadataMatches(query,listOf(localized,c("other","A Copenhagen Love Story",2026))).automatic)
    }
    @Test fun aNumberAsAWordIsTheSameNameAndNotCertainWithoutAYear(){
        val older=c("older","Gone by 60 Lights",1974);val newer=c("newer","Gone by Sixty Lights",2000)
        val unknown=MetadataQuery("Gone by 60 Lights","MOVIE",null,"nl-NL")
        val r=rankMetadataMatches(unknown,listOf(older,newer))
        assertNull(r.automatic);assertEquals(setOf("older","newer"),r.choices.map{it.handle}.toSet())
        // Once the user refused one of the two, the other is the only one with this name.
        assertEquals(newer,rankMetadataMatches(unknown,listOf(newer)).automatic)
        assertEquals(older,rankMetadataMatches(unknown.copy(year=1974),listOf(older,newer)).automatic)
        assertEquals(newer,rankMetadataMatches(unknown.copy(year=2000),listOf(older,newer)).automatic)
        // With a year the literal name goes first.
        assertEquals("nine",rankMetadataMatches(MetadataQuery("9","MOVIE",2009,"nl-NL"),listOf(c("nine","9",2009),c("word","Nine",2009))).automatic?.handle)
        assertTrue(sameTitleName("Twenty-One Rooms","21 Rooms"));assertFalse(sameTitleName("Rooms 2","Rooms 3"));assertFalse(sameTitleName("Agent 007","Agent Seven"))
    }
}
