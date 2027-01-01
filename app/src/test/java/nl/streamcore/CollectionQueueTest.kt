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
    private fun queue()=CollectionQueue().apply{shown=listOf("c1","c2","c3","c4","c5");look(listOf("c3"));pending=all.flatMap{it.films}.map{it.ref}.toSet()}
    private fun CollectionQueue.keys(list:List<FilmSeries> =all)=jobs(list).map{it.key to it.priority}

    @Test fun visibleBannerMakesItsFilmsP1AndOnlyForwardWindowIsP2(){
        val q=queue()
        assertEquals(listOf("c3" to 1,"c4" to 2,"c5" to 2),q.keys())
        assertEquals(listOf("f3"),q.next(all)!!.films.map{it.ref})
        q.look(emptyList());assertTrue(q.keys().isEmpty())
    }
    @Test fun aNewVisitHasNoWorkUntilCacheSaysSo(){
        val q=CollectionQueue().apply{shown=all.map{it.key};look(listOf("c3"))}
        assertTrue(q.jobs(all).isEmpty())
        q.pending=setOf("f4")
        assertEquals(listOf("c4" to 2),q.keys())
        q.pending=emptySet()
        assertTrue(q.jobs(all).isEmpty())
        q.pending=setOf("f3")
        assertEquals(listOf("c3" to 1),q.keys())
    }
    @Test fun virtualTitlesAreCountedOnceAndAheadIsBoundedByFilms(){
        val q=queue();q.limit=1
        val list=all.map{if(it.key=="c4")series("c4",possible("f3"),possible("f4"),possible("f5")) else it}
        assertEquals(listOf("f3","f4"),q.jobs(list).flatMap{it.films}.map{it.ref})
        assertEquals(listOf("c3" to 1,"c4" to 2),q.keys(list))
    }
    @Test fun scrollingCancelsOldP1AndPromotesNewVisibleTitle(){
        val q=queue();val first=q.next(all)!!
        assertFalse(q.overtaken(first,all))
        q.look(listOf("c5"));assertTrue(q.overtaken(first,all))
        assertEquals("c5" to 1,q.keys().first())
    }
    @Test fun workThatIsOvertakenEndsWithoutAResult()=runBlocking{
        assertEquals("done",unless({false}){"done"})
        assertNull(unless({true}){CompletableDeferred<String>().await()})
    }
}
