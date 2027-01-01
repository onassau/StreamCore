package nl.streamcore

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import nl.streamcore.ipc.MetadataWire as W

/** Catalog-wide cursor over duplicate-title buckets; queue remains bounded and resumable.
 * Only catalog generations, enabled scope, algorithm, mode and metadata preference reset the cursor. */
internal suspend fun seedCatalogBuckets(context:Context,engine:CatalogEngine,index:ProgressiveIdentityIndex,sources:List<String>,mode:Int){
    val dao=engine.db.identityIndex()
    if(mode!=PosterMatching.AUTO || IdentityBackground.browseLoading || !(PriorityExecution.allowed(3) || PriorityExecution.allowed(4)))return
    val existing=dao.queueCounts()
    val pending=existing.sumOf{it.count}
    val current=IdentityBackground.activeKind
    if(pending>8 || existing.any{(it.priority!=0 || it.kind==current) && PriorityExecution.enabled(bucketPriority(it.kind,it.priority,current))})return
    if(pending>0 && current !in setOf("MOVIE","SERIES"))return
    val prefs=context.getSharedPreferences("logical_catalog",Context.MODE_PRIVATE)
    val metadata=MetadataPreferences(context)
    val extension=if(metadata.automatic())ExtensionPreference(context).read() else null
    val preferred=IdentityBackground.activeKind
    val scope=stableId("canonical-sweep-v2",dao.activeStamp(),identitySourceScope(sources),
        ProgressiveIdentityIndex.ALGORITHM.toString(),mode.toString(),metadata.automatic().toString(),metadata.language(),extension?.component?.flattenToString().orEmpty(),extension?.fingerprint.orEmpty())
    val categories=listOf("MOVIE","SERIES").sortedBy{if(it==preferred)0 else 1}.filter{pending==0 || it==current}
    for(kind in categories){
        if(!PriorityExecution.allowed(bucketPriority(kind,0,current)))continue
        if(IdentityBackground.browseLoading)return
        val same=prefs.getString("sweep_scope_$kind","")==scope
        if(same && prefs.getBoolean("sweep_done_$kind",false))continue
        val title=if(same)prefs.getString("sweep_title_$kind","").orEmpty() else ""
        val batch=dao.categoryBuckets(sources,kind,title,8,metadata.automatic())
        val admitted=batch.filter{!index.recentlyBundled(it,sources) || needsBucketEvidence(context,engine,it,sources)}
        if(admitted.isNotEmpty())dao.putPending(admitted.map{it.copy(queuedAt=System.currentTimeMillis())})
        prefs.edit().putString("sweep_scope_$kind",scope)
            .putString("sweep_title_$kind",batch.lastOrNull()?.identityTitle ?: title).putBoolean("sweep_done_$kind",batch.isEmpty()).apply()
        if(batch.isNotEmpty())return
    }
}

/** Local-only admission check. Cached evidence must not enter the execution queue. */
internal suspend fun needsBucketEvidence(context:Context,engine:CatalogEngine,task:PendingIdentity,sources:List<String>):Boolean{
    if(ResourcePreferences(context).posterMode()!=PosterMatching.AUTO)return false
    val dao=engine.db.identityIndex()
    val allowed=dao.visibleKeys(task.kind,task.identityTitle,sources).toSet()
    val rows=dao.candidates(task.kind,task.identityTitle,sources).filter{PhysicalCatalogKey(it.source,it.id) in allowed}
    if(rows.size !in 1..ProgressiveIdentityIndex.MAX_BUCKET)return false
    val sourceMap=Store(context).sources().associateBy{it.id}
    val prefs=MetadataPreferences(context)
    val choice=if(prefs.automatic())ExtensionPreference(context).read() else null
    val language=prefs.language();val db=MetadataCacheDb.get(context)
    val cache=MetadataCache(db,engine.crypto,engine.db);val learned=TitleRulePreferences(context).read()
    val company=RecentMetadataChecks.company(context,task.kind,task.identityTitle)
    for(row in rows){
        val media=runCatching{engine.crypto.media(row)}.getOrNull() ?: continue
        if(PosterEvidence.read(engine.db,engine.crypto,row)==null && artworkUrls(media,sourceMap[row.source]).isNotEmpty() && !PosterEvidence.failed(context,engine.crypto,media))return true
        if(choice!=null && allowsAutomaticVisualMetadata(media,learned) &&
            cache.match(metadataCacheKey(media,language))==null && cache.readState(metadataCacheKey(media,language))==null &&
            !RecentMetadataChecks.recentAutomatic(db,RecentMetadataChecks.keys(context,media,choice,language,learned,company)))return true
    }
    return false
}

/** Auto mode can acquire original artwork without opening any card. No network under the catalog gate.
 * One bounded title bucket and at most eight original artwork requests per foreground cycle. */
internal suspend fun collectBucketEvidence(context:Context,engine:CatalogEngine,task:PendingIdentity,sources:List<String>):Boolean{
    if(IdentityBackground.browseLoading || IdentityBackground.busy || IdentityBackground.playing || ResourcePreferences(context).posterMode()!=PosterMatching.AUTO)return false
    val dao=engine.db.identityIndex()
    val allowed=dao.visibleKeys(task.kind,task.identityTitle,sources).toSet()
    val rows=dao.candidates(task.kind,task.identityTitle,sources).filter{PhysicalCatalogKey(it.source,it.id) in allowed}
    if(rows.size !in 1..ProgressiveIdentityIndex.MAX_BUCKET)return false
    val sourceMap=Store(context).sources().associateBy{it.id}
    var succeeded=0
    var more=false
    val completed=withTimeoutOrNull(24_000L){
        var attempts=0
        for(row in rows){
            ensureActive()
            if(IdentityBackground.browseLoading || IdentityBackground.busy || IdentityBackground.playing || ResourcePreferences(context).posterMode()!=PosterMatching.AUTO)break
            if(PosterEvidence.read(engine.db,engine.crypto,row)!=null)continue
            val media=runCatching{engine.crypto.media(row)}.getOrNull() ?: continue
            if(artworkUrls(media,sourceMap[row.source]).isEmpty() || PosterEvidence.failed(context,engine.crypto,media))continue
            if(attempts>=8){more=true;break}
            attempts++
            if(PosterEvidence.ensure(context,media,sourceMap[row.source],task.priority))succeeded++
        }
        true
    }
    val retryMetadata=acquireBucketMetadata(context,engine,task,sources,rows)
    return retryMetadata || succeeded>0 && (more || completed==null)
}

/** Re-read raw fingerprints from currently confirmed peers; never use cached metadata artwork as evidence. */
internal suspend fun confirmedPosterReferences(context:Context,db:CatalogDb,crypto:CatalogCrypto,media:Media,sources:List<String>):List<PosterFingerprint>{
    val index=ProgressiveIdentityIndex(db,MetadataCacheDb.get(context),crypto){ResourcePreferences(context).posterMode()}
    val peers=index.candidatesFor(media,sources).filter{it.confidence in setOf(LocalVersionConfidence.CONFIRMED,
        LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.POSTER_CONFIRMED)}.map{it.media}
    return (listOf(media)+peers).distinctBy{it.source to it.id}.take(8).mapNotNull{m->
        val row=db.catalog().playableRow(m.source,m.kind.name,m.id) ?: return@mapNotNull null
        if(posterLocator(crypto,crypto.media(row))!=posterLocator(crypto,m))null else PosterEvidence.read(db,crypto,row)
    }.distinct()
}

/** Search one independent reference per bucket, only when automatic metadata is explicitly enabled.
 * Same bounded generic companion protocol and ranking as the UI; ambiguity never prompts here. */
private suspend fun acquireBucketMetadata(context:Context,engine:CatalogEngine,task:PendingIdentity,
    sources:List<String>,rows:List<VisibleCatalog>):Boolean{
    val prefs=MetadataPreferences(context)
    if(!prefs.automatic() || IdentityBackground.browseLoading || IdentityBackground.busy || IdentityBackground.playing || !PriorityExecution.allowed(ProcessTrace.identityPriority(task,IdentityBackground.activeKind)) || !IdentityBackground.metadataAllowed(context))return false
    val choice=ExtensionPreference(context).read() ?: return false
    val language=prefs.language()
    val db=MetadataCacheDb.get(context)
    val lookups=MetadataEngine(context,db,engine.db,engine.crypto);val cache=lookups.cache
    val learned=TitleRulePreferences(context).read()
    val candidates=rows.mapNotNull{row->runCatching{engine.crypto.media(row)}.getOrNull()?.let{row to it}}
    // Prefer a reference with original visual evidence. Do not query one stream per variant.
    val ranked=mutableListOf<Triple<VisibleCatalog,Media,PosterFingerprint?>>()
    val company=RecentMetadataChecks.company(context,task.kind,task.identityTitle)
    for((row,media) in candidates){
        if(cache.match(metadataCacheKey(media,language))!=null || cache.readState(metadataCacheKey(media,language))!=null)continue
        if(RecentMetadataChecks.recentAutomatic(db,RecentMetadataChecks.keys(context,media,choice,language,learned,company)))continue
        if(allowsAutomaticVisualMetadata(media,learned))ranked+=Triple(row,media,PosterEvidence.read(engine.db,engine.crypto,row))
    }
    // First match the strongest compatible cluster; a divergent poster must not
    // monopolize the whole title bucket. Suppression is per physical candidate.
    fun gateFor(m:Media)=MetadataSubject.gateKey(metadataCacheKey(m,language),choice)
    val available=ranked.filterNot{DetailLookupGate.blocked(gateFor(it.second))}
    val (row,media,_)=available.maxWithOrNull(compareBy<Triple<VisibleCatalog,Media,PosterFingerprint?>>{entry->
        val fp=entry.third
        if(fp==null)0 else ranked.count{other->other.third?.let{PosterMatching.possible(fp,it)}==true &&
            (entry.first.releaseYear==null || other.first.releaseYear==null || entry.first.releaseYear==other.first.releaseYear)}
    }.thenBy{if(it.third!=null)1 else 0}) ?: return false
    val gateKey=gateFor(media)
    val rateKey=DetailLookupGate.rateKey(choice)
    val subject=lookups.subject(media,language,choice,learned,sources)
    if(!subject.query.valid()){DetailLookupGate.suppress(gateKey,LOOKUP_PAUSE);return false}
    if(subject.state!=null || subject.match!=null)return false
    // The open page or list looks up its own titles; this must not take the turn in between.
    if(ProcessQueueState.state.value.let{it.detail || it.visible>0 || it.collectionsVisible>0} || ProcessTrace.executionPaused.value)return false
    val priority=ProcessTrace.identityPriority(task,IdentityBackground.activeKind)
    return try{
        MetadataEngine.session(context,choice,ProcessTrace.media(media,"P"+priority,language),priority,tr("Companion verbinden / status"),skipIfBusy={false}){
            if(lookups.recentAutomatic(subject))return@session false
            val answer=try{client.withWorkBudget(150_000L){
                open()
                lookup(subject){search,ranking->
                    if(ranking.choices.size>W.MAX_PREFETCH)null else byPoster(subject,search,ranking,lookups.references(subject)){lookups.withoutPoster(subject)}
                }.also{found->if(found is MetadataAnswer.Found){
                    networkFinished()
                    phase(tr("Wacht op catalogusmutex / guarded save"))
                    CatalogEngine.gate.withLock{
                        lookups.commit(subject,found,row){
                            prefs.automatic() && IdentityBackground.metadataAllowed(context) && ResourcePreferences(context).posterMode()==PosterMatching.AUTO &&
                                !IdentityBackground.busy && !IdentityBackground.playing && media.source in sources
                        }
                    }
                }}
            }}catch(e:TimeoutCancellationException){failed(e);return@session true}
            done(if(answer is MetadataAnswer.Found)tr("Metadata verwerkt") else tr("Geen zekere match"))
            lookups.unanswered(subject,answer)
            DetailLookupGate.suppress(gateKey,LOOKUP_PAUSE)
            false
        }
    }catch(e:Exception){
        if(e is CancellationException && e !is TimeoutCancellationException)throw e
        val pause=lookupPause(e)
        if(pause.all>1500L)DetailLookupGate.suppress(rateKey,pause.all)
        if(pause.again || pause.limited || pause.title==0L)return true
        DetailLookupGate.suppress(gateKey,pause.title)
        false
    }
}
