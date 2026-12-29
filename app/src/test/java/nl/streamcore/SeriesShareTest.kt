package nl.streamcore

import nl.streamcore.ipc.ExternalListItem
import org.junit.Assert.*
import org.junit.Test

class SeriesShareTest{
    private val a="00000000000000aa";private val b="00000000000000bb"
    private fun state(at:Long=1_000,device:String=a)=SharedSeries("f.saga",at,device,"Tablet",
        listOf(ExternalListItem("fixture.movie","4","MOVIE","Film 4",null,2004,"2004-01-01")),listOf(SharedFilm("fixture.movie","2")),listOf(SharedFilm("fixture.movie","4"),SharedFilm("fixture.movie","1")))
    @Test fun theWholeStateTravels(){
        val s=state();assertEquals(s,SharedSeries.decode(s.encode()));assertFalse(s.empty)
        val back=SharedSeries("f.saga",2_000,a,"Tablet");assertEquals(back,SharedSeries.decode(back.encode()));assertTrue("Put back as it was",back.empty)
    }
    @Test fun everyDeviceChoosesTheSameWinner(){
        assertTrue(state().newerThan(null));assertTrue(state(2_000).newerThan(state()));assertFalse(state().newerThan(state(2_000)));assertFalse("The same message twice",state().newerThan(state()))
        assertTrue("The same moment",state(device=b).newerThan(state()));assertFalse(state().newerThan(state(device=b)))
    }
    @Test fun oneSeriesHasOneBundle(){
        val row=SeriesShareWire.row("f.saga");assertEquals(SeriesShareWire.ref("f.saga"),SeriesShareWire.parse(row));assertEquals(row,SeriesShareWire.row("f.saga"));assertNotEquals(row,SeriesShareWire.row("f.other"))
        assertTrue(Parcel.known(row));assertNull(WatchOnWire.parse(row));assertNull(SeriesShareWire.parse("series-edit:x"));assertNull(SeriesShareWire.parse("film-1"))
    }
    @Test fun whatDoesNotFitIsRefused(){
        fun refused(change:(String)->String){val text=change(String(state().encode()));assertNotEquals(text,String(state().encode()));assertTrue(text,runCatching{SharedSeries.decode(text.toByteArray())}.isFailure)}
        refused{it.replace("\"v\":1","\"v\":2")};refused{it.replace("\"at\":1000","\"at\":0")};refused{it.replace("f.saga"," ")};refused{it.replace(a,"nobody")};refused{it.replace("MOVIE","SERIES")}
        assertTrue(runCatching{SharedFilm.parse("fixture.movie")}.isFailure);assertTrue(runCatching{SharedFilm.parse("a/b/c")}.isFailure)
        assertTrue(runCatching{SharedSeries.decode(state().copy(order=List(SharedSeries.MAX_FILMS+1){SharedFilm("n","$it")}).encode())}.isFailure)
    }
    @Test fun aQuestionIsAskedOnlyOnce(){
        val book=mapOf("f.saga" to SharedEntry(state(),false,"key"))
        assertNotNull(SeriesShare.offer(book,null,"key"));assertNull("Shares already",SeriesShare.offer(book,true,"key"));assertNull("Said no",SeriesShare.offer(book,false,"key"));assertNull(SeriesShare.offer(book,null,"other"));assertNull(SeriesShare.offer(null,null,"key"))
        assertNull("Put back",SeriesShare.offer(mapOf("f.saga" to SharedEntry(state().copy(added=emptyList(),removed=emptyList(),order=emptyList()),false,"key")),null,"key"))
    }
}
