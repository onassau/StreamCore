package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class ProcessQueueTest{
    @Test fun levelsAndPrioritiesArePresentationOnly(){
        val state=QueueSnapshot(detail=true,visible=3,ahead=50,viewportActive=1,
            buckets=listOf(IdentityQueueCount("MOVIE",0,8),IdentityQueueCount("SERIES",0,4)))
        assertTrue(queueActions(state,0,"MOVIE",1200).isEmpty())
        assertEquals(listOf("P0"),queueActions(state,1,"MOVIE",1200).map{it.id})
        assertEquals(listOf("P0","P1"),queueActions(state,2,"MOVIE",1200).map{it.id})
        assertEquals(listOf("P0","P1","P2"),queueActions(state,3,"MOVIE",1200).map{it.id})
        assertEquals(listOf("P0","P1","P2","P3"),queueActions(state,4,"MOVIE",1200).map{it.id})
        val all=queueActions(state,5,"MOVIE",1200)
        assertEquals(listOf("P0","P1","P2","sync","P3","P4"),all.map{it.id})
        assertEquals(50,all.first{it.id=="P2"}.count)
        assertEquals(8,all.first{it.id=="P3"}.count)
        assertEquals(4,queueActions(state,5,"SERIES",null).first{it.id=="P3"}.count)
        assertEquals("P1",queueActions(state.copy(detail=false),2,"MOVIE",null).first().id)
        assertTrue(queueActions(QueueSnapshot(),3,"MOVIE",null).isEmpty())
    }
    @Test fun configurationShowsZeroLevelsWithoutInventingTasks(){
        val all=queueActions(QueueSnapshot(),5,"MOVIE",null,preview=true)
        assertEquals(listOf("P0","P1","P2","P3","P4"),all.map{it.id})
        assertTrue(all.all{it.count==0 && !it.active})
        assertEquals(listOf("P0","P1"),queueActions(QueueSnapshot(),2,"MOVIE",null,preview=true).map{it.id})
    }
}
