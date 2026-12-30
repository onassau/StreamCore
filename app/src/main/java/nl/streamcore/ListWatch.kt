package nl.streamcore

import androidx.room.InvalidationTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Whether bundles, or what belongs in a list at all, changed since a list was read. Bundling writes all the time while it works
 * and not at all when it is done; every list used to read its whole catalog again at a fixed interval in both cases. One
 * watcher per database, for every screen. The rows that an import is still bringing in do not count.
 */
internal class ListWatch(private val db:CatalogDb){
    private val count=MutableStateFlow(0L)
    private var watching=false
    private val observer=object:InvalidationTracker.Observer(arrayOf("logical_member","logical_publication","active_catalog",
        "visibility_rules","country_overrides","group_regions","personal_library_entries")){
        override fun onInvalidated(tables:Set<String>){count.update{it+1}}
    }
    /** Take this before the read; a change during the read then counts as later. */
    suspend fun mark():Long=withContext(Dispatchers.IO){
        synchronized(this@ListWatch){if(!watching){db.invalidationTracker.addObserver(observer);watching=true}}
        count.value
    }
    fun after(mark:Long):Flow<Long> =count.filter{it>mark}
    suspend fun awaitAfter(mark:Long){after(mark).first()}
}
