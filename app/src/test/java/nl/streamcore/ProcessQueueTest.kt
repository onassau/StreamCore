package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class ProcessQueueTest{
    @Test fun levelsAndPrioritiesArePresentationOnly(){
        val state=QueueSnapshot(detail=true,visible=3,ahead=50,viewportActive=1,
            buckets=listOf(IdentityQueueCount("MOVIE",0,8),IdentityQueueCount("SERIES",0,4)))
        assertTrue(queueActions(state,0,"MOVIE",1200).isEmpty())
        // The levels of before, now in groups.
        for(level in 1..2)assertEquals(listOf("P0","P1"),queueActions(state,level,"MOVIE",1200).map{it.id})
        assertEquals(listOf("P0","P1","P2","sync"),queueActions(state,3,"MOVIE",1200).map{it.id})
        assertEquals(queueActions(state,5,"MOVIE",1200),queueActions(state,4,"MOVIE",1200))
        for(count in 0..3)assertEquals(count,shownGroups(groupLevel(count)).size)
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
    private fun row(item:String,state:PeerSyncState,updated:Long=NOW,created:Long=NOW)=KnowledgeUnderway("ref-"+item,item,created,"0011223344556677","Tablet",state.name,updated)
    private val ask=WatchOnWire.row(WatchOnWire.ASK,"123e4567-e89b-12d3-a456-426614174000")
    private val answer=WatchOnWire.row(WatchOnWire.ANSWER,"123e4567-e89b-12d3-a456-426614174000")
    private val place=WatchOnWire.row(WatchOnWire.PLACE,"123e4567-e89b-12d3-a456-426614174000")
    private val batch=KnowledgeBatch.id(listOf("a","b"))

    @Test fun workWithOtherDevicesHasItsOwnPlaceInTheBar(){
        val data=QueueSnapshot(detail=true,visible=1,ahead=1,buckets=listOf(IdentityQueueCount("MOVIE",0,2),IdentityQueueCount("SERIES",0,2)),asks=1,shared=4,keeping=2)
        val running=mapOf(PROCESS_ASK to 1,PROCESS_MESH to 1,PROCESS_OFFLINE to 1)
        val all=queueActions(data,5,"MOVIE",3,running=running)
        assertEquals(processOrder,all.map{it.id})
        assertEquals(4,all.first{it.id==PROCESS_MESH}.count)
        assertTrue(listOf(PROCESS_ASK,PROCESS_MESH,PROCESS_OFFLINE).all{id->all.first{it.id==id}.active})
        assertEquals(listOf("P0",PROCESS_ASK,"P1","P2",PROCESS_MESH,PROCESS_SYNC,PROCESS_OFFLINE),queueActions(data,3,"MOVIE",3,running=running).map{it.id})
        assertEquals(listOf("P0",PROCESS_ASK,"P1"),queueActions(data,1,"MOVIE",3,running=running).map{it.id})
        // What comes in here counts too, so a block that works never says zero.
        assertEquals(1,queueActions(QueueSnapshot(),5,"MOVIE",null,running=mapOf(PROCESS_MESH to 1)).single().count)
    }
    @Test fun waitingForADeviceIsNotWorking(){
        val data=QueueSnapshot(asks=1,shared=4,keeping=3)
        val shown=queueActions(data,5,"MOVIE",null)
        assertEquals(listOf(PROCESS_ASK),shown.map{it.id});assertFalse(shown.single().active)
        val after=queueActions(data,5,"MOVIE",null,history=setOf(PROCESS_MESH,PROCESS_OFFLINE))
        assertEquals(listOf(PROCESS_ASK,PROCESS_MESH),after.map{it.id});assertTrue(after.none{it.active})
    }
    @Test fun onlyARealExchangeRuns(){
        val rows=listOf(row(ask,PeerSyncState.WAITING),row(batch,PeerSyncState.ACTIVE),row(place,PeerSyncState.PLANNED),row("film",PeerSyncState.SENT))
        val work=deviceWork(rows,NOW)
        assertEquals(1,work.asks);assertEquals(3,work.shared)
        assertEquals(setOf(batch,"film"),work.running.map{it.item}.toSet())
        assertEquals(listOf(ask),work.waiting.map{it.item})
    }
    @Test fun anExchangeThatFellSilentStopsRunning(){
        assertTrue(deviceWork(listOf(row(batch,PeerSyncState.ACTIVE,NOW-DEVICE_SILENCE)),NOW).running.isEmpty())
        assertEquals(1,deviceWork(listOf(row(batch,PeerSyncState.ACTIVE,NOW-DEVICE_SILENCE+1)),NOW).running.size)
    }
    @Test fun aReplyWaitsForNobodyAndAnOldQuestionIsOver(){
        assertEquals(0,deviceWork(listOf(row(answer,PeerSyncState.WAITING)),NOW).asks)
        assertEquals(1,deviceWork(listOf(row(answer,PeerSyncState.ACTIVE)),NOW).asks)
        assertEquals(0,deviceWork(listOf(row(ask,PeerSyncState.WAITING,created=NOW-WATCH_WAIT-1)),NOW).asks)
    }
    @Test fun anExchangeOnlyHoldsUpWhatRanksBelowIt(){
        val demand=setOf(demandLevel(PROCESS_MESH)!!)
        assertTrue(priorityAllowed(1,emptySet(),demand,true,0));assertTrue(priorityAllowed(2,emptySet(),demand,true,0))
        assertFalse(priorityAllowed(3,emptySet(),demand,false,700_000))
        assertNull(demandLevel(PROCESS_ASK));assertNull(demandLevel(PROCESS_OFFLINE));assertNull(demandLevel(PROCESS_SYNC));assertEquals(3,demandLevel("P3"))
    }
    @Test fun aGroupSaysWhatItDoes(){
        val busy=queueActions(QueueSnapshot(detail=true,buckets=listOf(IdentityQueueCount("MOVIE",0,8))),5,"MOVIE",null)
        assertEquals(GroupState.BUSY,groupState(ProcessGroup.NOW,emptySet(),false,busy))
        assertEquals(GroupState.REST,groupState(ProcessGroup.SOON,emptySet(),false,busy))
        assertEquals(GroupState.WAITING,groupState(ProcessGroup.LATER,emptySet(),false,busy))
        assertEquals(GroupState.PARTLY,groupState(ProcessGroup.LATER,setOf(4),false,busy))
        assertEquals(GroupState.OFF,groupState(ProcessGroup.LATER,setOf(3,4),true,busy))
        assertEquals(GroupState.PAUSED,groupState(ProcessGroup.NOW,setOf(3,4),true,busy))
        // Every level and every block has exactly one group.
        assertEquals((0..4).toList(),ProcessGroup.entries.flatMap{it.levels}.sorted());assertEquals(processOrder,ProcessGroup.entries.flatMap{it.blocks})
    }
    @Test fun aBlockTellsWhoAndHowFar(){
        val one=queueActions(QueueSnapshot(asks=1,askDevice="Tablet",keeping=1,kept=43),5,"MOVIE",null,running=mapOf(PROCESS_OFFLINE to 1)).associate{it.id to it.detail}
        assertEquals(mapOf(PROCESS_ASK to "Tablet",PROCESS_OFFLINE to "43%"),one)
        val more=queueActions(QueueSnapshot(asks=2,keeping=3,kept=43),5,"MOVIE",null,running=mapOf(PROCESS_OFFLINE to 1)).associate{it.id to it.detail}
        assertEquals(mapOf(PROCESS_ASK to "2",PROCESS_OFFLINE to "3 · 43%"),more)
    }
    private companion object{const val NOW=1_800_000_000_000L}
}
