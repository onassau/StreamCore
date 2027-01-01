package nl.streamcore

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CollectionQueueTest{
    private fun film(ref:String,state:Availability,certain:Boolean=false)=SeriesFilm(ExternalEntry(ref,"MOVIE",ref,ref,2000,null,state),0,null,links=if(certain)listOf(PhysicalCatalogKey("s",ref)) else emptyList())
    private fun series(key:String,vararg films:SeriesFilm)=FilmSeries(key,key,"",0,"","",films.toList())
    private fun possible(ref:String)=film(ref,Availability.POSSIBLE)
    private val all=(1..6).map{series("c$it",possible("f$it"),film("m$it",Availability.MISSING))}
    private fun queue()=CollectionQueue().apply{shown=listOf("c1","c2","c3","c4","c5");look(listOf("c3"))}
    private fun CollectionQueue.keys(list:List<FilmSeries> =all)=jobs(list).map{it.key to it.priority}.toList()

    @Test fun whatIsOnScreenGoesFirstThenBelowThenAboveThenWhatTheFiltersLeaveOut(){
        val q=queue()
        assertEquals(listOf("c3" to 1,"c4" to 2,"c5" to 2,"c1" to 2,"c2" to 2,"c6" to 2),q.keys())
        assertEquals("A film that is not in the catalog has nothing to look up",listOf("f3"),q.next(all)!!.films.map{it.ref})
        // Another page lies over the overview: the order stays, nothing of it is on screen.
        q.visible=emptySet();assertEquals("c4" to 2,q.keys().first())
    }
    @Test fun everyFilmOnceAndAgainWhenItTurnsOutToBeInTheCatalog(){
        val q=queue();assertEquals(6,q.waiting(all))
        q.finished(q.next(all)!!.films);assertEquals("c4",q.next(all)!!.key);assertEquals(5,q.waiting(all))
        val found=all.map{if(it.key=="c3")series("c3",film("f3",Availability.AVAILABLE,true)) else it}
        assertEquals("Its details still have to come","c3" to 1,q.keys(found).first())
        q.finished(q.next(found)!!.films);assertEquals("c4",q.next(found)!!.key)
        // A film in two collections is not asked about twice.
        q.finished(listOf(possible("f4")));assertEquals("c5",q.next(found)!!.key)
    }
    @Test fun onMobileDataItStaysNearTheScreen(){
        val q=queue();q.limit=1
        assertEquals(listOf("c3" to 1,"c4" to 2),q.keys())
        q.finished(all.flatMap{it.films}.filter{it.ref in setOf("f3","f4")})
        assertTrue("Done does not mean further",q.keys().isEmpty());assertEquals("What waits is still counted",4,q.waiting(all))
        q.look(listOf("c4"));assertEquals(listOf("c5" to 2),q.keys())
        assertNull(collectionLimit(lookAheadTitles(charging=false,unmetered=true,saving=false)));assertNull(collectionLimit(lookAheadTitles(charging=true,unmetered=true,saving=true)))
        assertEquals(50,collectionLimit(lookAheadTitles(charging=true,unmetered=false,saving=false)));assertEquals(25,collectionLimit(lookAheadTitles(charging=false,unmetered=true,saving=true)))
    }
    @Test fun scrollingOvertakesWhatIsNoLongerOnScreen(){
        val q=queue();val first=q.next(all)!!
        assertFalse("It is the one on screen",q.overtaken(first,all))
        q.look(listOf("c5"));assertTrue(q.overtaken(first,all))
        q.finished(all[4].films);assertFalse("Nothing on screen waits",q.overtaken(first,all))
    }
    @Test fun workThatIsOvertakenEndsWithoutAResult()=runBlocking{
        assertEquals("done",unless({false}){"done"})
        assertNull(unless({true}){CompletableDeferred<String>().await()})
    }
}
