package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class CatalogRankingTest{
    private val day=86_400_000L
    private val now=1_798_500_000_000L // December 2026
    private val rules=parseGenreRules(defaultGenreRulesText)!!
    private fun row(id:String,channel:String,daysAgo:Long?,year:Int?,key:String="s:$id",generation:String="g")=
        CatalogRailRow("one",generation,id,id,channel,null,key,1,daysAgo?.let{now-it*day},year)
    private fun index(rows:List<CatalogRailRow>,ranking:CatalogRanking?=CatalogRanking(now),genres:List<GenreRailRule> =rules,info:Map<MetadataFilterIdentity,List<String>> = emptyMap(),channels:List<ChannelRailRule> =defaultChannelRules)=
        buildCatalogRails(rows,genres,info,"SERIES",channels,ranking=ranking)
    private fun CatalogRail.ids()=cards.map{it.id}

    @Test fun newTitlesComeFirstAndAnOldSeriesThatWasJustUploadedDoesNotBeatThem(){
        val rail=index(listOf(row("1969","Abc",1,1969),row("Accused","Abc",400,2012),row("Fresh","Abc",3,2026),row("Recent","Abc",60,2026))).channels.single()
        assertEquals(listOf("Fresh","Recent","1969","Accused"),rail.ids())
    }
    @Test fun withoutDatesOfTheProviderTheYearDecides(){
        assertEquals(listOf("c","a","b"),index(listOf(row("a","Abc",null,2019),row("b","Abc",null,null),row("c","Abc",null,2026))).channels.single().ids())
    }
    @Test fun popularGoesBeforeUnknownAndUnknownBeforeUnpopular(){
        val key={id:String->PhysicalCatalogKey("one",id)}
        val popular=popularity(listOf(VoteCount(key("low"),"x",3),VoteCount(key("mid"),"x",500),VoteCount(key("high"),"x",90_000)))
        assertEquals(mapOf(key("low") to 0.0,key("mid") to .5,key("high") to 1.0),popular)
        val rows=listOf("low","unknown","high").map{row(it,"Abc",10,2024)}
        assertEquals(listOf("high","unknown","low"),index(rows,CatalogRanking(now,popular)).channels.single().ids())
    }
    @Test fun votesAreOnlyComparedWithinTheirOwnSource(){
        val a=PhysicalCatalogKey("one","a");val b=PhysicalCatalogKey("one","b")
        assertEquals(mapOf(a to .5,b to .5),popularity(listOf(VoteCount(a,"x",40),VoteCount(b,"y",2_000_000))))
    }
    @Test fun railsWithTheMostNewsComeFirstAndLinkedChannelsStay(){
        val rows=(1..10).map{row("a$it","Aaa",900,2001)}+(1..10).map{row("z$it","Zzz",2,2026)}+row("one","Mmm",0,2026)+row("rest","",0,2026)+row("cinema","Cinema",2000,1990)
        val found=index(rows)
        assertEquals(listOf("New Releases","Zzz","Mmm","Aaa","Overig"),found.channels.map{it.label})
        assertEquals(listOf("c:New Releases","c:Aaa","c:Mmm","c:Zzz","c:Overig"),found.usual.filter{it.startsWith("c:")})
        assertEquals("Another order is the order that was asked for",listOf("New Releases","Aaa","Mmm","Zzz","Overig"),index(rows,null).channels.map{it.label})
    }
    @Test fun genresThatSomebodyWroteDownKeepTheirOrder(){
        val rows=listOf(row("a","Action",900,2001),row("b","Western",2,2026))
        assertEquals(listOf("Western","Actie"),index(rows).genres.map{it.label})
        assertEquals(listOf("Actie","Western"),index(rows,genres=parseGenreRules("Actie|action\nWestern")!!).genres.map{it.label})
    }
    @Test fun nothingMovesWhenBundlesAndGenresArrive(){
        val ranking=CatalogRanking(now)
        val a=(1..6).map{row("a$it","Aaa",it*20L,2024)};val b=(1..6).map{row("b$it","Bbb",it*20L+5,2024)}
        val before=index(a+b,ranking)
        // b6 turns out to be the same series as a1, which is much newer, and all of them get a genre.
        val bundled=(a+b).map{if(it.id in setOf("a1","b6"))it.copy(presentationKey="g:one",variantCount=2) else it}
        val after=index(bundled,ranking,info=b.associate{MetadataFilterIdentity(it.source,it.id,it.title,"SERIES",null) to listOf("Drama")})
        assertEquals(before.channels.map{it.label to it.ids()},after.channels.map{it.label to it.ids()})
    }
    @Test fun aSynchronizedSourceBringsItsNewEpisodesForward(){
        val ranking=CatalogRanking(now)
        assertEquals(listOf("a","b"),index(listOf(row("a","Abc",30,2025),row("b","Abc",90,2025)),ranking).channels.single().ids())
        assertEquals(listOf("b","a"),index(listOf(row("a","Abc",30,2025,generation="h"),row("b","Abc",0,2025,generation="h")),ranking).channels.single().ids())
    }
    @Test fun aRailThatNobodyMovedFollowsTheRankingInItsPlace(){
        fun rail(key:String)=CatalogRail(key,emptyList(),key)
        val rails=listOf("c:Zzz","c:Mmm","c:Aaa").map(::rail);val usual=listOf("c:Aaa","c:Mmm","c:Zzz")
        fun order(vararg keys:String,hidden:Set<String> = emptySet())=arrangeRails(rails,RailLayout(keys.toList(),hidden),usual=usual).map{it.key}
        assertEquals("Stored by hiding one",listOf("c:Zzz","c:Mmm"),order("c:Aaa","c:Mmm","c:Zzz",hidden=setOf("c:Aaa")))
        assertEquals("Only what is hidden was stored",listOf("c:Zzz","c:Aaa"),order("c:Mmm",hidden=setOf("c:Mmm")))
        assertEquals("Moved by the user",listOf("c:Mmm","c:Aaa","c:Zzz"),order("c:Mmm","c:Aaa","c:Zzz"))
    }
    @Test fun featuredTitlesAreTheBestOfAllRails(){
        val rows=(1..5).flatMap{r->(1..12).map{row("$r-$it","Channel $r",if(r==5 && it==12)0 else 500,if(r==5 && it==12)2026 else 2010)}}
        val found=index(rows)
        assertEquals("5-12",heroCandidates(found.channels.sortedBy{it.label},found.ranking).first().id)
    }
    @Test fun theStandardOrderHasOneNameForTheDatabase(){
        assertEquals("ADDED_NEW",BrowseSort.ADDED_LATEST.query);assertEquals("ADDED_NEW",BrowseSort.ADDED_NEW.query);assertEquals("MANUAL",BrowseSort.MANUAL.query)
        assertFalse(BrowseSort.ADDED_LATEST in BrowseSort.choices(false))
    }
}
