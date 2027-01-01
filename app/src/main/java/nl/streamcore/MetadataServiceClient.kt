package nl.streamcore

import android.content.*
import android.content.pm.PackageManager
import android.os.*
import nl.streamcore.ipc.*
import nl.streamcore.ipc.ExtrasWire as X
import nl.streamcore.ipc.ListsWire as L
import nl.streamcore.ipc.MetadataWire as W
import nl.streamcore.ipc.PeopleWire as P
import nl.streamcore.ipc.RatingsWire as R
import nl.streamcore.ipc.SubtitlesWire as T
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.delay
import org.json.JSONArray
import java.util.UUID

internal data class ExtensionChoice(val component:ComponentName,val fingerprint:String,val label:String){
    fun trusted(context:Context)=SigningIdentity.fingerprint(context,component.packageName)==fingerprint &&
        discoverMetadataServices(context).any{it.component==component && it.fingerprint==fingerprint}
}
internal fun discoverMetadataServices(context:Context):List<ExtensionChoice>{
    return context.packageManager.queryIntentServices(Intent(W.SERVICE),0).mapNotNull{info->
        val s=info.serviceInfo ?: return@mapNotNull null
        // The query already leaves out disabled components. ServiceInfo.enabled is only the manifest default.
        if(!s.exported || s.packageName==context.packageName)return@mapNotNull null
        val fingerprint=SigningIdentity.fingerprint(context,s.packageName) ?: return@mapNotNull null
        val uid=SigningIdentity.uid(context,s.packageName) ?: return@mapNotNull null
        if(!SigningIdentity.ownsUid(context,s.packageName,uid))return@mapNotNull null
        ExtensionChoice(ComponentName(s.packageName,s.name),fingerprint,info.loadLabel(context.packageManager).toString().take(100))
    }.distinctBy{it.component}.sortedBy{it.label}
}
internal class ExtensionPreference(private val context:Context){
    private val prefs=context.getSharedPreferences("metadata_extension",Context.MODE_PRIVATE)
    fun read():ExtensionChoice?{
        val component=ComponentName.unflattenFromString(prefs.getString("component",null) ?: return null) ?: return null
        val pin=prefs.getString("fingerprint",null) ?: return null
        return discoverMetadataServices(context).firstOrNull{it.component==component && it.fingerprint==pin}
    }
    fun hasSelection()=prefs.contains("component")
    fun choose(choice:ExtensionChoice):Boolean=(choice.trusted(context) &&
        prefs.edit().putString("component",choice.component.flattenToString()).putString("fingerprint",choice.fingerprint).commit()).also{if(it)MetadataPreferences.connectionChanged()}
    fun clear(){prefs.edit().clear().apply();MetadataPreferences.connectionChanged()}
}
internal fun extensionSetupIntent(context:Context,choice:ExtensionChoice):Intent?{
    if(!choice.trusted(context))return null
    val intent=Intent(W.SETUP).setPackage(choice.component.packageName)
    val activities=context.packageManager.queryIntentActivities(intent,PackageManager.MATCH_DEFAULT_ONLY)
        .filter{it.activityInfo.exported && it.activityInfo.packageName==choice.component.packageName}
    val a=activities.singleOrNull()?.activityInfo ?: return null
    return AddonExtras.put(context,intent.setComponent(ComponentName(a.packageName,a.name)))
}
internal data class HeadlessCandidate(val handle:String,val title:String,val kind:String,val year:Int?,
    val originalTitle:String?,val overview:String,val rating:Double?,val votes:Int?)
internal data class HeadlessSearch(val session:String,val candidates:List<HeadlessCandidate>)
internal class MetadataServiceError(val status:String,val retrySeconds:Long=0):Exception(status)
internal fun parseHeadlessSearch(data:Bundle,kind:String):HeadlessSearch{
    val session=data.getString("session")
    require(W.validId(session))
    val raw=data.getString("candidates") ?: error("Missing candidates")
    require(raw.length<=W.MAX_CANDIDATE_JSON)
    val list=JSONArray(raw)
    require(list.length()<=W.MAX_CANDIDATES)
    val candidates=(0 until list.length()).map{i->
        val j=list.getJSONObject(i)
        val handle=j.getString("handle");require(W.validId(handle))
        val title=j.getString("title");require(title.isNotBlank() && title.length<=200)
        require(j.getString("kind")==kind)
        val year=if(j.isNull("year"))null else j.getInt("year").also{require(it in 1800..2199)}
        val original=if(j.isNull("originalTitle"))null else j.getString("originalTitle").also{require(it.isNotBlank() && it.length<=200)}
        val overview=j.getString("overview");require(overview.length<=240)
        val rating=if(j.isNull("rating"))null else j.getDouble("rating").also{require(it.isFinite() && it in 0.0..10.0)}
        val votes=if(j.isNull("votes"))null else j.getInt("votes").also{require(it>=0)}
        HeadlessCandidate(handle,title,kind,year,original,overview,rating,votes)
    }
    require(candidates.distinctBy{it.handle}.size==candidates.size)
    return HeadlessSearch(requireNotNull(session),candidates)
}

/** A lookup that made way still has to end in the extension; 20 seconds covers its longest request. */
private const val BUSY_LOOKUP=80
/** The well-known series, a mark per series, and whether the extension also tells the own collection of a film in one of them. */
internal data class SeriesOverview(val refs:List<ExternalSeriesRef>,val marks:Map<String,String>,val own:Boolean)
/** A single interactive session. All client state is confined to the main dispatcher. */
internal class MetadataServiceClient(context:Context,private val choice:ExtensionChoice,private var traceId:String?=null):AutoCloseable{
    private val context=context.applicationContext
    private val connectionReady=CompletableDeferred<Messenger>()
    private var bound=false
    private var closed=false
    private var remote:Messenger?=null
    private var expectedUid=-1
    private data class Pending(val id:String,val op:Int,val result:CompletableDeferred<Bundle>)
    private var pending:Pending?=null
    private var posterSession:HeadlessSearch?=null
    private var posterReceiver:((String,ByteArray)->Unit)?=null
    private var capabilities=emptySet<String>()
    private val searches=RepeatableSearches(::search)
    private val replies=Messenger(object:Handler(Looper.getMainLooper()){
        override fun handleMessage(msg:Message){
            if(closed || msg.sendingUid!=expectedUid)return
            if(msg.what==W.POSTER_EVENT){
                runCatching{
                    val data=msg.data
                    val session=posterSession ?: return
                    val handle=data.getString("handle") ?: return
                    if(data.getInt("version")!=W.VERSION || data.getString("session")!=session.session ||
                        session.candidates.none{it.handle==handle})return
                    val bytes=data.getByteArray("poster") ?: return
                    if(bytes.size in 1..W.MAX_IMAGE)posterReceiver?.invoke(handle,bytes)
                }
                return
            }
            if(msg.what!=W.RESPONSE)return
            val p=pending ?: return
            try{
                val data=msg.data
                if(data.getString("id")!=p.id || data.getInt("operation")!=p.op)return
                if(data.getInt("version",-1)!=W.VERSION){p.result.completeExceptionally(MetadataServiceError(W.INCOMPATIBLE));return}
                p.result.complete(data)
            }catch(_:Exception){p.result.completeExceptionally(MetadataServiceError(W.INVALID))}
        }
    })
    private val connection=object:ServiceConnection{
        override fun onServiceConnected(name:ComponentName,binder:IBinder){
            if(closed)return
            if(name!=choice.component || !choice.trusted(context)){disconnected();return}
            remote=Messenger(binder)
            connectionReady.complete(requireNotNull(remote))
        }
        override fun onServiceDisconnected(name:ComponentName){disconnected()}
        override fun onBindingDied(name:ComponentName){disconnected()}
        override fun onNullBinding(name:ComponentName){disconnected()}
    }
    private fun disconnected(){
        remote=null
        val error=MetadataServiceError(W.FAILED)
        connectionReady.completeExceptionally(error)
        pending?.result?.completeExceptionally(error)
    }
    suspend fun connect()=withContext(Dispatchers.Main.immediate){
        check(!closed && !bound)
        if(!choice.trusted(context))throw MetadataServiceError(W.UNPAIRED)
        expectedUid=SigningIdentity.uid(context,choice.component.packageName) ?: throw MetadataServiceError(W.FAILED)
        bound=context.bindService(Intent(W.SERVICE).setComponent(choice.component),connection,Context.BIND_AUTO_CREATE)
        if(!bound)throw MetadataServiceError(W.FAILED)
        try{withTimeout(5000L){connectionReady.await()};Unit}
        catch(e:Exception){close();throw e}
    }
    private fun send(op:Int,data:Bundle){
        val m=remote ?: throw MetadataServiceError(W.FAILED)
        m.send(Message.obtain(null,op).apply{this.data=data;replyTo=replies})
    }
    fun trace(id:String){traceId=id}
    /** Set only by the central engine for a request holding its turn; direct list clients just delay. */
    internal var rateWait:suspend (Long)->Unit={delay(it)}
    private val workBudgets=mutableListOf<MetadataWorkBudget>()
    suspend fun <T> withWorkBudget(ms:Long,block:suspend ()->T):T{
        val budget=MetadataWorkBudget(ms,SystemClock::elapsedRealtime)
        workBudgets+=budget
        return try{block()}finally{workBudgets.remove(budget)}
    }
    fun workRemaining()=workBudgets.minOfOrNull{it.remaining()} ?: Long.MAX_VALUE
    private suspend fun waitForQuota(ms:Long){
        val at=SystemClock.elapsedRealtime()
        try{rateWait(ms)}finally{
            // The same lookup resumes. A deliberate provider wait never spends the active network budget.
            val waited=SystemClock.elapsedRealtime()-at
            workBudgets.forEach{it.creditWait(waited)}
        }
    }
    private suspend fun call(op:Int,fields:Bundle=Bundle(),timeout:Long=25000L):Bundle{
        val metered=op in setOf(W.SEARCH,W.DETAILS,W.REFRESH)
        val quotaAware=metered || op in setOf(W.STATUS,W.ARTWORK,W.PREFETCH)
        var busyRetries=0
        var busySince:Long?=null
        var rateResponse=false
        while(true){
            if(quotaAware && (op!=W.STATUS || rateResponse)){
                MetadataRateControl.await(context,choice,traceId,metered,::workRemaining,::waitForQuota)
                if(DetailLookupGate.blocked(DetailLookupGate.rateKey(choice)))continue
            }
            val budget=minOf(timeout,workRemaining())
            try{return withTimeout(budget){callOnce(op,fields,budget)}}
            catch(e:MetadataServiceError){
                if(e.status==W.RATE_LIMIT && quotaAware){
                    val wait=e.retrySeconds.coerceIn(1L,3600L)
                    DetailLookupGate.suppress(DetailLookupGate.rateKey(choice),wait*1000)
                    // No failure event, no title cooldown and no movement to the back of the queue.
                    busyRetries=0;busySince=null;rateResponse=true
                }else if(e.status==W.BUSY && busyRetries++<(if(metered || op==W.STATUS || op in T.STATUS..T.FETCH)BUSY_LOOKUP else 8) &&
                    (metered || op==W.STATUS || op in listOps || op==X.SEARCH || op==X.OPEN)){
                    val now=SystemClock.elapsedRealtime()
                    val at=busySince ?: now.also{busySince=it}
                    if(now-at>=20_000L)throw e
                    delay(250)
                }else throw e
            }
        }
    }
    private suspend fun callOnce(op:Int,fields:Bundle,timeout:Long):Bundle=withContext(Dispatchers.Main.immediate){
        check(!closed && pending==null)
        if(!choice.trusted(context))throw MetadataServiceError(W.UNPAIRED)
        val id=UUID.randomUUID().toString()
        val p=Pending(id,op,CompletableDeferred())
        pending=p
        traceId?.let{ProcessTrace.phase(it,when(op){W.STATUS->tr("Companion status");W.SEARCH->tr("Companion zoeken");W.ARTWORK->tr("Companion poster ophalen");W.DETAILS->tr("Companion details ophalen");W.REFRESH->tr("Companion vernieuwen");in T.STATUS..T.FETCH->tr("Ondertitels ophalen");in listOps->tr("Lijst ophalen");else->tr("Companion IPC")})}
        try{
            send(op,Bundle(fields).apply{putInt("version",W.VERSION);putString("id",id);putInt(W.API_INTERVAL,MetadataPreferences(context).manualInterval());if(op in listOps)putString("appLanguage",AppLanguage.code)})
            val result=withTimeout(timeout){p.result.await()}
            if(op !in extrasOps){MetadataApiTraffic.accept(choice,result);MetadataRateControl.observed(context,result.getInt(W.API_INTERVAL,0),result.getString("status")==W.RATE_LIMIT,op in setOf(W.SEARCH,W.DETAILS,W.REFRESH) && result.getString("status") in setOf(W.OK,W.RATE_LIMIT))}
            val status=result.getString("status") ?: W.INVALID
            if(status!=W.OK)throw MetadataServiceError(status,result.getLong("retrySeconds").coerceIn(0,3600))
            result
        }catch(e:Exception){
            if(op==W.ARTWORK && (e !is kotlinx.coroutines.CancellationException || e is kotlinx.coroutines.TimeoutCancellationException))traceId?.let{ProcessTrace.artworkFailure(it,e)}
            throw e
        }finally{
            if(!p.result.isCompleted)runCatching{
                send(if(op in extrasOps)X.RELEASE else if(op in listOps)L.CANCEL else W.CANCEL,Bundle().apply{putInt("version",W.VERSION);putString("id",UUID.randomUUID().toString());putString("target",id)})
            }
            pending=null
        }
    }
    private val extrasOps=setOf(W.EXTRAS_STATUS,X.SEARCH,X.OPEN,X.RELEASE)
    private var extrasUsed=false
    private var extrasStreaming=false
    suspend fun extrasProviders():List<nl.streamcore.ipc.ExtrasProviderDescriptor>{
        val response=call(W.EXTRAS_STATUS,Bundle().apply{putString(X.FEATURES,X.FEATURE_LINK)},timeout=5000L)
        require(response.getString("extrasVersion")=="1")
        extrasStreaming=X.FEATURE_STREAM in response.getString(X.FEATURES).orEmpty().split(",")
        return nl.streamcore.ipc.ExtrasProviderCodec.decode(requireNotNull(response.getString("providers")))
    }
    /** [externalId] only for the extension that issued it. The first request can fetch a source list. [links]: also videos that open in another app. */
    suspend fun extrasSearch(titles:List<String>,kind:String,year:Int?,language:String,externalId:String?,links:Boolean=false):nl.streamcore.ipc.ExtrasResult{
        if(!extrasStreaming)throw MetadataServiceError(W.INCOMPATIBLE)
        extrasUsed=true
        val response=call(X.SEARCH,Bundle().apply{
            putStringArrayList("titles",ArrayList(titles.take(X.MAX_TITLES)));putString("kind",kind);putInt("year",year ?: 0)
            putString("language",language);externalId?.let{putString("externalId",it)};if(links)putString(X.FEATURES,X.FEATURE_LINK)
        },timeout=120_000L)
        return nl.streamcore.ipc.ExtrasResultCodec.decode(requireNotNull(response.getString("result"))).also{require(links || it.videos.none{v->v.external})}
    }
    /** A stream is accepted only from the pinned package itself; valid until this client closes. */
    suspend fun extrasOpen(ref:String):TrailerStream{
        require(W.validId(ref) && extrasUsed)
        val response=call(X.OPEN,Bundle().apply{putString("ref",ref)},timeout=60_000L)
        val uri=android.net.Uri.parse(requireNotNull(response.getString("uri")))
        val mime=response.getString("mime")
        require(uri.scheme=="content" && uri.toString().length<=512 && mime in setOf("video/mp4","application/x-mpegURL"))
        val owner=context.packageManager.resolveContentProvider(requireNotNull(uri.authority),0)?.packageName
        if(owner!=choice.component.packageName || !choice.trusted(context))throw MetadataServiceError(W.UNPAIRED)
        return TrailerStream(uri,mime=="application/x-mpegURL")
    }
    /** An opaque handover of the extension itself. Core can start it, but does not know what it opens. */
    suspend fun extrasLink(ref:String):android.app.PendingIntent{
        require(W.validId(ref) && extrasUsed)
        val response=call(X.OPEN,Bundle().apply{putString("ref",ref)},timeout=60_000L)
        @Suppress("DEPRECATION") val link=requireNotNull(response.getParcelable<android.app.PendingIntent>(X.LINK))
        if(link.creatorPackage!=choice.component.packageName || !choice.trusted(context))throw MetadataServiceError(W.UNPAIRED)
        require(Build.VERSION.SDK_INT<31 || link.isActivity && link.isImmutable)
        return link
    }
    private val listOps=L.STATUS..T.FETCH
    /** Every reference goes back only to the extension that issued it; the answer is data, never an address to open. */
    suspend fun listSources(language:String):List<ListSourceInfo>{
        val data=try{call(L.STATUS,Bundle().apply{putString("language",language)},timeout=60_000L)}
            // An older extension does not know this operation.
            catch(e:MetadataServiceError){throw if(e.status==W.INVALID)MetadataServiceError(W.INCOMPATIBLE) else e}
        if(L.FEATURE !in data.getString(L.FEATURES).orEmpty().split(","))throw MetadataServiceError(W.INCOMPATIBLE)
        return ListsCodec.sources(requireNotNull(data.getString("sources")))
    }
    suspend fun browseLists(source:String,query:String,options:Map<String,String>,language:String):List<ExternalListInfo>{
        val data=call(L.BROWSE,Bundle().apply{putString("source",source);putString("query",query.take(L.MAX_QUERY));putString("options",ListsCodec.options(options));putString("language",language)},timeout=60_000L)
        return ListsCodec.lists(requireNotNull(data.getString("lists"))).onEach{require(it.source==source)}
    }
    suspend fun list(source:String,id:String,language:String):ExternalListInfo{
        val data=call(L.GET,Bundle().apply{putString("source",source);putString("list",id);putString("language",language)},timeout=60_000L)
        return ListsCodec.lists(requireNotNull(data.getString("lists"))).single().also{require(it.source==source && it.id==id)}
    }
    suspend fun listItems(source:String,id:String,page:Int,language:String):ExternalListPage{
        val data=call(L.ITEMS,Bundle().apply{putString("source",source);putString("list",id);putInt("page",page);putString("language",language)},timeout=60_000L)
        return ListsCodec.page(requireNotNull(data.getString("page"))).also{require(it.page==page)}
    }
    suspend fun listArtwork(refs:List<String>,landscape:Boolean,large:Boolean,portrait:Boolean=false):Map<String,ByteArray>{
        require(refs.size in 1..L.MAX_ARTWORK && refs.all{L.validRef(it)})
        val data=call(L.ARTWORK,Bundle().apply{putStringArrayList("artwork",ArrayList(refs));putBoolean("landscape",landscape);putBoolean("large",large);if(portrait)putBoolean(P.PORTRAIT,true)},timeout=40_000L)
        return withContext(Dispatchers.Default){refs.withIndex().mapNotNull{(i,ref)->safePosterBytes(data.getByteArray("image$i"),landscape)?.let{ref to it}}.toMap()}
    }
    suspend fun titleServices(kind:String,id:String,language:String):Pair<List<String>,String>{
        val data=call(L.SERVICES,Bundle().apply{putString("kind",kind);putString("list",id);putString("language",language)},timeout=30_000L)
        return ListsCodec.names(requireNotNull(data.getString("services"))) to data.getString("attribution").orEmpty().also{require(L.validText(it,300))}
    }
    private suspend fun requireSeries(language:String,e:MetadataServiceError):Nothing{
        // An older extension does not know these operations; a current one does not know this series.
        if(e.status==W.INVALID && L.FEATURE_SERIES !in call(L.STATUS,Bundle().apply{putString("language",language)},timeout=60_000L).getString(L.FEATURES).orEmpty().split(","))throw MetadataServiceError(W.INCOMPATIBLE)
        throw e
    }
    suspend fun seriesIndex(language:String)=seriesOverview(language).refs
    /** Known series and, from extensions that offer it, a mark per series that changes with its contents. */
    suspend fun seriesOverview(language:String):SeriesOverview=try{
        val data=call(L.SERIES_INDEX,Bundle().apply{putString("language",language)},timeout=60_000L)
        SeriesOverview(ListsCodec.seriesIndex(requireNotNull(data.getString("index"))),data.getString("revisions")?.let(ListsCodec::revisions).orEmpty(),data.getBoolean(L.OWN))
    }catch(e:MetadataServiceError){requireSeries(language,e)}
    /** A long series takes many paced requests. */
    suspend fun series(id:String,language:String):ExternalSeries?=
        call(L.SERIES,Bundle().apply{putString("list",id);putString("language",language)},timeout=120_000L).getString("series")?.let(ListsCodec::series)?.also{require(it.id==id)}
    /** The series that contains one identified film; null when it is in none. [own]: its own collection besides the well-known series; only for an extension that offers it. */
    suspend fun seriesOf(namespace:String,externalId:String,language:String,own:Boolean=false):ExternalSeries?=try{
        call(L.SERIES,Bundle().apply{putString("namespace",namespace);putString("externalId",externalId);putString("language",language);if(own)putBoolean(L.OWN,true)},timeout=120_000L).getString("series")?.let(ListsCodec::series)
            ?.also{s->require(s.items.any{it.namespace==namespace && it.externalId==externalId})}
    }catch(e:MetadataServiceError){requireSeries(language,e)}
    /** The identifier goes back only as part of its own namespace, so another extension cannot mistake it. */
    suspend fun episodes(namespace:String,id:String,language:String):ExternalSchedule{
        val data=try{call(L.EPISODES,Bundle().apply{putString("namespace",namespace);putString("list",id);putString("language",language)},timeout=120_000L)}catch(e:MetadataServiceError){
            // An older extension does not know this operation; a current one does not know this series.
            if(e.status==W.INVALID && L.FEATURE_EPISODES !in call(L.STATUS,Bundle().apply{putString("language",language)},timeout=60_000L).getString(L.FEATURES).orEmpty().split(","))throw MetadataServiceError(W.INCOMPATIBLE)
            throw e
        }
        return ListsCodec.schedule(requireNotNull(data.getString("schedule")))
    }
    /** Scores of other sources. An extension without them, or with all of them switched off, has nothing to add. */
    suspend fun ratingSources():List<RatingSourceInfo>{
        val data=try{call(R.STATUS,timeout=10_000L)}
            // An older extension does not know this operation.
            catch(e:MetadataServiceError){throw if(e.status==W.INVALID)MetadataServiceError(W.INCOMPATIBLE) else e}
        if(R.FEATURE !in data.getString(R.FEATURES).orEmpty().split(","))throw MetadataServiceError(W.INCOMPATIBLE)
        return RatingsCodec.sources(requireNotNull(data.getString("sources")))
    }
    suspend fun ratings(source:String,ids:List<String>):List<ExternalScore>{
        require(ids.size in 1..R.MAX_IDS)
        val data=call(R.LOOKUP,Bundle().apply{putString("source",source);putStringArrayList("ids",ArrayList(ids))},timeout=60_000L)
        return RatingsCodec.scores(requireNotNull(data.getString("scores"))).onEach{require(it.id in ids)}
    }
    /** Subtitle sources that are on in the extension; none is a normal answer. */
    suspend fun subtitleSources():List<SubtitleSourceInfo>{
        val data=try{call(T.STATUS,timeout=10_000L)}
            // An older extension does not know this operation.
            catch(e:MetadataServiceError){throw if(e.status==W.INVALID)MetadataServiceError(W.INCOMPATIBLE) else e}
        if(T.FEATURE !in data.getString(T.FEATURES).orEmpty().split(","))throw MetadataServiceError(W.INCOMPATIBLE)
        return SubtitlesCodec.sources(requireNotNull(data.getString("sources")))
    }
    suspend fun subtitleSearch(query:SubtitleQuery):SubtitleOffers{
        val data=call(T.SEARCH,Bundle().apply{putString("query",SubtitlesCodec.query(query))},timeout=60_000L)
        return withContext(Dispatchers.Default){SubtitlesCodec.offers(requireNotNull(data.getString("result")))}.also{r->require(r.offers.all{it.language in query.languages})}
    }
    /** The reference is only known to this connection; the answer is text, never an address. */
    suspend fun subtitleText(ref:String):String{
        require(W.validId(ref))
        val data=call(T.FETCH,Bundle().apply{putString("ref",ref)},timeout=60_000L)
        return withContext(Dispatchers.Default){SubtitlesCodec.unpack(requireNotNull(data.getByteArray("text")))}
    }
    suspend fun personWork(namespace:String,person:String,language:String):PersonWork{
        require(P.reference.matches(person))
        val data=try{call(P.WORK,Bundle().apply{putString("namespace",namespace);putString("person",person);putString("language",language)},timeout=40_000L)}
            // An older extension does not know this operation.
            catch(e:MetadataServiceError){throw if(e.status==W.INVALID)MetadataServiceError(W.INCOMPATIBLE) else e}
        return withContext(Dispatchers.Default){PeopleCodec.work(requireNotNull(data.getString("work")))}
    }
    /** Something optional that the extension named in its status. */
    fun offers(capability:String)=capability in capabilities
    suspend fun status(){
        val response=call(W.STATUS,timeout=5000L)
        capabilities=response.getString("capabilities").orEmpty().split(",").toSet()
        if(!capabilities.containsAll(setOf("search","details","artwork","cancel")))throw MetadataServiceError(W.INCOMPATIBLE)
    }
    suspend fun search(q:MetadataQuery):HeadlessSearch{
        require(q.valid())
        val found=parseHeadlessSearch(call(W.SEARCH,Bundle().apply{
            putString("title",q.title);putString("kind",q.kind);putInt("year",q.year ?: 0);putString("language",q.language)
        }),q.kind)
        searches.remember(q,found)
        return found
    }
    suspend fun details(s:HeadlessSearch,c:HeadlessCandidate):MetadataRecord{
        require(c in s.candidates)
        return searches.withCandidate(s,c,::detailsOnce)
    }
    private suspend fun detailsOnce(s:HeadlessSearch,c:HeadlessCandidate):MetadataRecord{
        val data=call(W.DETAILS,Bundle().apply{putString("session",s.session);putString("handle",c.handle)},timeout=35000L)
        require(data.getString("handle")==c.handle)
        // Reuse the same bounded Core response validation as manual IPC. No URL or component consumed.
        val nonce=UUID.randomUUID().toString()
        val intent=Intent().putExtras(data).putExtra("version",MetadataProtocol.VERSION).putExtra("nonce",nonce)
        val record=withContext(Dispatchers.Default){metadataResult(intent,nonce,c.kind)} ?: throw MetadataServiceError(W.INVALID)
        require(c.year==null || record.year==c.year)
        require(SearchNormalizer.normalize(record.title) in listOfNotNull(c.title,c.originalTitle).map{SearchNormalizer.normalize(it)})
        return record
    }
    suspend fun prefetch(s:HeadlessSearch,choices:List<HeadlessCandidate>,onPoster:(String,ByteArray)->Unit){
        if("prefetch" !in capabilities || choices.isEmpty())return
        require(choices.size<=W.MAX_PREFETCH && choices.all{it in s.candidates})
        posterSession=s;posterReceiver=onPoster
        call(W.PREFETCH,Bundle().apply{
            putString("session",s.session);putStringArrayList("handles",ArrayList(choices.map{it.handle}))
        },timeout=5000L)
    }
    suspend fun refresh(match:RememberedMetadataMatch,language:String):MetadataRecord{
        if("refresh" !in capabilities)throw MetadataServiceError(W.INCOMPATIBLE)
        val data=call(W.REFRESH,Bundle().apply{
            putString("externalId",match.externalId);putString("title",match.title);putString("kind",match.kind)
            putInt("year",match.year ?: 0);putString("language",language)
        },timeout=45000L)
        val nonce=UUID.randomUUID().toString()
        val intent=Intent().putExtras(data).putExtra("version",MetadataProtocol.VERSION).putExtra("nonce",nonce)
        val record=withContext(Dispatchers.Default){metadataResult(intent,nonce,match.kind)} ?: throw MetadataServiceError(W.INVALID)
        require(record.externalId==match.externalId && record.provider==match.provider &&
            (match.year==null || record.year==match.year))
        return record
    }
    suspend fun artwork(s:HeadlessSearch,c:HeadlessCandidate):ByteArray?{
        require(c in s.candidates)
        val data=call(W.ARTWORK,Bundle().apply{putString("session",s.session);putString("handle",c.handle)},timeout=18000L)
        require(data.getString("handle")==c.handle)
        return withContext(Dispatchers.Default){safePosterBytes(data.getByteArray("poster"))}
    }
    override fun close(){
        if(closed)return
        closed=true
        posterSession=null;posterReceiver=null
        if(extrasUsed)runCatching{send(X.RELEASE,Bundle().apply{putInt("version",W.VERSION);putString("id",UUID.randomUUID().toString())})}
        pending?.let{p->if(p.op !in extrasOps)runCatching{send(if(p.op in listOps)L.CANCEL else W.CANCEL,Bundle().apply{
            putInt("version",W.VERSION);putString("id",UUID.randomUUID().toString());putString("target",p.id)
        })};p.result.cancel()}
        pending=null
        if(bound)runCatching{context.unbindService(connection)}
        bound=false;remote=null;connectionReady.cancel()
    }
}
