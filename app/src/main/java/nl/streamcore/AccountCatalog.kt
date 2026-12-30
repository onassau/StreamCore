package nl.streamcore

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.yield

/*
 * One provider, one stream, however many accounts give access to it. Which stream a row is, is worked out once, when the row is
 * read: see streamKey. Of the accounts at one provider the first one in the list of sources shows a stream; the same stream of
 * a later account is stored next to it as a copy (active_catalog.copies). No view of the catalog reads copies, so every
 * screen, count, bundle, guide and background task sees each stream once. The player finds the other accounts through the key.
 */
internal const val COPY_LABEL="|copy"
/** The sources per provider, in the order of the list. A source without a recognisable provider stands alone. */
internal fun providerGroups(sources:List<Source>):List<List<Source>> =sources.groupBy{providerHost(it) ?: ("source:"+it.id)}.values.toList()
/** The accounts that go before this one at the same provider. */
internal fun earlierAccounts(sources:List<Source>,source:String):List<String> =providerGroups(sources.filter{it.enabled})
    .firstOrNull{g->g.any{it.id==source}}.orEmpty().takeWhile{it.id!=source}.map{it.id}
/** What two accounts are called together, where they are one choice. */
internal fun List<Source>.accountNames()=joinToString(" + "){it.name}
/** Every source with the other accounts at its provider; an unknown or empty choice is every source. */
internal fun sourceChoice(sources:List<Source>,chosen:String):List<Source> =
    if(chosen.isBlank())sources else providerGroups(sources).firstOrNull{g->g.any{it.id==chosen}} ?: sources

/** Brings the copies in line with the sources that are on now. Call while holding the gate. True when something changed. */
internal class AccountCatalog(context:Context,private val db:CatalogDb,private val crypto:()->CatalogCrypto){
    private val prefs=context.applicationContext.getSharedPreferences("account_catalog",Context.MODE_PRIVATE)
    private val dao=db.catalog()

    suspend fun align(all:List<Source>):Boolean{
        val enabled=all.filter{it.enabled}
        val groups=providerGroups(enabled)
        val active=dao.activeCatalogs().associateBy{it.source to it.kind}
        val state=stableId("accounts-v1",*groups.flatMap{g->g.map{s->"${g.first().id}/${s.id}/"+CatalogEngine.kinds.joinToString{k->active[s.id to k]?.let{it.generation+":"+it.revision}.orEmpty()}}}.toTypedArray(),
            *all.filterNot{it.enabled}.map{it.id}.toTypedArray())
        if(prefs.getString("state",null)==state)return false
        fillKeys(providerGroups(all).filter{it.size>1}.flatten())
        var changed=false
        for(group in groups)for((index,s) in group.withIndex())for(kind in CatalogEngine.kinds){
            currentCoroutineContext().ensureActive()
            if(settle(s.id,kind,group.take(index).map{it.id}))changed=true
        }
        // Favorites and the watchlist follow the row that is shown.
        val on=enabled.map{it.id}
        db.withTransaction{dao.libraryToShown(on);dao.dropCopiedLibrary(on)}
        if(!changed)prefs.edit().putString("state",state).apply()
        return changed
    }
    /** Rows from before v0.9.3 build 160 have no key yet. Read once, along the table, without waking every open list per step. */
    private suspend fun fillKeys(sources:List<Source>){
        val sql=db.openHelper.writableDatabase
        for(s in sources){
            var last=0L
            while(true){
                currentCoroutineContext().ensureActive()
                val found=ArrayList<Pair<Long,String>>(500)
                sql.query("SELECT rowid,id,kind,seriesId,sealed FROM catalog WHERE rowid>? AND +source=? AND streamKey IS NULL ORDER BY rowid LIMIT 500",arrayOf<Any>(last,s.id)).use{c->
                    while(c.moveToNext()){
                        val kind=c.getString(2)
                        val key=runCatching{
                            val url=if(kind==MediaKind.SERIES.name)"" else crypto().url(s.id,c.getString(1),c.getBlob(4))
                            crypto().streamToken(streamKey(MediaKind.valueOf(kind),url,c.getString(3),s))
                        }.getOrDefault("")
                        found+=c.getLong(0) to key;last=c.getLong(0)
                    }
                }
                if(found.isEmpty())break
                sql.beginTransaction()
                try{
                    sql.compileStatement("UPDATE catalog SET streamKey=? WHERE rowid=?").use{u->for((row,key) in found){u.bindString(1,key);u.bindLong(2,row);u.executeUpdateDelete()}}
                    sql.setTransactionSuccessful()
                }finally{sql.endTransaction()}
                yield()
            }
        }
    }
    /** Shown and copied rows each carry one label. Whichever way moves fewer rows is taken, so switching an account off is quick. */
    private suspend fun settle(source:String,kind:String,earlier:List<String>):Boolean=db.withTransaction{
        val now=dao.activeCatalog(source,kind) ?: return@withTransaction false
        val copies=now.copies ?: (now.generation+COPY_LABEL)
        val hide=dao.known(source,kind,now.generation,earlier);val stay=dao.known(source,kind,copies,earlier)
        val shown=dao.stagedRows(source,now.generation,kind);val copied=dao.stagedRows(source,copies,kind)
        val show=copied-stay
        if(hide==0 && show==0)return@withTransaction false
        val identity=db.identityIndex()
        val old=identity.activeStamp()
        if(show>0 && kind in setOf("MOVIE","SERIES"))identity.unpublishReturning(source,kind,copies,earlier)
        val moving="moving:"+java.util.UUID.randomUUID()
        val next=if(hide+show<=(shown-hide)+stay){
            dao.moveKnown(source,kind,now.generation,moving,earlier)
            dao.moveUnknown(source,kind,copies,now.generation,earlier)
            dao.relabel(source,kind,moving,copies)
            now.copy(copies=copies)
        }else{
            dao.moveUnknown(source,kind,now.generation,moving,earlier)
            dao.moveKnown(source,kind,copies,now.generation,earlier)
            dao.relabel(source,kind,moving,copies)
            now.copy(generation=copies,copies=now.generation)
        }
        dao.activate(next.copy(revision=now.revision+1))
        identity.rebindUnchangedPublications(old,identity.activeStamp())
        true
    }
}

/** What this device itself does on an account. A provider can go on counting a closed connection for a minute or two. */
internal object OwnConnections{
    private const val LINGER=120_000L
    private val last=java.util.concurrent.ConcurrentHashMap<String,Long>()
    fun used(source:String,at:Long=android.os.SystemClock.elapsedRealtime()){last[source]=at}
    fun recent(source:String,at:Long=android.os.SystemClock.elapsedRealtime())=last[source]?.let{at-it in 0L until LINGER}==true
    fun forget()=last.clear()
}
