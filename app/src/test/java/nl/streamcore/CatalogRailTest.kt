package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class CatalogRailTest{
    private fun row(id:String,category:String,key:String=id,count:Int=1)=CatalogRailRow("synthetic","g",id,"Film "+id,category,null,key,count)
    @Test fun channelAliasesAndBoundaries(){
        assertEquals("Studio Plus",channelRail("NL | Studio Plus"))
        assertEquals("Studio Plus",channelRail("[EN] Studio Plus"))
        assertEquals("Studio Plus",channelRail("MULTI - Studio Plus"))
        assertEquals("New Releases",channelRail("NL | BIOSCOOP"))
        assertEquals("New Releases",channelRail("EN New Released"))
        assertEquals("New Releases",channelRail("MULTI Cinema"))
        assertEquals("Overig",channelRail(""))
    }
    @Test fun customChannelLinksAndPrecedence(){
        val rules=parseChannelRules("Studio Premium|studio,studio plus\nLocal|NL | Studio Plus\nNieuwe films|cinema,bioscoop")!!
        assertEquals("Studio Premium",channelRail("MULTI Studio Plus",rules))
        assertEquals("Local",channelRail("NL | Studio Plus",rules))
        assertEquals("Nieuwe films",channelRail("EN Cinema",rules))
        assertEquals("Unmapped",channelRail("EN Unmapped",rules))
        assertEquals(rules,parseChannelRules(formatChannelRules(rules)))
        assertNull(parseChannelRules("A|cinema\nB|cinema"))
        assertEquals(emptyList<ChannelRailRule>(),parseChannelRules(""))
    }
    @Test fun canonicalSearchPeersCountWithoutCreatingAnUnmatchedCard(){
        val a=RailProjectionRow("s","g","a","Title","Channel",null,"g:canonical:one",true)
        val rows=collapseRailProjection(listOf(a,a.copy(id="b",matched=false),a.copy(id="c",presentationKey="s:c",matched=false)))
        assertEquals(listOf("a"),rows.map{it.id})
        assertEquals(2,rows.single().variantCount)
    }
    @Test fun bundleAppearsOncePerRailAndRetainsOtherCategoryMembership(){
        val a=row("a","NL | Studio", "confirmed",2)
        val b=row("b","EN | Studio","confirmed",2)
        val c=row("c","MULTI Cinema","confirmed",3)
        val d=row("d","NL | Studio", "unconfirmed")
        val rails=buildCatalogRails(listOf(a,b,c,d),parseGenreRules(defaultGenreRulesText)!!,emptyMap(),"MOVIE")
        assertEquals(listOf("New Releases","Studio"),rails.channels.map{it.label})
        assertEquals(listOf("confirmed","unconfirmed"),rails.channels.last().cards.map{it.presentationKey})
        assertEquals(2,rails.channels.last().cards.first().variantCount)
        assertEquals(1,rails.channels.first().cards.size)
        assertEquals(2,rails.genres.single().cards.size)
    }
    @Test fun genresFollowBothCategoryAndMetadataForEveryTitleInACategory(){
        val rules=parseGenreRules("Actie|action\nKomedie|comedy")!!
        val rows=(1..3).map{row("r$it","EN | Action")}
        val info=mapOf(MetadataFilterIdentity("synthetic","r2","Film r2","MOVIE",null) to listOf("Comedy"))
        val rails=buildCatalogRails(rows,rules,info,"MOVIE").genres
        assertEquals(listOf("Actie" to listOf("r1","r2","r3"),"Komedie" to listOf("r2")),rails.map{r->r.label to r.cards.map{it.id}})
    }
    @Test fun searchShowsATitleOnceUnderItsMainGenre(){
        val rules=parseGenreRules(defaultGenreRulesText)!!
        val a=row("a","EN | Adventure","film",3);val b=row("b","NL | Fantasy Films","film",3);val c=row("c","HBOMAX","film",3)
        val other=row("d","EN | Adventure")
        val info=mapOf(MetadataFilterIdentity("synthetic","c","Film c","MOVIE",null) to listOf("Fantasy","Avontuur"))
        fun shown(rails:List<CatalogRail>)=rails.map{r->r.label to r.cards.map{it.presentationKey}}
        val found=buildCatalogRails(listOf(a,b,c,other),rules,info,"MOVIE",mainGenreOnly=true)
        assertEquals(listOf("Adventure" to listOf("d"),"Fantasy Films" to listOf("film"),"Hbomax" to listOf("film")),shown(found.channels))
        assertEquals(listOf("Avontuur" to listOf("d"),"Fantasy" to listOf("film")),shown(found.genres))
        // Browsing keeps every category.
        val all=buildCatalogRails(listOf(a,b,c,other),rules,info,"MOVIE")
        assertEquals(listOf("film","d"),all.channels.first().cards.map{it.presentationKey})
        assertEquals(2,all.genres.count{r->r.cards.any{it.presentationKey=="film"}})
    }
    @Test fun withoutMetadataTheGenreWithMostVersionsWins(){
        val rows=listOf(row("a","EN | Adventure","film"),row("b","NL | Fantasy","film"),row("c","FR | Fantasy","film"))
        val rails=buildCatalogRails(rows,parseGenreRules(defaultGenreRulesText)!!,emptyMap(),"MOVIE",mainGenreOnly=true)
        assertEquals(listOf("Fantasy"),rails.channels.map{it.label})
        assertEquals(listOf("Fantasy"),rails.genres.map{it.label})
    }
    @Test fun onlyANameThatIsAGenreCountsAsOne(){
        val names=GenreNames(emptyList())
        assertEquals(listOf("Actie","Avontuur"),names.of("Action & Adventure"))
        assertEquals(listOf("Sciencefiction","Fantasy"),names.of("NL | Sci-Fi & Fantasy Movies"))
        assertEquals(emptyList<String>(),names.of("Studio Family"))
        assertEquals(emptyList<String>(),names.of("HBOMAX"))
        assertEquals(emptyList<String>(),names.of("Films"))
    }
    @Test fun refreshStaysASmallShareOfTheReadTime(){
        assertEquals(15_000L,railRefreshDelay(200))
        assertEquals(80_000L,railRefreshDelay(4_000))
        assertEquals(300_000L,railRefreshDelay(45_000))
    }
    @Test fun localGenresAndCustomAliasesRespectExactTokens(){
        val rules=parseGenreRules("Misdaad|crime\nKomedie|comedy\nActie|action")!!
        val a=row("a","NL | Crime")
        val b=row("b","EN | Transaction")
        val c=row("c","Studio")
        val info=mapOf(MetadataFilterIdentity(c.source,c.id,c.title,"SERIES",null) to listOf("Comedy","Action"))
        val rails=buildCatalogRails(listOf(a,b,c),rules,info,"SERIES")
        assertEquals(listOf("Misdaad","Komedie","Actie","Overig / onbekend genre"),rails.genres.map{it.label})
        assertEquals("b",rails.genres.last().cards.single().id)
        assertEquals(rules,parseGenreRules(formatGenreRules(rules)))
        assertNull(parseGenreRules("Actie|action\nactie|other"))
    }
}
