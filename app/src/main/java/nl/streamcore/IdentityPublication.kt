package nl.streamcore

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/** Ephemeral publication lease. Persisted relations are revalidated before SQL use after restart.
 * Serialize cache mutations and evidence snapshots; no catalog/network work is performed here. */
internal object IdentityPublication{
    private val lock=Mutex()
    private val revision=MutableStateFlow(UUID.randomUUID().toString())
    val session=revision.asStateFlow()
    suspend fun <T> read(block:suspend (String)->T):T=lock.withLock{block(revision.value)}
    suspend fun <T> mutate(block:suspend ()->T):T=lock.withLock{
        revision.value=UUID.randomUUID().toString()
        try{block()}finally{revision.value=UUID.randomUUID().toString()}
    }
}
internal fun identitySourceScope(sources:List<String>)=stableId("enabled-sources",*sources.distinct().sorted().toTypedArray())
internal fun Media.catalogKey()=presentationKey ?: source+":"+id
