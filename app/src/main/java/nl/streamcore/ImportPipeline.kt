package nl.streamcore

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** One core stays free for the screen, and a phone with many cores gains nothing from more: the database takes the batches one by one. */
internal val importWorkers=(Runtime.getRuntime().availableProcessors()-1).coerceIn(1,4)

/**
 * Prepares batches of [size] at the same time as the next ones arrive and the earlier ones are written, but always writes in the
 * order of arrival. At most [workers]+2 batches exist at once, so a slow database slows the download down instead of filling the memory.
 * Returns when everything is written. A failure anywhere, or a cancellation, stops all three and comes out as it was thrown.
 */
internal suspend fun <T,R> Flow<T>.inBatches(size:Int,workers:Int=importWorkers,prepare:(List<T>)->R,write:suspend (R)->Unit)=coroutineScope{
    val prepared=Channel<Deferred<R>>(workers)
    val writer=launch{for(batch in prepared)write(batch.await())}
    var batch=ArrayList<T>(size)
    suspend fun send(){val full=batch;batch=ArrayList(size);prepared.send(async(Dispatchers.Default){prepare(full)})}
    collect{batch.add(it);if(batch.size>=size)send()}
    if(batch.isNotEmpty())send()
    prepared.close();writer.join()
}
