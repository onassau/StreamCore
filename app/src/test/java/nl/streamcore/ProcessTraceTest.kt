package nl.streamcore

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ProcessTraceTest{
    @org.junit.Test fun terminalOpacityPreservesWaveAndEndpoints(){
        org.junit.Assert.assertEquals(.18f,terminalAlpha(0f,0,false),.001f)
        org.junit.Assert.assertEquals(.37f,terminalAlpha(1f/3f,3,false),.001f)
        org.junit.Assert.assertEquals(.97f,terminalAlpha(1f/3f,0,false),.001f)
        org.junit.Assert.assertEquals(.88f,terminalAlpha(2f/3f,2,false),.001f)
        org.junit.Assert.assertEquals(1f,terminalAlpha(1f,3,false),.001f)
    }
    @org.junit.Test fun terminalFiltersCombinePriorities(){
        val tasks=listOf(TraceTask("a","P0",TraceType.METADATA,"A"),TraceTask("b","P1",TraceType.POSTER,"B"),TraceTask("c","P2",TraceType.MATCHING,"C"))
        val snapshot=TraceSnapshot(history=tasks,plans=mapOf("test" to tasks))
        org.junit.Assert.assertEquals(listOf("a","c"),snapshot.previous(setOf("P0","P2")).map{it.key})
        org.junit.Assert.assertEquals(listOf("a","c"),snapshot.upcoming(setOf("P0","P2")).map{it.key})
    }
    @Test fun plansExcludeActiveAndPreserveSchedulerOrder(){
        val tasks=(1..5).map{TraceTask("task"+it,"P1",TraceType.METADATA,"Film "+it)}
        val snapshot=TraceSnapshot(active=listOf(tasks.first().copy(key="task1#123",result=TraceResult.ACTIVE)),
            plans=mapOf("viewport" to tasks))
        assertEquals(listOf("task2","task3","task4"),snapshot.upcoming("P1").map{it.key})
        assertTrue(snapshot.upcoming("P2").isEmpty())
    }
    @Test fun fixedSlotsSurviveEmptyQueuesAndPrioritisedReplanning(){
        val low=TraceTask("low","P3",TraceType.MATCHING,"Synthetic low")
        val high=TraceTask("high","P0",TraceType.METADATA,"Synthetic high")
        val done=TraceTask("done","P1",TraceType.POSTER,"Synthetic done",TraceResult.SUCCESS)
        val failed=TraceTask("failed","P1",TraceType.POSTER,"Synthetic failed",TraceResult.FAILED)
        val priorities=setOf("P0","P1","P3")
        val empty=terminalSlots(TraceSnapshot(),priorities)
        assertEquals(listOf(null,null,null),empty.upcoming)
        assertEquals(listOf(null,null,null),empty.previous)
        assertTrue(empty.active.isEmpty())
        val full=terminalSlots(TraceSnapshot(active=listOf(low.copy(key="run-low#1",result=TraceResult.ACTIVE),high.copy(key="run-high#2",result=TraceResult.ACTIVE)),
            history=listOf(done,failed),plans=mapOf("queued" to listOf(low,high))),priorities)
        assertEquals(listOf(null,low,high),full.upcoming)
        assertEquals(listOf("run-high#2","run-low#1"),full.active.map{it.key})
        assertEquals(listOf(failed,done,null),full.previous)
        val replanned=terminalSlots(TraceSnapshot(plans=mapOf("queued" to listOf(low))),priorities)
        assertEquals(listOf(null,null,low),replanned.upcoming)
    }
    @Test fun recentEventsAndIndependentExecutionPause()=runBlocking{
        val task=TraceTask("fixture","P4",TraceType.MATCHING,"Synthetic film")
        val id=ProcessTrace.begin(task,"Wacht op mutex")
        ProcessTrace.phase(id,"Vergelijken")
        assertTrue(ProcessTrace.state.value.active.any{it.key==id && it.phase=="Vergelijken"})
        ProcessTrace.pause(true)
        try{
            val waiting=async(start=CoroutineStart.UNDISPATCHED){ProcessTrace.awaitExecution();true}
            assertFalse(waiting.isCompleted)
            ProcessTrace.finish(id,TraceResult.SUCCESS,"Geslaagd")
            assertEquals(TraceResult.SUCCESS,ProcessTrace.state.value.previous("P4").last().result)
            ProcessTrace.pause(false)
            assertTrue(withTimeout(1000L){waiting.await()})
        }finally{ProcessTrace.pause(false)}
    }
    @Test fun languageBadgesPreferConfiguredOrderAndIgnoreUnknownOriginal(){
        assertEquals(listOf("nl","en","cs","es"),orderTrackLanguages(listOf("ES","EN","CS","NL"),listOf("nl","en")))
        assertTrue(sameTrackLanguage("eng","en"))
        assertTrue(sameTrackLanguage("nl-NL","dut"))
        assertFalse(sameTrackLanguage("und",null))
        assertFalse(sameTrackLanguage("en","ko"))
    }
}
