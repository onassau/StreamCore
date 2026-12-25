package nl.streamcore

import android.content.Context
import android.os.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import nl.streamcore.ipc.SigningIdentity
import java.security.SecureRandom
import java.util.UUID

/** What the optional add-on on this device can do now. ABSENT also covers an add-on that was never set up. */
internal enum class LiveAccess{ABSENT,UPDATE,CONSENT,READY}

/** The one room of this device and its link to the add-on. Used on the main thread only; without an add-on every call does nothing. */
internal object LiveSwipe:LivePort{
    val access=MutableStateFlow(LiveAccess.ABSENT)
    private var current:LiveSwipeEngine?=null
    private var target:Messenger?=null
    private var reply:Messenger?=null
    private var profile:ProfileContext?=null
    /** The devices of the demonstration live in this app; every other device is reached through the add-on. */
    private val demo by lazy{DemoSwipePartners(CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate),{DemoProvider.companions},{current?.event(it)})}
    fun engine(context:Context):LiveSwipeEngine=current ?: run{
        val app=context.applicationContext;val store=SwipeStore(CatalogDb.open(app),Store(app).catalogCrypto())
        fun active()=LocalProfiles(app).read().active
        LiveSwipeEngine(CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate),this,store,{active().id}){LiveCatalog.open(app).compare(it,SwipePreferences(app,active()).options().maxAge)}.also{current=it}
    }
    /** A room belongs to the profile that opened or joined it. */
    fun use(context:Context,now:ProfileContext){
        if(profile!=null && profile!=now)engine(context).run{decline();leave()}
        profile=now
    }
    /** The caller has just checked the component and its signer; every message is checked against the same user id. */
    fun connected(context:Context,binder:Messenger,choice:KnowledgeChoice){
        val expected=SigningIdentity.uid(context,choice.component.packageName) ?: return
        val app=context.applicationContext;val engine=engine(app)
        lateinit var mine:Messenger
        mine=Messenger(object:Handler(Looper.getMainLooper()){
            override fun handleMessage(msg:Message){
                if(reply!==mine || msg.sendingUid!=expected)return
                val data=runCatching{Bundle(msg.data).apply{keySet()}}.getOrNull() ?: return
                if(msg.what==BundleWire.LIVE_EVENT)runCatching{event(data)}.getOrNull()?.let(engine::event)
                else if(msg.what==KnowledgeWire.RESPONSE && data.getInt("operation")==BundleWire.LIVE_ATTACH){
                    access.value=when(data.getString("status")){"OK"->LiveAccess.READY;"CONSENT_REQUIRED"->LiveAccess.CONSENT;else->LiveAccess.UPDATE}
                    if(access.value==LiveAccess.READY)engine.attached()
                }
            }
        })
        reply=mine;target=binder
        call(BundleWire.LIVE_ATTACH)
    }
    fun disconnected(){target=null;reply=null;access.value=LiveAccess.ABSENT;current?.detached()}
    private fun event(d:Bundle):LiveLinkEvent{
        require(d.getInt("version")==BundleWire.VERSION)
        val room=requireNotNull(d.getString("room")).also{require(BundleWire.uuid(it))};val peer=requireNotNull(d.getString("peer")).also{require(BundleWire.validPeer(it))}
        return LiveLinkEvent(LiveEventType.valueOf(requireNotNull(d.getString("event"))),room,peer,
            d.getString("label").orEmpty().filterNot{it.isISOControl()}.trim().take(60).ifBlank{peer.take(4).uppercase()},d.getBoolean("inbound"),
            d.getByteArray("data")?.also{require(it.size<=LiveSwipeWire.MAX_FRAME)},d.getString("reason"))
    }
    /** One way and without waiting: the order is kept, and a lost connection is reported as an event. */
    private fun call(operation:Int,extras:Bundle.()->Unit={}){
        val to=target ?: return
        runCatching{to.send(Message.obtain(null,operation).apply{replyTo=reply;data=Bundle().apply{putInt("version",BundleWire.VERSION);putString("id",UUID.randomUUID().toString());extras()}})}
    }
    override fun open(room:String,targets:List<String>){
        val (here,elsewhere)=targets.partition(demo::knows)
        if(here.isNotEmpty())demo.open(room,here)
        if(elsewhere.isNotEmpty())call(BundleWire.LIVE_OPEN){putString("room",room);putStringArrayList("targets",ArrayList(elsewhere))}
    }
    override fun send(room:String,peer:String,data:ByteArray){
        if(demo.knows(peer))demo.send(room,peer,data) else call(BundleWire.LIVE_SEND){putString("room",room);putString("peer",peer);putByteArray("data",data)}
    }
    override fun close(room:String){demo.close(room);call(BundleWire.LIVE_CLOSE){putString("room",room)}}
}

/** Which titles two devices have in common. Codes exist only for providers with the same configured address,
 * and only an item that is active and visible here counts. */
internal class LiveCatalog(private val dao:CatalogDao,private val crypto:CatalogCrypto,private val sources:()->List<Source>,private val age:suspend (VisibleCatalog)->Int?={null}){
    private fun tokens(key:ByteArray)=sources().filter{it.enabled}.mapNotNull{s->ProviderIntersection.domain(s.url)?.let{s.id to requireNotNull(ProviderIntersection.providerToken("https://$it",key))}}.toMap()
    private fun item(kind:String,year:Int?,title:String)=portableItem(kind,year ?: 0,title)
    /** [listings]: for each title of the pile its known streams, the preferred one first. */
    suspend fun offer(kind:String,listings:List<List<PhysicalCatalogKey>>,key:ByteArray=ByteArray(32).also{SecureRandom().nextBytes(it)}):LiveMessage.Offer{
        val scopes=tokens(key);val providers=scopes.values.distinct().take(BundleWire.MAX_PROVIDERS)
        val hash=providers.associateWith{ProviderIntersection.ItemTokens(it,key)};val used=HashSet<Pair<Int,String>>();val codes=ArrayList<LiveMessage.Code>()
        // Every title gets its first stream before any title gets a second.
        for(round in 0 until (listings.maxOfOrNull{it.size} ?: 0))for((i,streams) in listings.withIndex()){
            if(codes.size>=LiveSwipeWire.MAX_CODES)break
            val stream=streams.getOrNull(round) ?: continue;val provider=scopes[stream.source]?.takeIf{it in hash} ?: continue
            val row=dao.playableRow(stream.source,kind,stream.id) ?: continue
            val code=hash.getValue(provider).token(item(kind,row.releaseYear,row.title) ?: continue).take(LiveSwipeWire.CODE)
            if(used.add(providers.indexOf(provider) to code))codes+=LiveMessage.Code(i,providers.indexOf(provider),code)
        }
        return LiveMessage.Offer(kind,key,listings.size,providers,codes)
    }
    /** For each offered title the stream of this device, or null. With an age limit, an unknown age is not suitable. */
    suspend fun compare(offer:LiveMessage.Offer,maxAge:Int?=null):List<SwipeCandidate?>{
        val result=arrayOfNulls<SwipeCandidate>(offer.size);val subjects=HashSet<String>()
        val wanted=offer.codes.groupBy{it.provider}.mapValues{(_,c)->c.associate{it.item to it.candidate}}
        for((source,token) in tokens(offer.key)){
            val codes=wanted[offer.providers.indexOf(token)] ?: continue
            val hash=ProviderIntersection.ItemTokens(token,offer.key);var after=""
            while(true){
                currentCoroutineContext().ensureActive()
                val page=dao.knowledgeRows(source,offer.kind,after,2000);if(page.isEmpty())break
                for(r in page){
                    val index=codes[hash.token(item(offer.kind,r.releaseYear,r.title) ?: continue).take(LiveSwipeWire.CODE)] ?: continue
                    if(result[index]!=null)continue
                    val row=dao.playableRow(r.source,offer.kind,r.id) ?: continue
                    if(maxAge!=null && age(row).let{it==null || it>maxAge})continue
                    val identity=mediaIdentity(offer.kind,row.title,row.releaseDate);val subject=crypto.swipeSubject(offer.kind,identity.key,identity.year)
                    // Two offered titles can be one title here; it is rated once.
                    if(subjects.add(subject))result[index]=SwipeCandidate(subject,offer.kind,displayMediaTitle(offer.kind,row.title,row.releaseDate),null,PhysicalCatalogKey(row.source,row.id))
                }
                after=page.last().id
            }
        }
        return result.toList()
    }
    companion object{
        fun open(context:Context):LiveCatalog{
            val app=context.applicationContext;val store=Store(app);val crypto=store.catalogCrypto()
            val cache=MetadataCache(MetadataCacheDb.get(app),crypto);val language=MetadataPreferences(app).language()
            return LiveCatalog(CatalogDb.open(app).catalog(),crypto,store::sources){r->
                certificationAge(cache.filterEntry(MetadataFilterIdentity(r.source,r.id,r.title,r.kind,r.releaseDate).key(language),System.currentTimeMillis())?.record?.details?.certification)}
        }
    }
}
