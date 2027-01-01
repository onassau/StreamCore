package nl.streamcore

import nl.streamcore.ipc.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class UpcomingTitleTest{
    private val now=releaseMillis("2027-03-10")!!
    private val item=ExternalListItem("LIST","53","MOVIE","Het rooster 5",year=2027,released="2027-05-07",overview="Kort.",genres=listOf("Actie"))

    @Test fun onlyATitleThatIsNotThereAndNotOutIsStillToCome(){
        val later=releaseMillis("2027-05-07")
        for(s in listOf(Availability.SOON,Availability.MISSING,Availability.POSSIBLE,Availability.REMOVED))assertTrue(s.name,stillToCome(s,later,now))
        assertFalse(stillToCome(Availability.AVAILABLE,later,now));assertTrue(stillToCome(Availability.SOON,null,now));assertFalse(stillToCome(Availability.MISSING,null,now));assertFalse(stillToCome(Availability.SOON,now,now))
    }
    @Test fun theDateCorrectsTheStateOfTheLastImport(){
        val past=releaseMillis("2027-03-01");val later=releaseMillis("2027-05-07")
        assertEquals(Availability.MISSING,currentState(Availability.SOON,past,now));assertEquals(Availability.SOON,currentState(Availability.MISSING,later,now))
        assertEquals(Availability.SOON,currentState(Availability.SOON,null,now));assertEquals(Availability.MISSING,currentState(Availability.MISSING,null,now))
        for(s in listOf(Availability.AVAILABLE,Availability.POSSIBLE,Availability.REMOVED))for(d in listOf(past,later,null))assertEquals(s,currentState(s,d,now))
    }
    @Test fun theReleaseCountsDown(){
        val day=LocalDate.of(2027,5,7)
        assertEquals("7 mei 2027 · nog 58 dagen",releaseCountdown(day,LocalDate.of(2027,3,10)));assertEquals("7 mei 2027 · morgen",releaseCountdown(day,day.minusDays(1)))
        assertEquals("7 mei 2027",releaseCountdown(day,day));assertEquals("7 mei 2027",releaseCountdown(day,day.plusDays(3)))
        assertEquals("Engels",languageName("en"))
    }
    @Test fun theFullAnswerCompletesTheListAndNeverEmptiesIt(){
        val basic=item.record("picture")!!
        assertEquals(listOf("Actie"),basic.details!!.genres);assertEquals("picture",basic.details!!.backdropBase64);assertEquals("Kort.",basic.overview);assertNull(basic.extended)
        val full=MetadataRecord("LIST","53","Het rooster 5","MOVIE",2028,"",null,null,details=MetadataDetails(runtime=120,backdropBase64="other"),extended=MetadataExtended(cast=listOf(MetadataCredit("A","B"))))
        val both=item.record("picture",full)!!
        assertEquals("Kort.",both.overview);assertEquals(listOf("Actie"),both.details!!.genres);assertEquals(120,both.details!!.runtime);assertEquals("picture",both.details!!.backdropBase64);assertEquals(1,both.extended!!.cast.size)
        assertNull(item.copy(votes=0).record(null)!!.votes);assertEquals(3,item.copy(votes=3).record(null)!!.votes)
        assertEquals("other",item.record(null,full)!!.details!!.backdropBase64)
        // Trailers are searched once: the same title before and after the full answer.
        val media=Media("ref","",item.title,MediaKind.MOVIE,providerYear=2027);assertEquals(trailerTitles(media,basic),trailerTitles(media,both))
    }
    @Test fun trailersTellNoneFromNotReached(){
        val scope=kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)
        val providers=listOf(ExtrasProviderDescriptor("a","A",true,true))
        fun state(vararg outcomes:Pair<String,String>)=RemoteTrailers(scope).also{it.accept(ExtrasResult(emptyList(),mapOf(*outcomes)),providers,emptyList(),"nl-NL")}
        assertTrue(state("a" to "ok").answered);assertFalse(state("a" to "failed").answered);assertFalse(state().answered)
        assertNotNull(state("a" to "ok").message);assertNotNull(state("a" to "failed").message)
    }
}
