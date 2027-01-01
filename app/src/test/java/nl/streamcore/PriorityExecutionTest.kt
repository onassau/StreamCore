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
    @Test fun aStoredFilmOnTheTvEndsTheWaitForQuiet(){
        for(p in 3..4){
            assertTrue("The app may even be open",priorityAllowed(p,emptySet(),emptySet(),true,0,catchUp=true))
            assertFalse("What is on screen still goes first",priorityAllowed(p,emptySet(),setOf(1),false,0,catchUp=true))
            assertFalse("Switched off stays off",priorityAllowed(p,setOf(3,4),emptySet(),false,0,catchUp=true))
        }
    }
    @Test fun whatLeftTheScreenComesAfterWhatIsOnIt(){
        assertEquals(1,bucketPriority("MOVIE",1,"MOVIE"));assertEquals(2,bucketPriority("MOVIE",-1,"MOVIE"));assertEquals(3,bucketPriority("MOVIE",0,"MOVIE"))
        val bar=queueActions(QueueSnapshot(ahead=2,buckets=listOf(IdentityQueueCount("MOVIE",-1,3))),5,"MOVIE",null)
        assertEquals("Shown as ahead",listOf("P2" to 5),bar.map{it.id to it.count})
    }
    @Test fun pausesGrowWhileNothingHappens(){
        assertEquals(listOf(1_000L,1_000L,2_000L,10_000L,10_000L),listOf(0,1,2,10,500).map(::idlePause))
        assertEquals(listOf(3_000L,10_000L,5_000L,10_000L),listOf(true to 0,true to 90,false to 0,false to 90).map{(linked,quiet)->shelfPause(linked,quiet)})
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
    @Test fun cancelledOwnerAlwaysReleasesTurn()=runBlocking{
        val gate=PriorityGate()
        val entered=CompletableDeferred<Unit>()
        val owner=launch{gate.withLock(2){entered.complete(Unit);awaitCancellation()}}
        entered.await()
        val next=async{gate.withLock(1){true}}
        owner.cancelAndJoin()
        assertTrue(withTimeout(2000L){next.await()})
        assertTrue(gate.tryLock());gate.unlock()
    }
    @Test fun visibleCollectionFilmsAreCountedInP1NotP2(){
        val bar=queueActions(QueueSnapshot(collectionsVisible=3,collections=7),5,"MOVIE",null)
        assertEquals(3,bar.single{it.id=="P1"}.count)
        assertEquals(7,bar.single{it.id=="P2"}.count)
    }

    @Test fun quotaWaitRetainsRequestButLetsVisibleWorkTakeTheTurn()=runBlocking{
        val gate=PriorityGate()
        val background=MetadataTurn(gate,2)
        val waiting=CompletableDeferred<Unit>()
        val resume=CompletableDeferred<Unit>()
        val order=mutableListOf<String>()
        val job=launch{
            background.enter()
            try{
                background.park{waiting.complete(Unit);resume.await()}
                order+="ahead resumed"
            }finally{background.leave()}
        }
        waiting.await()
        val visible=MetadataTurn(gate,1)
        visible.enter()
        order+="visible"
        resume.complete(Unit)
        yield()
        assertTrue(gate.wanted().not())
        assertEquals(listOf("visible"),order)
        visible.leave()
        withTimeout(2000L){job.join()}
        assertEquals(listOf("visible","ahead resumed"),order)
        assertTrue(gate.tryLock());gate.unlock()
    }
    @Test fun cancellingAParkedRequestCannotUnlockTheNewOwner()=runBlocking{
        val gate=PriorityGate()
        val owner=MetadataTurn(gate,2)
        val waiting=CompletableDeferred<Unit>()
        val parked=launch{
            owner.enter()
            try{owner.park{waiting.complete(Unit);awaitCancellation()}}
            finally{owner.leave()}
        }
        waiting.await()
        val visible=MetadataTurn(gate,1);visible.enter()
        parked.cancelAndJoin()
        assertFalse(gate.tryLock())
        visible.leave()
        assertTrue(gate.tryLock());gate.unlock()
    }
    @Test fun providerCooldownIsNotEvictedByTitleFailures(){
        var now=1000L
        val cooldowns=ContextualMetadataCooldowns{now}
        cooldowns.suppress("rate:provider-a",10_000)
        repeat(300){cooldowns.suppress("title:$it",300_000)}
        assertEquals(10_000L,cooldowns.remaining("rate:provider-a"))
        assertEquals(0L,cooldowns.remaining("rate:provider-b"))
        assertEquals(0L,cooldowns.remaining("title:unattempted"))
        now+=10_000
        assertEquals(0L,cooldowns.remaining("rate:provider-a"))
        assertTrue(cooldowns.remaining("title:299")>0)
    }
    @Test fun quotaWaitDoesNotConsumeAnActiveWorkBudget(){
        var now=1000L
        val budget=MetadataWorkBudget(120_000L){now}
        now+=20_000
        assertEquals(100_000L,budget.remaining())
        now+=297_000
        budget.creditWait(297_000)
        assertEquals(100_000L,budget.remaining())
        now+=100_001
        assertEquals(0L,budget.remaining())
    }
}
