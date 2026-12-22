package nl.streamcore

import android.os.Bundle
import nl.streamcore.ipc.MetadataWire as W
import kotlinx.coroutines.flow.MutableStateFlow

/** Optional v2 diagnostic fields; absent fields from older companions mean unknown. */
internal data class MetadataApiSnapshot(val attempts:Long,val remaining:Int?,val lastStatus:Int?,val cooldownSeconds:Long)
internal object MetadataApiTraffic {
    val state=MutableStateFlow<MetadataApiSnapshot?>(null)
    fun accept(choice:ExtensionChoice,b:Bundle){
        val attempts=b.getLong(W.API_ATTEMPTS,-1L)
        val remaining=b.getInt(W.API_REMAINING,-1).takeIf{it>=0}
        val status=b.getInt(W.API_LAST_STATUS,-1).takeIf{it in 100..599}
        val cooldown=b.getLong(W.API_COOLDOWN,0L).coerceIn(0L,3600L)
        state.value=if(attempts>=0)MetadataApiSnapshot(attempts,remaining,status,cooldown) else null
        val retry=if(b.getString("status")=="rate_limit")b.getLong("retrySeconds",60L).coerceIn(1L,3600L) else 0L
        val wait=maxOf(cooldown,retry)
        if(wait>0)DetailLookupGate.suppress(DetailLookupGate.rateKey(choice),wait*1000L)
    }
}
