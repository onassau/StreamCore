package nl.streamcore

import kotlinx.coroutines.*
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
    @Test fun theOpenPageGoesBeforeWorkThatWaitedLonger()=runBlocking{
        val gate=PriorityGate();val order=mutableListOf<String>()
        assertTrue(gate.tryLock());assertFalse(gate.tryLock())
        val jobs=listOf(3 to "background",1 to "list 1",1 to "list 2",0 to "details").map{(level,name)->launch{gate.withLock(level){order+=name;yield()}}}
        yield()
        assertTrue(gate.wanted())
        gate.unlock();jobs.joinAll()
        assertEquals(listOf("details","list 1","list 2","background"),order)
        assertFalse(gate.wanted());assertTrue(gate.tryLock())
    }
    @Test fun aCancelledTurnPassesOn()=runBlocking{
        val gate=PriorityGate();gate.tryLock()
        val gone=launch{gate.withLock(0){fail("Cancelled")}}
        val waiting=launch{gate.lock(3)}
        yield()
        assertTrue(gate.wanted())
        // The turn is handed over and taken back before the coroutine runs.
        gate.unlock();gone.cancel()
        withTimeout(2_000){waiting.join()}
        assertFalse(gate.tryLock())
        gate.unlock();assertTrue(gate.tryLock())
    }
}
