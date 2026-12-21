package nl.streamcore

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ProcessTraceTest{
    @Test fun plansExcludeActiveAndPreserveSchedulerOrder(){
        val tasks=(1..5).map{TraceTask("task"+it,"P1",TraceType.METADATA,"Film "+it)}
        val snapshot=TraceSnapshot(active=listOf(tasks.first().copy(key="task1#123",result=TraceResult.ACTIVE)),
            plans=mapOf("viewport" to tasks))
        assertEquals(listOf("task2","task3","task4"),snapshot.upcoming("P1").map{it.key})
        assertTrue(snapshot.upcoming("P2").isEmpty())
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
