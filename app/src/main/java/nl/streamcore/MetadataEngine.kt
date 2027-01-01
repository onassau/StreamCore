package nl.streamcore

import android.content.Context
import kotlinx.coroutines.*
import nl.streamcore.ipc.MetadataWire as W

/** Everything one lookup was based on. Its answer is stored only while all of this is still the same. */
internal data class MetadataSubject(val media:Media,val language:String,val choice:ExtensionChoice,val learned:Set<String>,val sources:List<String>,
    val state:CachedMetadata?,val match:RememberedMetadataMatch?,val checks:List<String>,
    /** What the user said that this stream is not. */
    val refused:Set<String> = emptySet()){
    val key=metadataCacheKey(media,language)
    val gate=gateKey(key,choice)
    val query=presentationMetadataQuery(media,language,learned)
    /** Whether a card may be looked up without asking: nothing usable is stored, and the title is clear enough. */
    fun wantsLookup()=state?.complete!=true && (state==null || match!=null) &&
        (match!=null || !requiresTitleReview(media,learned) || allowsAutomaticTextMetadata(media,learned)) &&
        match?.let{!it.trusted(choice) || it.sourceYear!=media.identity().year}!=true
    companion object{fun gateKey(key:String,choice:ExtensionChoice)=key+":"+choice.component.flattenToString()+":"+choice.fingerprint}
}
/** A candidate that was accepted, and why. [poster] fills in when the details come without one. */
internal data class MetadataPick(val candidate:HeadlessCandidate,val origin:String="AUTO_TITLE",val proof:List<PosterFingerprint>?=null,val poster:String?=null)
internal sealed interface MetadataAnswer{
    data class Found(val record:MetadataRecord,val origin:String,val proof:List<PosterFingerprint>?=null):MetadataAnswer
    /** The extension knows no title like this. */
    data object Nothing:MetadataAnswer
    /** There are candidates, but none is certain enough. */
    data class Unsure(val settled:Boolean):MetadataAnswer
}

/** What a failure means for the next request. [again]: the same title at once. [all]: every title waits. [title]: only this one. */
internal data class LookupPause(val again:Boolean=false,val all:Long=0,val title:Long=0,val limited:Boolean=false)
/** One rule for every route. A detail page that somebody opened comes back as soon as the service allows it. */
internal fun lookupPause(e:Exception,detail:Boolean=false):LookupPause{
    val failure=e as? MetadataServiceError
    return when{
        e is TimeoutCancellationException->LookupPause(title=LOOKUP_PAUSE)
        failure?.status==W.EXPIRED->if(detail)LookupPause(title=LOOKUP_PAUSE) else LookupPause(again=true)
        // Says nothing about this title.
        failure?.status==W.BUSY->LookupPause(all=1500L)
        failure?.status==W.RATE_LIMIT->failure.retrySeconds.coerceIn(1L,3600L).times(1000L).let{LookupPause(all=it,limited=true)}
        else->LookupPause(all=30_000L,title=LOOKUP_PAUSE)
    }
}
internal const val LOOKUP_PAUSE=300_000L
private const val MAX_ASKED=4

/** A refreshed record keeps the pictures that the extension left out this time. */
internal fun keepArtwork(fresh:MetadataRecord,known:MetadataRecord?,match:RememberedMetadataMatch):MetadataRecord{
    val old=known?.takeIf{it.externalId==match.externalId && it.provider==match.provider && it.kind==match.kind && (match.year==null || it.year==match.year)} ?: return fresh
    return fresh.copy(posterBase64=fresh.posterBase64 ?: old.posterBase64,
        details=fresh.details?.let{it.copy(backdropBase64=it.backdropBase64 ?: old.details?.backdropBase64)} ?: old.details)
}

/** One conversation with the extension, while it holds the turn. */
internal class MetadataSession(val client:MetadataServiceClient,val trace:String,private val priority:Int,private val gate:PriorityGate,private val ref:(MetadataRecord)->String={""}){
    private val turn=MetadataTurn(gate,priority)
    init{client.rateWait={ms->turn.park{waitForMetadataQuota(priority,ms);phase(tr("Wacht op metadata-mutex"))}}}
    private var settled=true
    var outcome=TraceResult.CANCELLED;private set
    var reason=tr("Geannuleerd of gewijzigd");private set
    fun phase(text:String)=ProcessTrace.phase(trace,text)
    fun done(text:String){outcome=TraceResult.SUCCESS;reason=text}
    fun failed(e:Exception){outcome=TraceResult.FAILED;reason=ProcessTrace.failure(e)}
    internal suspend fun enter()=turn.enter()
    internal fun tryEnter()=turn.tryEnter()
    internal fun leave()=turn.leave()
    /** A human decision is not exclusive work. Rejoin the priority queue only after the decision. */
    suspend fun <T> awaitChoice(block:suspend ()->T):T{
        leave();phase(tr("Wacht op beoordeling"))
        val answer=block()
        phase(tr("Wacht op metadata-mutex"));enter()
        return answer
    }
    /** Network work is complete: do not nest the metadata turn with an independent catalog write gate. */
    suspend fun networkFinished(){releaseAfterCleanup({withContext(NonCancellable+Dispatchers.Main.immediate){client.close()}}){leave()}}
    suspend fun open(){phase(tr("Companion verbinden / status"));client.connect();client.status()}
    suspend fun refresh(match:RememberedMetadataMatch,language:String,known:MetadataRecord?=null)=keepArtwork(client.refresh(match,language),known,match)
    /** A known identity is only refreshed. Otherwise title evidence decides, and [choose] where that is not enough. */
    suspend fun lookup(s:MetadataSubject,choose:suspend (HeadlessSearch,MatchRanking)->MetadataPick?):MetadataAnswer{
        phase(tr("Zoeken of vernieuwen"))
        s.match?.let{return MetadataAnswer.Found(refresh(it,s.language,s.state?.record),it.origin)}
        val (search,first)=searchRankedMetadata(s.query,client::search)
        var left=search.candidates;var ranking=first
        // A candidate does not say who it is until its details are here. The title that the user refused goes before the others are weighed.
        if(s.refused.isNotEmpty() && ranking.choices.size in 2..MAX_ASKED)for(c in ranking.choices)if(ref(client.details(search,c)) in s.refused)left=left.filter{it.handle!=c.handle}
        if(left.size<search.candidates.size)ranking=rankMetadataMatches(s.query,left)
        while(true){
            if(ranking.choices.isEmpty())return MetadataAnswer.Nothing
            val pick=automaticTextMetadataMatch(s.media,s.learned,s.query,ranking)?.let{MetadataPick(it)} ?: choose(search,ranking) ?: return MetadataAnswer.Unsure(settled)
            phase(tr("Details ophalen"))
            val record=client.details(search,pick.candidate)
            if(s.refused.isNotEmpty() && pick.origin!="MANUAL" && ref(record) in s.refused){
                left=left.filter{it.handle!=pick.candidate.handle};ranking=rankMetadataMatches(s.query,left);continue
            }
            return MetadataAnswer.Found(record.copy(posterBase64=record.posterBase64 ?: pick.poster),pick.origin,pick.proof)
        }
    }
    /** The lookup of a card: the title decides, and otherwise the poster when the user allows that. */
    suspend fun lookupCard(context:Context,engine:MetadataEngine,s:MetadataSubject):MetadataAnswer=client.withWorkBudget(120_000L){lookup(s){search,ranking->
        if(ResourcePreferences(context).posterMode()!=PosterMatching.AUTO || !allowsAutomaticVisualMetadata(s.media,s.learned))null
        else byPoster(s,search,ranking,engine.references(s).ifEmpty{
            withContext(Dispatchers.IO){
                val source=Store(context).sources().find{it.id==s.media.source && it.enabled}
                if(source!=null)withTimeoutOrNull(12_000L){PosterEvidence.ensure(context,s.media,source,1)}
            }
            engine.references(s)
        }){engine.withoutPoster(s)}
    }}
    /** Candidate posters against the artwork of the user's own streams. */
    suspend fun byPoster(s:MetadataSubject,search:HeadlessSearch,ranking:MatchRanking,references:List<PosterFingerprint>,noPoster:suspend ()->Boolean={false}):MetadataPick?{
        // Without a poster to compare with, time only helps when the poster can still arrive.
        if(references.isEmpty()){settled=noPoster();return null}
        phase(tr("Kandidaatposters ophalen"))
        val posters=collectCandidatePosters(client,search,ranking.choices)
        settled=posters.complete
        return rankPosterMatches(s.query,ranking.choices,references,posters.images,posters.complete,requireFullPoster=requiresTitleReview(s.media,s.learned))
            .automatic?.let{MetadataPick(it,"AUTO_VISUAL",references)}
    }
}

private suspend fun waitForMetadataQuota(priority:Int,ms:Long){
    delay(ms)
    // A lower level cannot take the newly available request ahead of visible demand.
    while(priority>0 && !PriorityExecution.allowed(priority)){currentCoroutineContext().ensureActive();delay(250)}
}

/**
 * The one way to look up a title. Cards, detail pages, film series and background work differ in when they ask and
 * who may choose; the turn, the connection, the checks before and after, and storing are the same for all of them.
 */
internal class MetadataEngine(private val context:Context,val db:MetadataCacheDb,val catalog:CatalogDb,val crypto:CatalogCrypto){
    val cache=MetadataCache(db,crypto,catalog)
    suspend fun subject(media:Media,language:String,choice:ExtensionChoice,learned:Set<String>,sources:List<String>):MetadataSubject=withContext(Dispatchers.IO){
        val key=metadataCacheKey(media,language)
        val refused=cache.refused(MetadataFilterIdentity.from(media));val checks=RecentMetadataChecks.keys(context,media,choice,language,learned)
        // Without the title that the user refused it is another question.
        MetadataSubject(media,language,choice,learned,sources,cache.readState(key),cache.match(key),if(refused.isEmpty())checks else checks.map{stableId(it,*refused.sorted().toTypedArray())},refused)
    }
    suspend fun recent(s:MetadataSubject)=withContext(Dispatchers.IO){RecentMetadataChecks.recent(db,s.checks)}
    suspend fun checked(s:MetadataSubject)=withContext(Dispatchers.IO){RecentMetadataChecks.completed(db,s.checks)}
    /** The provider has no poster for this stream that can be compared. */
    suspend fun withoutPoster(s:MetadataSubject)=withContext(Dispatchers.IO){
        artworkUrls(s.media,Store(context).sources().find{it.id==s.media.source}).isEmpty() || PosterEvidence.failed(context,crypto,s.media,settled=true)
    }
    /** For work that starts by itself: also what was undecided a while ago waits. */
    suspend fun recentAutomatic(s:MetadataSubject)=withContext(Dispatchers.IO){RecentMetadataChecks.recentAutomatic(db,s.checks)}
    /** Remembers an answer without a match, so that scrolling past it again asks nothing. */
    suspend fun unanswered(s:MetadataSubject,answer:MetadataAnswer)=withContext(Dispatchers.IO){when(answer){
        MetadataAnswer.Nothing->RecentMetadataChecks.completed(db,s.checks)
        is MetadataAnswer.Unsure->RecentMetadataChecks.undecided(db,s.checks,answer.settled)
        is MetadataAnswer.Found->Unit
    }}
    /** Another lookup or a human may have finished while this one waited for its turn. */
    suspend fun unchanged(s:MetadataSubject)=withContext(Dispatchers.IO){cache.readState(s.key)==s.state && cache.match(s.key)==s.match}
    /** The item in the catalog as it is now, or null when it is gone or has become something else. */
    suspend fun row(s:MetadataSubject):VisibleCatalog?=withContext(Dispatchers.IO){current(s)}
    private suspend fun current(s:MetadataSubject)=catalog.catalog().playableRow(s.media.source,s.media.kind.name,s.media.id)
        ?.takeIf{posterLocator(crypto,crypto.media(it))==posterLocator(crypto,s.media)}
    suspend fun references(s:MetadataSubject)=withContext(Dispatchers.IO){confirmedPosterReferences(context,catalog,crypto,s.media,s.sources)}
    /** Stores the answer when nothing it was based on has changed. [row]: the item that [row] gave. [allowed]: the caller's own conditions. */
    suspend fun commit(s:MetadataSubject,found:MetadataAnswer.Found,row:VisibleCatalog?=null,allowed:suspend ()->Boolean={true}):Boolean=withContext(Dispatchers.IO){
        val revision=IdentityPublication.scopedChanges.value
        if(found.proof!=null && confirmedPosterReferences(context,catalog,crypto,s.media,s.sources)!=found.proof)return@withContext false
        val match=RememberedMetadataMatch.from(s.choice,found.record,s.media.identity().year,found.origin)
        cache.save(s.key,found.record,identity=MetadataFilterIdentity.from(s.media),language=s.language,match=match,
            refreshOf=s.state,expectedMatch=s.match,requireUnchanged=true,guard={
                s.choice==ExtensionPreference(context).read() && (row==null || current(s)?.generation==row.generation) &&
                    (found.proof==null || IdentityPublication.scopedChanges.value==revision && ResourcePreferences(context).posterMode()==PosterMatching.AUTO) && allowed()
            }) && cache.match(s.key)==match
    }
    companion object{
        suspend fun open(context:Context):MetadataEngine=withContext(Dispatchers.IO){
            val app=context.applicationContext
            MetadataEngine(app,MetadataCacheDb.get(app),CatalogDb.open(app),Store(app).catalogCrypto())
        }
        private val turnGate=PriorityGate()
        /** Manual requests use the same turn; no caller can acquire the raw gate. */
        suspend fun <T> turn(priority:Int,client:MetadataServiceClient,block:suspend ()->T):T{
            val owner=MetadataTurn(turnGate,priority)
            val previous=client.rateWait
            try{
                owner.enter()
                client.rateWait={ms->owner.park{waitForMetadataQuota(priority,ms)}}
                return block()
            }finally{client.rateWait=previous;owner.leave()}
        }
        fun urgentWaiting()=turnGate.wanted()
        /** All preparation happens before acquisition. Even a cancelled setup cannot strand a turn. */
        suspend fun <T> session(context:Context,choice:ExtensionChoice,task:TraceTask,priority:Int,phase:String=tr("Wacht op metadata-mutex"),skipIfBusy:(()->T)?=null,block:suspend MetadataSession.()->T):T{
            val crypto=withContext(Dispatchers.IO){Store(context).catalogCrypto()}
            val trace=ProcessTrace.begin(task,tr("Wacht op metadata-mutex"))
            val session=MetadataSession(MetadataServiceClient(context,choice,trace),trace,priority,turnGate){r->crypto.externalRef(r.provider,r.kind,r.externalId)}
            try{
                if(skipIfBusy!=null){if(!session.tryEnter())return skipIfBusy()}else session.enter()
                if(phase!=tr("Wacht op metadata-mutex"))session.phase(phase)
                return session.block()
            }
            catch(e:TimeoutCancellationException){session.failed(e);throw e}
            catch(e:CancellationException){throw e}
            catch(e:Exception){session.failed(e);throw e}
            finally{releaseAfterCleanup({withContext(NonCancellable+Dispatchers.Main.immediate){session.client.close()}}){session.leave();ProcessTrace.finish(trace,session.outcome,session.reason)}}
        }
    }
}
