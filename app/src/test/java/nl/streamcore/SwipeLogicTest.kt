package nl.streamcore

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import javax.crypto.spec.SecretKeySpec

class SwipeLogicTest{
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    private val people=listOf("a","b","c").map{SwipeParticipant(it,it)}
    private fun candidate(s:String)=SwipeCandidate(s,"MOVIE",s,null,null)
    private fun row(id:String,title:String="Film $id (2000)")=CollectionEntry(CatalogRailRow("s","g",id,title,"NL",null,id,1),null)
    private fun title(ref:String,name:String="Titel $ref",year:Int=2000)=CollectionEntry(null,ExternalEntry(ref,"MOVIE",name,mediaIdentity("MOVIE",name,null,year).key,year,null,Availability.MISSING))
    private fun session(vararg votes:SwipeVote)=SwipeSession("1","Test",people,listOf("x","y","z").map(::candidate),votes.toList(),1)

    @Test fun matchNeedsEveryone(){
        val s=session(SwipeVote("a","x",1),SwipeVote("b","x",1),SwipeVote("c","x",1),SwipeVote("a","y",1),SwipeVote("b","y",1),SwipeVote("c","y",0),SwipeVote("a","z",1),SwipeVote("b","z",1),SwipeVote("c","z",-1))
        assertTrue(s.finished);assertEquals(listOf("x"),s.matches().map{it.subject});assertEquals(listOf("y"),s.almost().map{it.subject});assertEquals(3,s.likes("a"))
    }
    @Test fun everyoneContinuesWhereTheyStopped(){
        val s=session(SwipeVote("a","x",-1),SwipeVote("a","y",0))
        assertEquals("z",s.next("a")!!.subject);assertEquals("x",s.next("b")!!.subject);assertEquals(2,s.rated("a"));assertFalse(s.finished);assertTrue(s.matches().isEmpty())
    }
    @Test fun sourcesCombineIntoOneUniquePile()=runBlocking{
        val all=SwipeOptions(AvailabilityFilter.ALL,hideSeen=false,hideRated=false,random=false)
        // The same work as a bundle and as a list title is one candidate.
        val pile=swipeCandidates(listOf(listOf(row("1","Voorbeeld (2000)"),row("2")),listOf(row("2"),title("9","Voorbeeld",2000),title("8"))),"MOVIE",all,emptySet(),emptySet(),crypto)
        assertEquals(listOf("Voorbeeld","Film 2","Titel 8"),pile.map{it.title.substringBefore(" (")})
        assertEquals(2,swipeCandidates(listOf(listOf(row("1"),row("2"),title("8"))),"MOVIE",all.copy(filter=AvailabilityFilter.AVAILABLE),emptySet(),emptySet(),crypto).size)
        assertEquals(listOf("8"),swipeCandidates(listOf(listOf(row("1"),title("8"))),"MOVIE",all.copy(filter=AvailabilityFilter.UNAVAILABLE),emptySet(),emptySet(),crypto).map{it.ref})
        assertEquals(1,swipeCandidates(listOf(listOf(row("1"),row("2"))),"MOVIE",all.copy(hideSeen=true),setOf("1"),emptySet(),crypto).size)
        assertEquals(1,swipeCandidates(listOf(listOf(row("1"),row("2"))),"MOVIE",all.copy(hideRated=true),emptySet(),setOf(pile[1].subject),crypto).size)
        assertEquals(1,swipeCandidates(listOf(listOf(row("1"),row("2"))),"MOVIE",all.copy(maximum=1),emptySet(),emptySet(),crypto).size)
    }
    @Test fun unknownAgeIsNeverCalledSuitable()=runBlocking{
        val options=SwipeOptions(hideSeen=false,hideRated=false,random=false,maxAge=12)
        val pile=swipeCandidates(listOf(listOf(row("1"),row("2"),row("3"))),"MOVIE",options,emptySet(),emptySet(),crypto){mapOf("1" to 12,"2" to 16)[it.row!!.id]}
        assertEquals(listOf("1"),pile.map{it.row!!.id})
    }
    @Test fun certificationsOfSeveralCountries(){
        mapOf("AL" to 0,"6" to 6,"12" to 12,"16+" to 16,"FSK 18" to 18,"PG-13" to 13,"R" to 17,"12A" to 12,"TV-MA" to 17,"" to null,"NR" to null,"unknown" to null,"99" to null).forEach{(v,age)->assertEquals(v,age,certificationAge(v))}
        assertNull(certificationAge(null))
    }
    @Test fun aCardFollowsDistanceOrADeliberateFling(){
        assertEquals(1,swipeDecision(400f,0f,1000f));assertEquals(-1,swipeDecision(-400f,0f,1000f))
        assertEquals(0,swipeDecision(200f,0f,1000f));assertEquals(1,swipeDecision(100f,2500f,1000f))
        // Thrown back towards the middle means no, and a nervous touch is not a choice.
        assertEquals(0,swipeDecision(400f,-2500f,1000f));assertEquals(0,swipeDecision(10f,2500f,1000f));assertEquals(0,swipeDecision(10f,10f,0f))
    }
    @Test fun factsLeaveUnknownValuesOut(){
        assertEquals(listOf("2001"),swipeFacts("MOVIE",null,2001,null))
        val r=MetadataRecord("SYNTHETIC","1","Voorbeeld","SERIES",2003,"",8.0,1,details=MetadataDetails(listOf("Drama","Actie"),65,certification="12",seasons=1))
        assertEquals(listOf("2003","1 seizoen","1u 5m per aflevering","12","Drama, Actie"),swipeFacts("SERIES",r,2001,listOf("Anders")))
    }
    @Test fun aSeriesOpensWhereTheUserIs(){
        fun e(id:String,season:Int)=Media(id,"s","Deel",MediaKind.EPISODE,season=season,episode=1)
        val sections=seasonSections(listOf(e("0",0),e("1",1),e("2",2)))
        assertEquals("1",startSeason(sections,null)!!.key);assertEquals("2",startSeason(sections,e("2",2))!!.key);assertEquals("1",startSeason(sections,e("9",2))!!.key)
        assertNull(startSeason(emptyList(),null))
    }
}
