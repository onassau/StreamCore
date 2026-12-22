package nl.streamcore

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.*
import org.junit.Test

class PriorityExecutionTest {
    @Test fun strictHierarchyEvenAcrossCategories(){
        for(higher in 0..3)for(lower in higher+1..4){
            assertFalse(priorityAllowed(lower,emptySet(),setOf(higher),false,600_000))
            assertTrue(priorityAllowed(higher,emptySet(),setOf(lower),false,600_000))
        }
        assertEquals(0,bucketPriority("SERIES",2,"MOVIE"))
        assertEquals(1,bucketPriority("SERIES",1,"MOVIE"))
    }
    @Test fun backgroundRequiresBothConditions(){
        for(p in 3..4){
            assertFalse(priorityAllowed(p,emptySet(),emptySet(),true,900_000))
            assertFalse(priorityAllowed(p,emptySet(),emptySet(),false,599_999))
            assertTrue(priorityAllowed(p,emptySet(),emptySet(),false,600_000))
        }
        assertTrue(priorityAllowed(2,emptySet(),emptySet(),true,0))
    }
    @Test fun pausedQueuesCanBeIsolated(){
        assertFalse(priorityAllowed(0,setOf(0),emptySet(),true,0))
        assertTrue(priorityAllowed(1,setOf(0),setOf(0),true,0))
        assertTrue(priorityAllowed(4,setOf(3),setOf(3),false,600_000))
    }
    @Test fun cancellationDuringCleanupCannotLeakGate()=runBlocking{
        val gate=Mutex(locked=true)
        var finished=false
        try{
            releaseAfterCleanup({throw CancellationException("dispatcher return")}){gate.unlock();finished=true}
            fail("Cancellation must propagate")
        }catch(_:CancellationException){}
        assertTrue(finished)
        assertTrue(gate.tryLock())
        gate.unlock()
    }
}
