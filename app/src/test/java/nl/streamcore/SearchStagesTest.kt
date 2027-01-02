package nl.streamcore

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class SearchStagesTest{
    private fun update(kind:SearchKind,total:Int=1)=SearchUpdate(SearchGroup(kind,Fit.WORD,total,emptyList()))

    @Test fun activeFirstAndSlowSecondaryDoesNotBlockAnother()=runBlocking{
        withTimeout(5_000){
            val active=CompletableDeferred<Unit>();val series=CompletableDeferred<Unit>()
            val started=Channel<SearchKind>(Channel.UNLIMITED);val received=Channel<SearchUpdate>(Channel.UNLIMITED)
            val job=launch{searchStages(SearchKind.MOVIE){kind->flow{
                started.send(kind)
                when(kind){SearchKind.MOVIE->active.await();SearchKind.SERIES->series.await();else->Unit}
                emit(update(kind))
            }}.collect{received.send(it)}}
            assertEquals(SearchKind.MOVIE,started.receive())
            assertTrue(started.tryReceive().isFailure)
            val placeholders=pendingSearch("harbor",SearchKind.MOVIE)
            assertEquals(listOf(SearchKind.MOVIE,SearchKind.SERIES,SearchKind.PERSON),placeholders.groups.map{it.kind})
            assertTrue(placeholders.groups.all{it.total==0 && it.pending})
            active.complete(Unit)
            val first=received.receive();assertEquals(SearchKind.MOVIE,first.group.kind)
            val second=received.receive();assertEquals(SearchKind.PERSON,second.group.kind)
            val partial=placeholders.updated(first).updated(second)
            assertTrue(partial.groups[1].pending);assertEquals(1,partial.groups.first().total)
            series.complete(Unit);assertEquals(SearchKind.SERIES,received.receive().group.kind)
            job.join()
        }
    }

    @Test fun brokenLaneDoesNotEraseOtherGroups()=runBlocking{
        val updates=withTimeout(5_000){searchStages(SearchKind.MOVIE){kind->flow{
            if(kind==SearchKind.MOVIE)throw IllegalStateException("test failure")
            emit(update(kind))
        }}.toList()}
        assertEquals(SearchKind.MOVIE,updates.first().group.kind)
        assertTrue(updates.first().group.failed)
        assertEquals(setOf(SearchKind.SERIES,SearchKind.PERSON),updates.drop(1).map{it.group.kind}.toSet())
    }

    @Test fun leavingQueryCancelsAllLanes()=runBlocking{
        withTimeout(5_000){
            val cancelled=Channel<SearchKind>(Channel.UNLIMITED);val started=Channel<SearchKind>(Channel.UNLIMITED)
            val job=launch{searchStages(SearchKind.SERIES){kind->flow{
                try{emit(update(kind));started.send(kind);awaitCancellation()}finally{cancelled.trySend(kind)}
            }}.collect{}}
            repeat(3){started.receive()}
            job.cancelAndJoin()
            assertEquals(searchOrder(SearchKind.SERIES).toSet(),List(3){cancelled.receive()}.toSet())
        }
    }

    @Test fun titleSelectionCountsPublishedBundlesAndLimitsHits()=runBlocking{
        fun row(id:String,key:String,title:String,count:Int=1)=CatalogRailRow("s","g",id,title,"Films",null,key,count)
        val rows=listOf(row("1","g:canonical:a","Harbor Lights",2),row("2","g:canonical:a","Harbor Lights NL",2))+
            (3..100).map{row("$it","s:$it","Harbor $it")}
        val group=catalogSearchGroup("Harbor",SearchKind.MOVIE,rows)
        assertEquals(99,group.total)
        assertEquals(SearchIndex.LIMIT,group.hits.size)
        assertEquals(group.hits.size,group.hits.map{(it as SearchHit.Title).row.presentationKey}.distinct().size)
    }
}
