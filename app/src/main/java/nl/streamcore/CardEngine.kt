package nl.streamcore

import androidx.paging.Pager
import androidx.paging.PagingSource
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Background inputs refresh the current saved-library pager without changing the user request. */
internal data class LibraryPageInputs(val aliases:KeyList,val publicationSession:String)

/** A read-only catalog card. Its versions are eligible physical locators, not new identity or playback instructions.
 * In a search, a published canonical peer can contribute to the count without becoming a matching representative. */
internal data class CatalogCard(val locator:CatalogRailRow,val versions:List<PhysicalCatalogKey>){
    val key get()=locator.presentationKey
}

/** One owner of the lightweight, published catalog-card projection. No second matcher, store or add-on lookup.
 * Readers may choose a representative/ranking or layout, but cannot create membership from title similarity. */
internal class CardEngine(private val db:CatalogDb,private val crypto:()->CatalogCrypto){
    private suspend fun projection(scope:CatalogBrowseScope,session:String,sourceScope:String,bundled:Boolean)=
        if(scope.sources.isEmpty())emptyList() else db.readRailProjection(scope,session,sourceScope,bundled && scope.kind!=MediaKind.TV)

    /** Matching locators, including alternative matching versions for rail membership and search ranking. */
    suspend fun locators(scope:CatalogBrowseScope,session:String,sourceScope:String,bundled:Boolean):List<CatalogRailRow>{
        val rows=projection(scope,session,sourceScope,bundled)
        return withContext(Dispatchers.Default){collapseRailProjection(rows)}
    }

    /** One card per published identity. No credentials or media payloads are read for a list. */
    suspend fun cards(scope:CatalogBrowseScope,session:String,sourceScope:String,bundled:Boolean):List<CatalogCard>{
        val rows=projection(scope,session,sourceScope,bundled)
        return withContext(Dispatchers.Default){publishedCards(rows)}
    }

    /** Same count-free committed-snapshot reader; the ViewModel owns the lifetime of its cache and look-ahead. */
    fun physicalSource(scope:CatalogBrowseScope,navCountry:String?,navCategory:String?,ahead:CatalogAhead):PagingSource<Int,Media>{
        val pages=PhysicalPages(db,scope,navCountry,navCategory)
        return CatalogWindowPagingSource(db,scope.choice.favorites,scope.choice.sort==BrowseSort.MANUAL){offset,limit->
            // One more than the page is asked for, to know whether there is another one.
            pages.read(offset,limit).also{rows->rows.getOrNull(limit-2)?.let{ahead.loaded(pages,it.source+"\n"+it.id,offset+limit-1)}}.map(crypto()::media)
        }
    }
    fun physicalPages(scope:CatalogBrowseScope,navCountry:String?,navCategory:String?,ahead:CatalogAhead):Flow<PagingData<Media>>{
        val sources={physicalSource(scope,navCountry,navCategory,ahead)}
        return Pager(PagingConfig(pageSize=40,initialLoadSize=40,prefetchDistance=10,enablePlaceholders=false,maxSize=160),pagingSourceFactory=sources).flow
    }
    suspend fun physicalAfter(last:Media,count:Int,ahead:CatalogAhead):List<Media> =
        withContext(Dispatchers.IO){ahead.after(last.source+"\n"+last.id,count).map(crypto()::media)}

    /** Guide channels use the same physical catalog card boundary; programmes remain guide data. */
    fun guideChannelPage(scope:CatalogBrowseScope,navCountry:String?,navCategory:String?,start:Long,end:Long):PagingSource<Int,VisibleCatalog> {
        val c=scope.choice;val dao=db.catalog()
        return if(c.sort==BrowseSort.MANUAL)dao.guidePageManual(scope.sources,scope.search,start,end,c.excludedRegions.sorted(),c.group,c.groupRegion,c.favorites,c.sort.query,navCountry,navCategory,scope.after,scope.before,scope.profile.id)
        else dao.guidePage(scope.sources,scope.search,start,end,c.excludedRegions.sorted(),c.group,c.groupRegion,c.favorites,c.sort.query,navCountry,navCategory,scope.after,scope.before,scope.profile.id)
    }
    fun guideChannels(scope:CatalogBrowseScope,navCountry:String?,navCategory:String?,start:Long,end:Long):Flow<PagingData<Media>> =
        Pager(PagingConfig(pageSize=25,prefetchDistance=5,enablePlaceholders=false,maxSize=100)){
            guideChannelPage(scope,navCountry,navCategory,start,end).inPlace()
        }.flow.map{page->page.map{row->withContext(Dispatchers.IO){crypto().media(row)}}}
    fun guideSpans(scope:CatalogBrowseScope,navCountry:String?,navCategory:String?,start:Long,end:Long):Flow<List<GuideSpan>> =scope.choice.let{c->
        db.catalog().guideHitTimes(scope.sources,scope.search,start,end,c.excludedRegions.sorted(),c.group,c.groupRegion,c.favorites,navCountry,navCategory,scope.after,scope.before,scope.profile.id).distinctUntilChanged()
    }

    /** Bounded visible physical candidates, not a match decision or playback authorization. */
    suspend fun titleCandidates(kind:String,sources:Collection<String>,keys:List<String>):List<CatalogCandidateRow> =
        if(sources.isEmpty() || keys.isEmpty())emptyList() else keys.distinct().chunked(400).flatMap{db.collections().candidatesByTitle(kind,sources.take(200),it)}

    /** Page shared saved cards without altering stored references; recovery is always explicitly physical. */
    fun libraryPages(profile:ProfileContext,collection:LibraryCollection,ids:List<String>,kind:String,search:String,recover:Boolean,inputs:StateFlow<LibraryPageInputs>,bundled:Boolean,sourceScope:String):Flow<PagingData<Media>> {
        val config=PagingConfig(pageSize=40,initialLoadSize=40,prefetchDistance=10,enablePlaceholders=false,maxSize=160)
        return if(bundled && !recover){
            keptPager(config,inputs){input->
                db.catalog().groupedLibraryPage(profile.id,collection.name,ids,kind,search,input.publicationSession,sourceScope,searchAliasKeys=input.aliases)
            }.map{page->page.map{row->withContext(Dispatchers.IO){
                crypto().media(row.row).copy(presentationKey=row.presentationKey,variantCount=row.variantCount)
            }}}
        }else keptPager(config,inputs){input->
            db.catalog().libraryPage(profile.id,collection.name,ids,kind,search,recover && profile==ProfileContext.LOCAL,searchAliasKeys=input.aliases)
        }.map{page->page.map{row->withContext(Dispatchers.IO){crypto().media(row).copy(physicalLibraryActions=recover)}}}
    }

    /** Timeline records remain physical in storage; grouping happens before paging and only for proven current cards. */
    fun timelinePages(ids:List<String>,kind:String,start:Long,end:Long,activation:String,action:String,publication:StateFlow<String>,bundled:Boolean,sourceScope:String):Flow<PagingData<TimelineCardRow>>{
        val config=PagingConfig(pageSize=40,prefetchDistance=10,enablePlaceholders=false,maxSize=160)
        return if(bundled)keptPager(config,publication){session->db.timeline().groupedDayPage(ids,kind,start,end,activation,action,session,sourceScope)}
        else keptPager(config,publication){db.timeline().page(ids,kind,start,end,activation,action)}.map{page->page.map{event->
            TimelineCardRow(event,"s:"+stableId(event.source,event.kind,event.id),1)
        }}
    }
    fun timelineCounts(ids:List<String>,kind:String,start:Long,end:Long,activation:String,session:String,bundled:Boolean,sourceScope:String):Flow<List<TimelineCount>> =
        if(bundled)db.timeline().observeGroupedDayCounts(ids,kind,start,end,activation,session,sourceScope) else db.timeline().observeDayCounts(ids,kind,start,end,activation)

    /** A historical event is never playback authorization; current eligibility and historical identity must still agree. */
    suspend fun resolveTimeline(event:TimelineEvent,enabledSources:List<String>):Media? = withContext(Dispatchers.IO){
        if(event.action=="REMOVED" || event.source !in enabledSources)null else db.catalog().shownRow(event.source,event.kind,event.id)?.takeIf{it.identityTitle==event.identityTitle}
            ?.let{runCatching{crypto().media(it)}.getOrNull()}
    }

    /** A recognised external title can open only a current, eligible physical row; no new matching here. */
    suspend fun linkedRow(key:PhysicalCatalogKey,kind:String,enabledSources:Collection<String>):VisibleCatalog? =
        if(key.source in enabledSources)db.catalog().playableRow(key.source,kind,key.id) else null

    suspend fun resolveLinked(kind:String,keys:List<PhysicalCatalogKey>,enabledSources:Collection<String>,prefer:Set<PhysicalCatalogKey> =emptySet()):Media? =
        withContext(Dispatchers.IO){
            val ordered=if(prefer.isEmpty())keys else keys.sortedBy{if(it in prefer)0 else 1}
            for(key in ordered)linkedRow(key,kind,enabledSources)?.let{return@withContext crypto().media(it)}
            null
        }

    suspend fun resolveTimelineParent(media:Media,enabledSources:List<String>):Media? = withContext(Dispatchers.IO){
        if(media.seriesId.isBlank())null else linkedRow(PhysicalCatalogKey(media.source,media.seriesId),"SERIES",enabledSources)
            ?.let{runCatching{crypto().media(it)}.getOrNull()}
    }

    /** Read confirmed movie peers, bounded by the validated watch locators rather than by catalog size. */
    suspend fun movieWatchDisplay(seeds:Map<String,WatchProgress>,scope:LibraryBundleScope):List<MovieWatchCard> = withContext(Dispatchers.IO){
        if(seeds.isEmpty() || scope.sources.isEmpty())return@withContext emptyList()
        val peers=seeds.keys.chunked(200).flatMap{db.catalog().watchMoviePeers(scope.sources,scope.session,scope.sourceScope,it)}.distinct()
        movieWatchCards(seeds,peers)
    }

    /** Resolve only current, visible movie locators. Episodes retain physical history, not movie identities. */
    suspend fun historyBundles(entries:List<WatchProgress>,artwork:Map<String,Media>,sources:List<Source>,session:String):Map<PhysicalCatalogKey,String?> =
        withContext(Dispatchers.IO){
            val enabled=sources.filter{it.enabled}.mapTo(hashSetOf()){it.id}
            val scope=bundleScope(sources)
            entries.associate{entry->
                val media=artwork[watchKey(entry.source,entry.id)]
                val logical=if(entry.kind==MediaKind.MOVIE && media!=null && media.kind==MediaKind.MOVIE && media.source in enabled){
                    // Shown history can resolve through an eligible twin; use that current physical locator,
                    // never a removed source's stale lookup or an episode's parent.
                    val visible=db.catalog().shownRow(media.source,media.kind.name,media.id)
                    if(visible!=null && visible.title==media.title && visible.releaseDate==media.releaseDate)
                        db.identityIndex().confirmedLogicalId(media.source,media.id,media.kind.name,session,scope) else null
                }else null
                PhysicalCatalogKey(entry.source,entry.id) to logical
            }
        }

    /** Restore a retained card with the exact browse/profile predicates, never just a cached provider number. */
    suspend fun resolveRetained(key:PhysicalCatalogKey,scope:CatalogBrowseScope,variants:Int):Media?=try{
        if(key.source !in scope.sources)null else withContext(Dispatchers.IO){
            val dao=db.catalog()
            dao.shownRow(key.source,scope.kind.name,key.id)?.let{crypto().media(it)}?.takeIf{scope.canonicalEligible(dao,it)}?.copy(variantCount=variants)
        }
    }catch(e:CancellationException){throw e}catch(_:Exception){null}

    /** Open a swipe subject only if the physical identity still agrees or an existing external match confirms it. */
    suspend fun resolveSwipe(candidate:SwipeCandidate,enabledSources:Collection<String>,confirmedRows:suspend (String)->List<VisibleCatalog>):Media? =
        withContext(Dispatchers.IO){
            var known:List<VisibleCatalog>?=null
            suspend fun confirmed():List<VisibleCatalog>{
                val ref=candidate.ref ?: return emptyList()
                return known ?: confirmedRows(ref).filter{it.source in enabledSources && it.kind==candidate.kind}.also{known=it}
            }
            val row=candidate.row?.let{linkedRow(it,candidate.kind,enabledSources)}?.takeIf{current->
                val identity=mediaIdentity(candidate.kind,current.title,current.releaseDate)
                crypto().swipeSubject(candidate.kind,identity.key,identity.year)==candidate.subject ||
                    confirmed().any{it.source==current.source && it.id==current.id}
            } ?: confirmed().firstOrNull()
            row?.let{crypto().media(it)}
        }

    /** Revalidate the exact physical row every time it is opened; a presentation key never grants access. */
    suspend fun resolve(row:CatalogRailRow,kind:MediaKind):Media?=try{
        withTimeoutOrNull(8000L){withContext(Dispatchers.IO){
            db.readRailCard(row,kind)?.takeIf{
                it.generation==row.generation && it.title==row.title && it.category==row.category && it.releaseDate==row.releaseDate
            }?.let{physical->crypto().media(physical).copy(presentationKey=row.presentationKey,variantCount=row.variantCount)}
        }}
    }catch(e:CancellationException){throw e}catch(_:Exception){null}
}

/** Same membership/count rules as the locator projection, with one stable representative per card. */
internal fun publishedCards(rows:List<RailProjectionRow>):List<CatalogCard>{
    val matching=collapseRailProjection(rows).distinctBy{it.presentationKey}
    val versions=rows.asSequence().filter{it.matched || it.presentationKey.startsWith("g:canonical:")}
        .groupBy({it.presentationKey},{PhysicalCatalogKey(it.source,it.id)})
    return matching.map{row->CatalogCard(row,versions.getValue(row.presentationKey))}
}


/** A stable card key is independent of which physical progress entry is newest.
 * All entries remain available for version-specific actions; this view never rewrites storage. */
internal data class HistoryCard(val key:String,val entries:List<WatchProgress>)
internal fun historyCards(entries:List<WatchProgress>,bundles:Map<PhysicalCatalogKey,String?>):List<HistoryCard> =
    entries.filterNot{it.deleted}.groupBy{entry->
        val logical=bundles[PhysicalCatalogKey(entry.source,entry.id)].takeIf{entry.kind==MediaKind.MOVIE}
        logical?.let{"movie:"+it} ?: "physical:"+entry.kind.name+":"+watchKey(entry.source,entry.id)
    }.map{(key,versions)->HistoryCard(key,versions)}

/** Read-only badge and relative progress; never supplies a resume position for a different stream. */
internal data class MovieWatchCard(val peer:WatchMoviePeer,val seen:Boolean,val fraction:Float?)
internal data class MovieWatchSnapshot(val scope:LibraryBundleScope,val cards:Map<PhysicalCatalogKey,MovieWatchCard>)
internal fun movieWatchCards(seeds:Map<String,WatchProgress>,peers:List<WatchMoviePeer>):List<MovieWatchCard>{
    val byGroup=peers.mapNotNull{peer->seeds[watchFilterToken(peer.source,peer.id,peer.generation)]?.takeIf{it.kind==MediaKind.MOVIE && !it.deleted}?.let{peer.logicalId to it}}
        .groupBy({it.first},{it.second})
    return peers.distinct().mapNotNull{peer->byGroup[peer.logicalId]?.let{entries->
        val newest=entries.maxWithOrNull(compareBy<WatchProgress>{it.lastPlayed}.thenBy{it.revision}.thenBy{it.source}.thenBy{it.id})!!
        val seen=latestSeenDecision(entries)?.seen ?: entries.any{it.seen}
        MovieWatchCard(peer,seen,newest.fraction())
    }}
}

/** An explicit unseen decision must override even a physically seen peer in the watched filter. */
internal fun movieSeenFilterTokens(seeds:Map<String,WatchProgress>,cards:List<MovieWatchCard>):Set<String>{
    val grouped=cards.associateBy{watchFilterToken(it.peer.source,it.peer.id,it.peer.generation)}
    return seeds.filterValues{it.seen && !it.deleted}.keys.filterNot{it in grouped}.toSet()+grouped.filterValues{it.seen}.keys
}
