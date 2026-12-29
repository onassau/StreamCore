package nl.streamcore

import androidx.work.*
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

/** A daily synchronization that waited for Wi-Fi counted as running, and stopped metadata and bundling for hours. */
class WaitingSyncTest{
    private fun work(state:WorkInfo.State,network:NetworkType=NetworkType.CONNECTED,charging:Boolean=false)=WorkInfo(UUID.randomUUID(),state,setOf(CatalogWorker.TAG),
        constraints=Constraints.Builder().setRequiredNetworkType(network).setRequiresCharging(charging).build())
    @Test fun onlyARunningSynchronizationHoldsUpTheRest(){
        assertFalse(emptyList<WorkInfo>().synchronizing())
        assertFalse(listOf(work(WorkInfo.State.ENQUEUED,NetworkType.UNMETERED)).synchronizing())
        assertFalse(listOf(work(WorkInfo.State.BLOCKED),work(WorkInfo.State.SUCCEEDED)).synchronizing())
        assertTrue(listOf(work(WorkInfo.State.ENQUEUED,NetworkType.UNMETERED),work(WorkInfo.State.RUNNING)).synchronizing())
    }
    @Test fun aRequestByHandReplacesOnlyWhatWaitsForItsMoment(){
        assertTrue(work(WorkInfo.State.ENQUEUED,NetworkType.UNMETERED).waitsForMoment())
        assertTrue(work(WorkInfo.State.ENQUEUED,charging=true).waitsForMoment())
        // Asked for by hand, and only without a connection: a second tap must not drop the first request.
        assertFalse(work(WorkInfo.State.ENQUEUED).waitsForMoment())
        assertFalse(work(WorkInfo.State.RUNNING,NetworkType.UNMETERED).waitsForMoment())
        assertFalse(work(WorkInfo.State.CANCELLED,NetworkType.UNMETERED).waitsForMoment())
    }
    @Test fun theQueueSaysWhatItWaitsFor(){
        val texts=listOf(work(WorkInfo.State.ENQUEUED,NetworkType.UNMETERED),work(WorkInfo.State.ENQUEUED,NetworkType.UNMETERED,true),
            work(WorkInfo.State.ENQUEUED,charging=true),work(WorkInfo.State.ENQUEUED),work(WorkInfo.State.ENQUEUED,NetworkType.NOT_REQUIRED)).map{it.waitingFor()}
        assertEquals(5,texts.toSet().size)
    }
}
