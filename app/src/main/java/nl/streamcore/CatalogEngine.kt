package nl.streamcore

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import java.util.UUID

/** A bounded producer/consumer pipeline. Only a small batch is resident at any time. */
class CatalogEngine(context:Context,private val metrics:ImportMetrics?=null) {
    val db=CatalogDb.open(context)
    val dao=db.catalog()
    private val store=Store(context)
    private val timelinePrefs=TimelinePreferences(context)
    val crypto by lazy { store.catalogCrypto() }
    internal val cards by lazy{CardEngine(db){crypto}}
    private val accounts=AccountCatalog(context,db){crypto}
    /** Every stream once, whichever accounts are on. Call while holding gate. */
    suspend fun alignAccounts(sources:List<Source> =store.sources()):Boolean{
        // The second round only writes down that everything is in line.
        return accounts.align(sources) && (accounts.align(sources) || true)
    }
    private val provider=Provider()
    companion object {
        val gate=Mutex()
        const val BATCH=512
        val kinds=MediaKind.entries.map{it.name}
        const val EPG="EPG"
    }

    private suspend fun <T> providerCall(block:()->T):T=coroutineScope {
        val cancellation=launch(start=CoroutineStart.UNDISPATCHED){
            try{awaitCancellation()}finally{provider.cancelRequests()}
        }
        try{runInterruptible(Dispatchers.IO){block()}}finally{cancellation.cancel()}
    }

    private fun <T> records(produce:((T)->Unit)->Unit):Flow<T> = channelFlow {
        metrics.measure(tr("Provider/producer (incl. backpressure)")){providerCall{produce { item -> trySendBlocking(item).getOrThrow() }}}
    }.buffer(256).flowOn(Dispatchers.IO)

    private suspend fun status(source:String,kind:String,count:Int,phase:String,message:String="") =
        dao.progress(ImportProgress(source,kind,count,phase,message))

    private suspend fun insertMedia(from:Source,gen:String,flow:Flow<Media>,kinds:List<String>,report:Boolean=true,portion:Boolean=false,stopEarly:Boolean=false) {
        val source=from.id
        val earlier=earlierAccounts(store.sources(),source)
        val limiter=if(portion)PortionMediaLimiter(kinds.associateWith{dao.activeIds(source,it).toMutableSet()}) else null
        val integrity=if(MediaKind.MOVIE.name in kinds && report)MovieImportIntegrity() else null
        fun movieKey(m:Media)=movieImportKey(m){values->crypto.identityToken(*values)}
        if(portion && integrity!=null){
            metrics.measure(tr("Bestaande film-URL's controleren")){
                var after:String?=null
                while(true){
                    currentCoroutineContext().ensureActive()
                    val rows=dao.movieIntegrityPage(source,after)
                    if(rows.isEmpty())break
                    for(row in rows)integrity.seed(movieKey(crypto.media(row)))
                    after=rows.last().id
                }
            }
        }
        fun admit(m:Media):Boolean {
            require(m.source==source && m.kind.name in kinds)
            val key=if(integrity!=null && m.kind==MediaKind.MOVIE)movieKey(m) else null
            if(key!=null && !integrity!!.isNew(key))return false
            if(limiter!=null && !limiter.accept(m))return false
            if(key!=null)integrity!!.admitted(key)
            return true
        }
        val cadence=ImportProgressCadence()
        val order=HashMap<String,Long>()
        if(portion)for(kind in kinds)order[kind]=dao.nextProviderOrder(source,kind)
        val touched=HashSet<String>()
        suspend fun write(batch:List<CatalogRow>) {
            val show=report && cadence.due(android.os.SystemClock.elapsedRealtime())
            metrics.measure(tr("Media-batchtransacties")){
                db.withTransaction {
                    metrics.measure(tr("Media-insert")){dao.insert(batch)}
                    batch.forEach{touched+=it.kind}
                    if(show){
                        for(kind in touched){
                            val count=metrics.measure(tr("Voortgangstelling")){dao.stagedCount(source,gen,kind)}
                            status(source,kind,count,"running")
                        }
                        touched.clear()
                    }
                }
            }
        }
        val incoming=if(portion && stopEarly)flow.filter{admit(it)}.take(SyncSelection.PORTION_SIZE) else flow
        incoming.transform { m ->
            currentCoroutineContext().ensureActive()
            require(m.source==source && m.kind.name in kinds)
            val position=order.getOrDefault(m.kind.name,0L)
            order[m.kind.name]=position+1
            if(stopEarly || admit(m))emit(if(report)m.copy(providerOrder=position) else m)
        }.inBatches(BATCH,prepare={rows->metrics.measure(tr("Normalisatie en versleuteling")){rows.map{crypto.row(it,gen,streamKey(it.kind,it.url,it.seriesId,from))}}},write={rows->write(if(earlier.isEmpty())rows else rows.markCopies(gen,earlier))})
        integrity?.let{metrics?.movieIntegrity(it)}
    }
    /** What an earlier account at this provider has goes in as a copy at once, so it is never shown twice. */
    private suspend fun List<CatalogRow>.markCopies(gen:String,earlier:List<String>):List<CatalogRow>{
        val known=groupBy{it.kind}.flatMap{(kind,rows)->rows.mapNotNull{it.streamKey?.takeIf(String::isNotEmpty)}.distinct().chunked(400).flatMap{dao.knownKeys(kind,earlier,it).map{key->kind to key}}}.toSet()
        return if(known.isEmpty())this else map{if((it.kind to it.streamKey.orEmpty()) in known)it.copy(generation=gen+COPY_LABEL) else it}
    }
    private suspend fun insertProgrammes(source:String,gen:String,flow:Flow<Programme>,report:Boolean=true,portion:Boolean=false) {
        val seen=if(portion)dao.activeGuideIds(source).toHashSet() else null
        var added=0
        val cadence=ImportProgressCadence()
        suspend fun write(batch:List<ProgrammeRow>) {
            metrics.measure(tr("EPG-batchtransacties")){db.withTransaction {
                dao.insertGuide(batch)
                if(report && cadence.due(android.os.SystemClock.elapsedRealtime())) status(source,EPG,metrics.measure(tr("EPG-voortgangstelling")){dao.stagedGuideCount(source,gen)},"running")
            }}
        }
        flow.transform { p ->
            currentCoroutineContext().ensureActive()
            if(seen!=null){
                if(added>=SyncSelection.PORTION_SIZE || !seen.add(stableId(source,p.channel,p.start.toString(),p.end.toString(),p.title)))return@transform
                added++
            }
            emit(p)
        }.inBatches(BATCH,prepare={rows->metrics.measure(tr("EPG-versleuteling")){rows.map{crypto.guide(source,gen,it)}}},write=::write)
    }
    private suspend fun activate(source:String,gen:String,kinds:List<String>,recordNew:Boolean=true,portion:Boolean=false) {
        val counts=linkedMapOf<String,Int>()
        metrics.measure(tr("Activatie media")){db.withTransaction {
            val at=System.currentTimeMillis()
            for(kind in kinds) {
                if(portion)dao.retainActive(source,gen,kind)
                val count=metrics.measure(tr("Eindtelling")){dao.stagedCount(source,gen,kind)}
                if(recordNew){
                    if(timelinePrefs.recording())metrics.measure(tr("Time Machine delta")){publishTimeline(db.timeline(),source,kind,gen,at,portion,count)}
                    else if(!portion)db.timeline().cursor(TimelineCursor(source,kind,at))
                }
                metrics.measure("Record seen"){dao.recordSeen(source,gen,kind,if(recordNew)at else null)}
                val identity=db.identityIndex()
                val oldStamp=identity.activeStamp()
                val hasPublications=identity.publicationCount()>0
                if(hasPublications && kind in setOf("MOVIE","SERIES")){
                    identity.invalidateChangedPublications(source,kind,identity.activeGeneration(source,kind).orEmpty(),gen)
                }
                dao.activate(ActiveCatalog(source,kind,gen,(gen+COPY_LABEL).takeIf{dao.stagedRows(source,it,kind)>0}))
                if(hasPublications)identity.rebindUnchangedPublications(oldStamp,identity.activeStamp())
                status(source,kind,count,"done")
                metrics.measure(tr("Oude generatie opruimen")){dao.prune(source,kind,gen)}
                counts[kind]=count
            }
            if(recordNew)pruneTimeline(db.timeline(),at,timelinePrefs.days())
        }}
        if(recordNew)counts.forEach{(kind,count)->metrics?.committed(kind,count)}
    }
    private suspend fun activateGuide(source:String,gen:String,portion:Boolean=false,recordNew:Boolean=true) {
        val count=metrics.measure(tr("Activatie EPG")){db.withTransaction {
            if(portion)dao.retainActiveGuide(source,gen)
            val count=dao.stagedGuideCount(source,gen)
            dao.activateGuide(ActiveGuide(source,gen))
            if(recordNew && !portion)db.timeline().cursor(TimelineCursor(source,EPG,System.currentTimeMillis()))
            status(source,EPG,count,"done")
            dao.pruneGuide(source,gen)
            count
        }}
        metrics?.committed(EPG,count)
    }
    private suspend fun discard(source:String,gen:String,kinds:List<String>,phase:String,message:String,guide:Boolean=false) {
        withContext(NonCancellable) {
            db.withTransaction {
                if(guide) {
                    val count=dao.stagedGuideCount(source,gen)
                    dao.discardGuide(source,gen)
                    status(source,EPG,count,phase,message)
                } else {
                    for(kind in kinds) status(source,kind,dao.stagedCount(source,gen,kind),phase,message)
                    dao.discard(source,gen)
                }
            }
        }
    }
    // Call while holding gate. Legacy chunks remain until a durable migration marker exists.
    suspend fun migrate(source:Source) {
        if(dao.migrated(source.id)) return
        val gen=UUID.randomUUID().toString()
        dao.purgeAbandoned(source.id); dao.purgeAbandonedGuide(source.id)
        try {
            // Visit legacy data twice to keep media and EPG streaming independently.
            insertMedia(source,gen,records { emit -> store.visitLegacy(source.id,emit,{}) },kinds,false)
            insertProgrammes(source.id,gen,records { emit -> store.visitLegacy(source.id,{},emit) },false)
            store.saveMetadata(source.id,store.metadata(source.id))
            db.withTransaction {
                activate(source.id,gen,kinds,recordNew=false)
                activateGuide(source.id,gen,recordNew=false)
                dao.migrated(MigratedSource(source.id))
            }
            store.remove(source.id)
        } catch(e:Exception) {
            withContext(NonCancellable) { dao.discard(source.id,gen); dao.discardGuide(source.id,gen) }
            throw e
        }
    }
    suspend fun clear(source:String) {
        db.withTransaction {
            db.identityIndex().deleteSourceMembers(source);db.identityIndex().deleteSourceReviews(source);db.identityIndex().deleteSourcePosters(source)
            dao.deleteCatalog(source); dao.deleteActive(source); dao.deleteSeen(source); dao.deleteVisibility(source); dao.deleteCountryOverrides(source); dao.deleteManualOrder(source); dao.deleteRegions(source)
            dao.deleteGuide(source); dao.deleteActiveGuide(source)
            dao.deleteProgress(source)
            db.timeline().deleteSourceEvents(source);db.timeline().deleteSourceCommits(source);db.timeline().deleteSourceCursor(source)
            db.identityIndex().pruneMissingMembers();db.identityIndex().pruneEmptyBuckets();db.identityIndex().pruneEmptyQueue()
            // Prevent deleted legacy catalog from being resurrected.
            dao.migrated(MigratedSource(source))
        }
        store.remove(source); store.removeMetadata(source)
    }
    suspend fun refreshAccount(s:Source) {
        val old=store.metadata(s.id)
        try { store.saveMetadata(s.id,old.copy(account=providerCall{provider.account(s)})) }
        catch(e:CancellationException) { throw e }
        catch(e:Exception) { currentCoroutineContext().ensureActive(); store.saveMetadata(s.id,old.copy(warning=syncError(tr("Accountstatus"),e))) }
    }
    suspend fun sync(s:Source,guideOnly:Boolean):Boolean=sync(s,SyncSelection.legacy(guideOnly))
    suspend fun sync(s:Source,selection:SyncSelection):Boolean {
        metrics.measure(tr("Migratie en voorbereiding")){migrate(s)
        dao.interrupt(s.id); dao.purgeAbandoned(s.id); dao.purgeAbandonedGuide(s.id)}
        if(selection.mediaKinds.isEmpty()) return guide(s,selection.portion)
        dao.forgetFailure(s.id)
        val selectedKinds=selection.catalogKinds
        store.saveMetadata(s.id,store.metadata(s.id).copy(synced=System.currentTimeMillis()))
        status(s.id,"ACCOUNT",0,"running")
        metrics.measure(tr("Accountstatus")){refreshAccount(s)}
        status(s.id,"ACCOUNT",0,"done")
        val old=store.metadata(s.id)
        val x=xtream(s)
        val warnings=ArrayList<String>()
        var channels=false
        var guideUrl=s.epg.ifBlank{x?.epg() ?: old.guideUrl}
        val path=validateUrl(s.url,s.allowHttp).path.orEmpty().lowercase()
        val direct=s.kind==SourceKind.DIRECT || (s.kind==SourceKind.AUTO && x==null && path.substringAfterLast('.') in setOf("ts","mp4","mkv","mpd","aac","mp3"))
        suspend fun import(group:List<String>,produce:suspend (String)->Unit):Boolean {
            val gen=UUID.randomUUID().toString()
            for(kind in group) status(s.id,kind,0,"running")
            return try {
                metrics.measure(tr("Inlezen ")+group.first()){produce(gen)}
                currentCoroutineContext().ensureActive()
                activate(s.id,gen,group,portion=selection.portion)
                if(MediaKind.TV.name in group)channels=true
                true
            } catch(e:CancellationException) {
                discard(s.id,gen,group,"cancelled",tr("Geannuleerd"))
                throw e
            } catch(e:Exception) {
                if(!currentCoroutineContext().isActive){discard(s.id,gen,group,"cancelled",tr("Geannuleerd"));currentCoroutineContext().ensureActive()}
                val message=syncError(group.joinToString("/"),e)
                warnings+=message
                discard(s.id,gen,group,"failed",message)
                false
            }
        }
        suspend fun playlist():Boolean=import(selectedKinds) { gen ->
            var result:Playlist?=null
            insertMedia(s,gen,records { emit -> result=provider.streamPlaylist(s,emit) }.filter{it.kind.name in selectedKinds},selectedKinds,portion=selection.portion)
            val parsed=checkNotNull(result)
            if(parsed.isHls) {
                dao.discard(s.id,gen)
                insertMedia(s,gen,parsed.media.asFlow().filter{it.kind.name in selectedKinds},selectedKinds,portion=selection.portion)
            }
            if(s.epg.isBlank()) guideUrl=parsed.epgUrl ?: guideUrl
        }
        if(direct) {
            import(selectedKinds) { gen ->
                val m=Media(stableId(s.id,s.url),s.id,s.name,if(path.substringAfterLast('.') in setOf("mp4","mkv")) MediaKind.MOVIE else MediaKind.TV,s.url,hls=path.endsWith(".m3u8"))
                insertMedia(s,gen,flowOf(m).filter{it.kind.name in selectedKinds},selectedKinds,portion=selection.portion)
            }
        } else if(x!=null && s.kind!=SourceKind.M3U) {
            var successes=0
            val formats=old.account?.formats.orEmpty()
            val format=if("ts" !in formats && "m3u8" in formats) "m3u8" else "ts"
            for(kind in selection.mediaKinds) {
                val group=if(kind==MediaKind.SERIES) listOf(kind.name,MediaKind.EPISODE.name) else listOf(kind.name)
                if(import(group) { gen -> insertMedia(s,gen,records { emit -> provider.streamCatalog(x,s,kind,format,emit) },group,portion=selection.portion,stopEarly=selection.portion) }) successes++
            }
            if(successes==0 && path.endsWith("get.php")) { if(playlist()) warnings.clear() }
        } else playlist()
        store.saveMetadata(s.id,old.copy(synced=System.currentTimeMillis(),guideUrl=guideUrl,warning=warnings.joinToString(" · ").ifBlank{null}))
        val guideOk=if(selection.epg)guide(s,selection.portion) else true
        // New channels without their guide say nothing. A failure keeps the old guide and does not undo the channels.
        if(guideFollows(selection,channels,timelinePrefs.guideAfterTv(s.id)) && (guideUrl.isNotBlank() || xtream(s)!=null) && dao.channelIds(s.id).isNotEmpty())guide(s)
        return warnings.isEmpty() && guideOk
    }
    private suspend fun guide(s:Source,portion:Boolean=false):Boolean {
        val old=store.metadata(s.id)
        val guide=s.epg.ifBlank{old.guideUrl.ifBlank{xtream(s)?.epg().orEmpty()}}
        val ids=dao.channelIds(s.id).toHashSet()
        if(guide.isBlank() || ids.isEmpty()) {
            status(s.id,EPG,0,"failed",tr("Geen EPG-URL of passende zender-ID's"))
            return false
        }
        val gen=UUID.randomUUID().toString()
        status(s.id,EPG,0,"running")
        return try {
            insertProgrammes(s.id,gen,records { emit -> provider.streamGuide(s,guide,ids,emit) },portion=portion)
            currentCoroutineContext().ensureActive()
            if(!portion && dao.stagedGuideCount(s.id,gen)==0) throw GuideImportException(tr("Geen passende EPG-programma’s; vorige gids behouden"))
            activateGuide(s.id,gen,portion)
            store.saveMetadata(s.id,old.copy(guideUrl=guide))
            true
        } catch(e:CancellationException) {
            discard(s.id,gen,emptyList(),"cancelled",tr("Geannuleerd"),true); throw e
        } catch(e:Exception) {
            if(!currentCoroutineContext().isActive){discard(s.id,gen,emptyList(),"cancelled",tr("Geannuleerd"),true);currentCoroutineContext().ensureActive()}
            discard(s.id,gen,emptyList(),"failed",syncError("EPG",e),true); false
        }
    }
}
