package nl.streamcore

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/** Durable publication lease. Catalog generation and source scope still guard SQL use.
 * Serialize cache mutations and evidence snapshots; no catalog/network work is performed here. */
internal object IdentityPublication{
    private val lock=Mutex()
    private val revision=MutableStateFlow(UUID.randomUUID().toString())
    private var storage:android.content.SharedPreferences?=null
    @Synchronized fun initialize(context:android.content.Context){
        if(storage!=null)return
        val prefs=context.applicationContext.getSharedPreferences("identity_publication",android.content.Context.MODE_PRIVATE)
        val saved=prefs.getString("lease",null)
        if(saved!=null)revision.value=saved
        else if(!prefs.edit().putString("lease",revision.value).commit())return
        storage=prefs
    }
    private fun rotate(){
        val next=UUID.randomUUID().toString()
        storage?.let{check(it.edit().putString("lease",next).commit())}
        revision.value=next
    }
    val session=revision.asStateFlow()
    private val scopedRevision=MutableStateFlow(0L)
    val scopedChanges=scopedRevision.asStateFlow()
    suspend fun <T> read(block:suspend (String)->T):T=lock.withLock{block(revision.value)}
    suspend fun <T> mutate(block:suspend ()->T):T=mutateScoped{invalidateAll->invalidateAll();block()}
    /** Caller invalidates exact affected buckets before mutation, or requests a global fail-closed lease. */
    suspend fun <T> mutateScoped(block:suspend (()->Unit)->T):T=lock.withLock{
        var global=false
        val invalidateAll:()->Unit={if(!global){global=true;rotate()}}
        try{block(invalidateAll)}finally{
            if(global)rotate()
            scopedRevision.value=scopedRevision.value+1L
        }
    }
}
/**
 * The sources that versions are bundled over: every source that is on, also a second account at the same provider. A bundle only
 * counts for exactly this set, so whoever makes or reads one takes it from here, and never from the sources a screen offers as a choice.
 */
internal fun bundleSources(sources:List<Source>):List<String> =sources.filter{it.enabled}.map{it.id}.sorted()
internal fun bundleScope(sources:List<Source>)=identitySourceScope(bundleSources(sources))
internal fun identitySourceScope(sources:List<String>)=stableId("enabled-sources",*sources.distinct().sorted().toTypedArray())
internal fun Media.catalogKey()=presentationKey ?: source+":"+id
