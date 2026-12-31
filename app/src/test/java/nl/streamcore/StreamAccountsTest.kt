package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

/** Synthetic addresses only; the two accounts are made here, so none stands written out. */
class StreamAccountsTest{
    private val host="http://example.test"
    private fun source(id:String,user:String,password:String,base:String=host)=Source(id,id,base,SourceKind.XTREAM,user,password,allowHttp=true)
    private val one=source("iptv1","u","p");private val two=source("iptv2","v","pass")
    private fun address(s:Source,file:String,type:String="movie")=listOf(s.url,type,s.user,s.password,file).filter{it.isNotEmpty()}.joinToString("/")
    private fun film(s:Source,file:String="8352910.mkv",type:String="movie",kind:MediaKind=MediaKind.MOVIE,title:String="Film (2024)")=
        Media(stableId(s.id,kind.name,file.substringBefore('.')),s.id,title,kind,address(s,file,type))

    @Test fun theDomainAndTheFileSayWhichStreamItIs(){
        assertTrue(sameStream(film(one),film(two)))
        assertTrue("Without a folder for the kind",sameStream(film(one,type=""),film(two,type="")))
        assertTrue("The port and the scheme are not another provider",sameStream(film(one),film(two.copy(url="https://EXAMPLE.test:8443"))))
        assertFalse(sameStream(film(one),film(two,"8352911.mkv")))
        assertFalse(sameStream(film(one),film(two,"8352910.mp4")))
        assertFalse(sameStream(film(one),film(two.copy(url="http://images.example.test"))))
        assertFalse("Never within one source",sameStream(film(one),film(one)))
    }
    @Test fun theSameNumberOfAnotherKindIsAnotherStream(){
        assertFalse(sameStream(film(one),film(two,type="series",kind=MediaKind.EPISODE)))
    }
    @Test fun aChannelIsTheSameInEveryFormat(){
        fun tv(s:Source,file:String)=film(s,file,"live",MediaKind.TV)
        assertTrue(sameStream(tv(one,"77.ts"),tv(two,"77.m3u8")));assertTrue(sameStream(tv(one,"77"),tv(two,"77.ts")))
        assertFalse(sameStream(tv(one,"77.ts"),tv(two,"78.ts")))
    }
    @Test fun oneStreamHasOneKeyThroughEveryAccount(){
        fun key(s:Source,m:Media)=streamKey(m.kind,m.url,m.seriesId,s)
        assertEquals(key(one,film(one)),key(two,film(two)));assertTrue(key(one,film(one)).isNotEmpty())
        assertNotEquals(key(one,film(one)),key(two,film(two,"8352911.mkv")))
        assertNotEquals("A film and an episode can carry the same number",key(one,film(one)),key(one,film(one,type="series",kind=MediaKind.EPISODE)))
        val series=Media("a",one.id,"Tides",MediaKind.SERIES,seriesId="77")
        assertEquals(key(one,series),key(two,series.copy(id="b",source=two.id)))
        assertNotEquals(key(one,series),key(source("far","u","p","http://images.example.test"),series))
        assertEquals("",key(one,film(one).copy(url="$host/films/film.mkv")))
        for(secret in listOf(two.user,two.password))assertFalse(key(two,film(two)).split("\n").contains(secret))
    }
    @Test fun accountsAtOneProviderAreOneChoice(){
        val far=source("far","u","p","http://images.example.test");val all=listOf(one,far,two)
        assertEquals(listOf(listOf("iptv1","iptv2"),listOf("far")),providerGroups(all).map{g->g.map{it.id}})
        assertEquals(listOf("iptv1"),earlierAccounts(all,"iptv2"));assertTrue(earlierAccounts(all,"iptv1").isEmpty());assertTrue(earlierAccounts(all,"far").isEmpty())
        assertTrue("An account that is off shows nothing",earlierAccounts(listOf(one.copy(enabled=false),two),"iptv2").isEmpty())
        assertEquals(listOf("iptv1","iptv2"),sourceChoice(all,"iptv2").map{it.id});assertEquals(all,sourceChoice(all,""));assertEquals("iptv1 + iptv2",listOf(one,two).accountNames())
    }
    @Test fun aClosedConnectionCountsAsOursForAShortTime(){
        OwnConnections.forget();assertFalse(OwnConnections.recent("a",1_000L))
        OwnConnections.used("a",1_000L);assertTrue(OwnConnections.recent("a",100_000L));assertFalse(OwnConnections.recent("a",200_000L));assertFalse(OwnConnections.recent("b",1_000L))
        OwnConnections.forget()
    }
    @Test fun aNameThatEveryStreamHasIsNoProof(){
        assertNull(streamFile("$host/a/b/index.m3u8"));assertNull(streamFile("$host/channels/a/b/1.ts"))
        assertNull(streamFile("$host/movie/a/1.mkv"));assertNull(streamFile("$host/a/b/1.ts?part=2"));assertNull(streamFile("file:///a/b/1.mkv"));assertNull(streamFile(""))
    }
    @Test fun theShownAddressHoldsNoAccount(){
        assertEquals("$host/movie/*U*/*P*/8352910.mkv",maskedStreamUrl(film(one).url))
        assertEquals("$host/*U*/*P*/8352910.mkv",maskedStreamUrl(film(one,type="").url))
        assertEquals("$host/get.php?username=*U*&password=*P*&type=m3u",maskedStreamUrl("$host/get.php?username=u&password=p&type=m3u"))
        assertNull("No account in it",maskedStreamUrl("$host/films/film.mkv"))
        assertFalse(streamFile(film(two).url).toString().contains("pass"))
    }
    @Test fun theComparisonOfVersionsKnowsTheOtherAccount(){
        assertEquals("Dezelfde stream via een ander account",streamUrlComparisonLabel(film(one).url,film(two).url))
        assertEquals("Verschillende stream-URL's",streamUrlComparisonLabel(film(one).url,film(two,"1.mkv").url))
    }
    @Test fun onlyAnotherAccountAtTheSameProviderJoinsThePool(){
        val pool=accountPool(listOf(one,two,source("same","u","p"),source("elsewhere","a+b","secret","http://images.example.test"),source("off","a+b","p").copy(enabled=false),
            Source("direct","direct","$host/a.mp4",SourceKind.DIRECT,allowHttp=true)))
        assertEquals(listOf("iptv2"),pool["iptv1"]?.map{it.id});assertEquals(listOf("iptv1","same"),pool["iptv2"]?.map{it.id})
        assertEquals(setOf("iptv1","iptv2","same"),pool.keys)
    }
    @Test fun theStreamIsFoundInTheOtherCatalogByItsNumber(){
        assertTrue(film(two).id in accountIds(film(one),one,two))
        val list=film(two).copy(id=stableId(two.id,film(two).url,"Film (2024)"))
        assertTrue("Imported as a playlist",list.id in accountIds(film(one),one,two))
        assertTrue(stableId(two.id,"episode","5") in accountIds(film(one,"5.mkv","series",MediaKind.EPISODE),one,two))
        assertTrue(accountIds(film(one).copy(url="$host/film.mkv"),one,two).isEmpty())
    }
    @Test fun anAccountIsLeftOnlyWhenItIsKnownToBeFullOrOver(){
        val now=1_000_000_000L
        fun account(active:Int?,maximum:Int?,status:String="Active",expiry:Long?=null)=Account(status,active,maximum,expiry,now)
        assertTrue(accountUsable(account(0,1),now));assertFalse(accountUsable(account(1,1),now));assertTrue(accountUsable(account(1,2),now))
        assertTrue("This device just let go",accountUsable(account(1,1),now,released=true));assertFalse(accountUsable(account(2,1),now,released=true))
        assertTrue("No limit known",accountUsable(account(3,0),now));assertTrue(accountUsable(account(null,1),now))
        assertFalse(accountUsable(account(0,1,"Expired"),now));assertFalse(accountUsable(account(0,1,expiry=now-1),now))
    }
    @Test fun theNewestPlaceCounts(){
        val old=watchCheckpoint(film(one),10_000,100_000,1_000)!!;val new=watchCheckpoint(film(two),50_000,100_000,2_000)!!
        assertEquals(50_000L,newestWatch(old,listOf(new))?.position);assertEquals(50_000L,newestWatch(null,listOf(new))?.position);assertEquals(old,newestWatch(old,emptyList()));assertNull(newestWatch(null,emptyList()))
    }
    private fun item(key:String,year:Int?=null,verified:String?=null)=IdentityEvidence(key,year,verified,verified)
    @Test fun twoAccountsAreOneTitleAlsoWithoutAYear(){
        val rows=listOf(item("a"),item("b"),item("c"))
        val group=accountGroups(rows,emptyList(),listOf(listOf("a","b")),emptyList()).single()
        assertEquals(listOf("a","b"),group.keys);assertEquals("CONFIRMED",group.confidence)
    }
    @Test fun aBundleKeepsItsOtherVersions(){
        val rows=listOf(item("a",2024),item("b",2024),item("c",2024))
        val before=identityGroups(rows)
        assertEquals(before,accountGroups(rows,emptyList(),listOf(listOf("a","b")),before))
        val pair=rows.take(2);assertEquals("CONFIRMED",accountGroups(pair,emptyList(),listOf(listOf("a","b")),identityGroups(pair)).single().confidence)
    }
    @Test fun theDecisionOfTheUserAndAConflictGoFirst(){
        val rows=listOf(item("a"),item("b"));val copies=listOf(listOf("a","b"))
        assertTrue(accountGroups(rows,listOf(ReviewEdge("a","b","REJECT")),copies,emptyList()).isEmpty())
        assertTrue(accountGroups(listOf(item("a",verified="x"),item("b",verified="y")),emptyList(),copies,emptyList()).isEmpty())
    }
}
