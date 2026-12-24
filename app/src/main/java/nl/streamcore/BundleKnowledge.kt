package nl.streamcore

import android.content.Context
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/** One portable identity observation. Tokens are only meaningful inside one peer session. */
internal data class KnowledgeEntry(val providerToken:String,val itemToken:String,val kind:String,val year:Int,
    val basis:String,val namespace:String,val externalId:String){
    init{
        require(ProviderIntersection.validToken(providerToken) && ProviderIntersection.validToken(itemToken))
        require(kind in setOf("MOVIE","SERIES") && year in 1888..2100 && basis in setOf(CONFIRMED,RELATED))
        require(identifier.matches(namespace) && identifier.matches(externalId))
    }
    fun encode()=listOf(providerToken,itemToken,kind,year.toString(),basis,namespace,externalId).joinToString(":")
    override fun toString()="KnowledgeEntry(redacted)"
    companion object{
        /** Direct local human confirmation of this exact physical item. */
        const val CONFIRMED="CONFIRMED"
        /** Item belongs to the same locally confirmed bundle; never presented as a direct confirmation. */
        const val RELATED="RELATED"
        val identifier=Regex("[A-Za-z0-9._-]{1,64}")
        fun decode(raw:String):KnowledgeEntry{
            val p=raw.split(':');require(raw.length<=400 && p.size==7)
            return KnowledgeEntry(p[0],p[1],p[2],p[3].toInt(),p[4],p[5],p[6])
        }
    }
}

internal enum class PeerDecision{APPLY,UPGRADE,SAME,CONFLICT,REJECTED}

/** Deterministic policy. Only an absent identity or an equal unconfirmed one may be written. */
internal fun decidePeerKnowledge(entry:KnowledgeEntry,local:List<RememberedMetadataMatch>,payloads:List<Pair<String,String>>,
    rejected:Boolean,streamRejected:Boolean=false):PeerDecision{
    fun same(m:RememberedMetadataMatch)=m.provider==entry.namespace && m.externalId==entry.externalId && m.year==entry.year
    if(rejected)return PeerDecision.REJECTED
    if(local.any{!same(it)} || payloads.any{it!=entry.namespace to entry.externalId})return PeerDecision.CONFLICT
    if(local.any{it.isProtected || it.origin==RememberedMetadataMatch.PEER})return PeerDecision.SAME
    if(streamRejected)return PeerDecision.CONFLICT
    if(local.isEmpty())return PeerDecision.APPLY
    return if(entry.basis==KnowledgeEntry.CONFIRMED)PeerDecision.UPGRADE else PeerDecision.SAME
}

/** Raw provider title stays intact, including edition and language markers: variants are distinct items. */
internal fun portableItem(kind:String,year:Int,title:String):String?{
    val raw=Normalizer.normalize(title,Normalizer.Form.NFKC).trim().lowercase(Locale.ROOT)
    return "$kind|$year|$raw".takeIf{raw.isNotBlank() && raw.length<=200 && raw.none{c->c.isISOControl()} &&
        !raw.contains("://") && !raw.contains('@')}
}

internal enum class BundleEvidenceState{READY,NO_CONFIRMATION,CONFLICT,UNAVAILABLE}
internal data class BundleItem(val row:VisibleCatalog,val domain:String,val basis:String)
internal data class BundleEvidence(val state:BundleEvidenceState,val items:List<BundleItem> = emptyList(),
    val namespace:String="",val externalId:String="",val year:Int=0)
internal data class PeerApplied(val applied:Int,val same:Int,val conflict:Int,val rejected:Int,val unavailable:Int)
internal data class KnowledgeConflict(val key:String,val identity:MetadataFilterIdentity,val year:Int,val namespace:String,val externalId:String)

/** Single source of truth for sharing and receiving bundle knowledge. Every call resolves the
 * current catalog, provider scope and local evidence again; nothing shareable is staged on disk. */
internal class BundleKnowledge(private val db:CatalogDb,private val md:MetadataCacheDb,private val crypto:CatalogCrypto,
    private val sources:()->List<Source>,private val language:()->String,private val choice:()->ExtensionChoice?,
    private val posterMode:()->Int={0}){
    private val cache=MetadataCache(md,crypto,db)
    private val index=ProgressiveIdentityIndex(db,md,crypto,choice,posterMode)
    private fun locator(r:VisibleCatalog)=MetadataFilterIdentity(r.source,r.id,r.title,r.kind,r.releaseDate)
    private fun domains():Map<String,String>{
        val result=linkedMapOf<String,String>()
        for(s in sources())if(s.enabled)ProviderIntersection.domain(s.url)?.let{result[s.id]=it}
        return result
    }
    fun itemKey(m:MetadataFilterIdentity)=crypto.identityToken("knowledge-item-v1",m.source,m.kind,m.id,m.title,m.releaseDate.toString())
    private fun decisionKey(item:String,namespace:String,id:String)=crypto.identityToken("knowledge-decision-v1",item,namespace,id)
    private suspend fun matches(identity:MetadataFilterIdentity)=metadataLanguages.keys.associate{identity.key(it) to cache.match(identity.key(it))}

    /** The confirmation may live on any physical member and in any metadata language. */
    suspend fun evidence(kind:String,source:String,id:String):BundleEvidence{
        val domains=domains()
        val reference=db.catalog().playableRow(source,kind,id)?.takeIf{it.source in domains} ?: return BundleEvidence(BundleEvidenceState.UNAVAILABLE)
        val enabled=sources().filter{it.enabled}.map{it.id}
        val bundled=index.candidatesFor(crypto.media(reference),enabled)
            .filter{it.confidence !in setOf(LocalVersionConfidence.REJECTED,LocalVersionConfidence.REVIEW_REQUIRED)}
        // Shown in the same bundle, but not yet established as the same work by local evidence.
        val possible=bundled.filter{it.confidence==LocalVersionConfidence.POSSIBLE}.map{it.media.source to it.media.id}.toSet()
        val rows=(listOf(reference)+bundled.mapNotNull{db.catalog().playableRow(it.media.source,kind,it.media.id)}).distinctBy{it.source to it.id}.filter{it.source in domains}
        val local=rows.associateWith{matches(locator(it)).values.filterNotNull()}
        val selected=choice()
        fun confirmation(row:VisibleCatalog,m:RememberedMetadataMatch)=m.origin=="MANUAL" && m.kind==row.kind && m.year!=null &&
            m.year in 1888..2100 && m.year==row.releaseYear && m.sourceYear==row.releaseYear && (m.neutral || selected!=null && m.trusted(selected)) &&
            KnowledgeEntry.identifier.matches(m.provider) && KnowledgeEntry.identifier.matches(m.externalId)
        val confirmed=local.mapValues{(row,all)->all.filter{confirmation(row,it)}}
        fun identities(established:Boolean)=confirmed.filterKeys{((it.source to it.id) !in possible)==established}.values.flatten()
            .map{Triple(it.provider,it.externalId,it.year!!)}.distinct()
        val identities=identities(true).ifEmpty{identities(false)}
        if(identities.isEmpty())return BundleEvidence(BundleEvidenceState.NO_CONFIRMATION)
        val identity=identities.singleOrNull() ?: return BundleEvidence(BundleEvidenceState.CONFLICT)
        // Relations count from a confirmed member, not from whichever variant happens to be opened.
        val anchor=confirmed.entries.first{(_,all)->all.any{it.provider==identity.first && it.externalId==identity.second}}.key
        val established=setOf(anchor.source to anchor.id)+index.candidatesFor(crypto.media(anchor),enabled).filter{it.confidence in
            setOf(LocalVersionConfidence.CONFIRMED,LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.POSTER_CONFIRMED)}.map{it.media.source to it.media.id}
        val items=rows.mapNotNull{row->
            if(row.releaseYear!=identity.third)return@mapNotNull null
            if(local.getValue(row).any{it.provider!=identity.first || it.externalId!=identity.second || it.year!=identity.third})return@mapNotNull null
            // Never give the receiver more certainty than this device has itself.
            if((row.source to row.id) !in established && local.getValue(row).isEmpty())return@mapNotNull null
            BundleItem(row,domains.getValue(row.source),if(confirmed.getValue(row).isNotEmpty())KnowledgeEntry.CONFIRMED else KnowledgeEntry.RELATED)
        }
        // Directly confirmed items first when a very large bundle exceeds one bounded exchange.
        return BundleEvidence(BundleEvidenceState.READY,items.sortedBy{if(it.basis==KnowledgeEntry.CONFIRMED)0 else 1}.take(BundleWire.MAX_ITEMS),
            identity.first,identity.second,identity.third)
    }

    suspend fun export(kind:String,source:String,id:String,key:ByteArray):List<KnowledgeEntry>{
        val e=evidence(kind,source,id)
        if(e.state!=BundleEvidenceState.READY)return emptyList()
        return e.items.mapNotNull{item->
            val provider=ProviderIntersection.providerToken("https://"+item.domain,key) ?: return@mapNotNull null
            val portable=portableItem(item.row.kind,e.year,item.row.title) ?: return@mapNotNull null
            KnowledgeEntry(provider,ProviderIntersection.itemToken(provider,portable,key),item.row.kind,e.year,item.basis,e.namespace,e.externalId)
        }.groupBy{it.itemToken}.values.mapNotNull{it.singleOrNull()} // identical titles cannot be told apart safely
    }

    fun commonProviders(tokens:Set<String>,key:ByteArray):Set<String>{
        require(tokens.size<=BundleWire.MAX_PROVIDERS && tokens.all(ProviderIntersection::validToken))
        return domains().values.mapNotNull{ProviderIntersection.providerToken("https://"+it,key)}.toSet().intersect(tokens)
    }

    /** Exact visible, unique local items for received tokens. Full scan: titles never cross the boundary. */
    private suspend fun resolve(items:Set<Pair<String,String>>,key:ByteArray):Map<String,VisibleCatalog>{
        if(items.isEmpty())return emptyMap()
        val wanted=items.groupBy({it.first},{it.second}).mapValues{it.value.toSet()}
        val hits=mutableMapOf<String,MutableList<KnowledgeCatalogRow>>()
        for((source,domain) in domains()){
            val provider=ProviderIntersection.providerToken("https://"+domain,key) ?: continue
            val tokens=wanted[provider] ?: continue
            for(kind in listOf("MOVIE","SERIES")){
                var after=""
                while(true){
                    currentCoroutineContext().ensureActive()
                    val page=db.catalog().knowledgeRows(source,kind,after,1000)
                    for(row in page){
                        val portable=portableItem(row.kind,row.releaseYear,row.title) ?: continue
                        val token=ProviderIntersection.itemToken(provider,portable,key)
                        if(token in tokens)hits.getOrPut(token){mutableListOf()}.add(row)
                    }
                    if(page.size<1000)break
                    after=page.last().id
                }
            }
        }
        return hits.mapNotNull{(token,rows)->
            val visible=rows.take(64).mapNotNull{db.catalog().playableRow(it.source,it.kind,it.id)}
            visible.singleOrNull()?.takeIf{it.changeToken!=null}?.let{token to it}
        }.toMap()
    }
    suspend fun overlap(items:Set<Pair<String,String>>,key:ByteArray):Set<String>{
        require(items.size<=BundleWire.MAX_ITEMS)
        return resolve(items,key).keys
    }

    private suspend fun rejectedStreamHasIdentity(row:VisibleCatalog,entry:KnowledgeEntry,incoming:Set<Pair<String,String>>):Boolean{
        val own=stableId("identity-member",row.source,row.kind,row.id)
        val others=db.identityIndex().reviews(row.kind,row.identityTitle).filter{it.decision=="REJECT" && own in setOf(it.leftKey,it.rightKey)}
            .map{if(it.leftKey==own)it.rightKey else it.leftKey}.toSet()
        if(others.isEmpty())return false
        val sources=sources().filter{it.enabled}.map{it.id}
        return db.identityIndex().candidates(row.kind,row.identityTitle,sources).any{other->
            stableId("identity-member",other.source,other.kind,other.id) in others &&
                (other.source to other.id in incoming || matches(locator(other)).values.any{it?.provider==entry.namespace && it.externalId==entry.externalId})
        }
    }

    /** Atomic for the complete bundle, idempotent, and only successful after the durable commit. */
    suspend fun apply(entries:List<KnowledgeEntry>,key:ByteArray):PeerApplied=applyLock.withLock{
        require(entries.size in 1..BundleWire.MAX_ITEMS)
        require(entries.distinctBy{it.itemToken}.size==entries.size && entries.map{Triple(it.namespace,it.externalId,it.year)}.distinct().size==1)
        repeat(3){
            val found=resolve(entries.map{it.providerToken to it.itemToken}.toSet(),key)
            val incoming=found.values.map{it.source to it.id}.toSet()
            val lang=language();val selected=choice()
            val observed=mutableMapOf<String,RememberedMetadataMatch?>()
            val writes=mutableListOf<PeerWrite>();val decisions=mutableListOf<KnowledgeDecisionRow>()
            val accepted=mutableListOf<VisibleCatalog>()
            var same=0;var conflict=0;var rejected=0;var unavailable=0
            for(entry in entries){
                val row=found[entry.itemToken]
                if(row==null || row.kind!=entry.kind || row.releaseYear!=entry.year){unavailable++;continue}
                val identity=locator(row)
                val current=matches(identity);observed.putAll(current)
                val payloads=metadataLanguages.keys.mapNotNull{cache.readState(identity.key(it))?.record}.map{it.provider to it.externalId}.distinct()
                val item=itemKey(identity);val decision=decisionKey(item,entry.namespace,entry.externalId)
                val prior=md.knowledge().decision(decision)
                when(decidePeerKnowledge(entry,current.values.filterNotNull(),payloads,prior?.status=="REJECTED",rejectedStreamHasIdentity(row,entry,incoming))){
                    PeerDecision.SAME->same++
                    PeerDecision.REJECTED->rejected++
                    PeerDecision.CONFLICT->{
                        conflict++
                        if(prior?.status!="PENDING")decisions+=decisionRow(decision,item,"PENDING",identity,entry.year,entry.namespace,entry.externalId)
                    }
                    PeerDecision.APPLY,PeerDecision.UPGRADE->{
                        val origin=if(entry.basis==KnowledgeEntry.CONFIRMED)RememberedMetadataMatch.PEER else RememberedMetadataMatch.PEER_RELATED
                        // Correct every language that already has an equal weaker match; otherwise the active one.
                        val languages=metadataLanguages.keys.filter{current[identity.key(it)]!=null}.ifEmpty{listOf(lang)}
                        for(l in languages){
                            val old=current[identity.key(l)]
                            writes+=PeerWrite(identity,l,old?.copy(origin=origin) ?: RememberedMetadataMatch(
                                selected?.component?.flattenToString() ?: RememberedMetadataMatch.PEER_COMPONENT,
                                selected?.fingerprint ?: RememberedMetadataMatch.PEER_COMPONENT,entry.namespace,entry.externalId,
                                mediaIdentity(row.kind,row.title,row.releaseDate).title.take(200),row.kind,entry.year,row.releaseYear,origin))
                        }
                        accepted+=row
                    }
                }
            }
            val now=System.currentTimeMillis()
            val audit=listOf("APPLIED" to accepted.size,"SAME" to same,"CONFLICT" to conflict,"REJECTED" to rejected,"UNAVAILABLE" to unavailable)
                .filter{it.second>0}.map{KnowledgeAuditRow(at=now,action="RECEIVE",outcome=it.first,amount=it.second)}
            val committed=(writes.isEmpty() && decisions.isEmpty()) || cache.commitPeers(writes,observed,decisions,audit){
                val scope=domains()
                choice()==selected && accepted.all{row->
                    val live=db.catalog().playableRow(row.source,row.kind,row.id)
                    row.source in scope && live!=null && live.generation==row.generation && live.changeToken==row.changeToken && live.title==row.title
                }
            }
            if(committed){
                refresh(accepted)
                return@withLock PeerApplied(accepted.size,same,conflict,rejected,unavailable)
            }
        }
        error("Local evidence kept changing")
    }

    /** The commit already invalidated the affected groups. Regroup now when the catalog is idle;
     * otherwise the queued high-priority task does it, so playback and browsing never wait. */
    private suspend fun refresh(rows:List<VisibleCatalog>){
        if(rows.isEmpty() || !CatalogEngine.gate.tryLock())return
        try{
            val enabled=sources().filter{it.enabled}.map{it.id}
            for((kind,title) in rows.map{it.kind to it.identityTitle}.distinct().take(16))
                runCatching{index.process(PendingIdentity(kind,title,2,System.currentTimeMillis()),enabled)}
        }finally{CatalogEngine.gate.unlock()}
    }

    private fun decisionRow(key:String,item:String,status:String,m:MetadataFilterIdentity,year:Int,namespace:String,id:String)=
        KnowledgeDecisionRow(key,item,status,System.currentTimeMillis(),crypto.seal("knowledge-decision:"+key,JSONObject()
            .put("source",m.source).put("id",m.id).put("title",m.title).put("kind",m.kind).put("releaseDate",m.releaseDate ?: JSONObject.NULL)
            .put("year",year).put("namespace",namespace).put("externalId",id).toString()))
    fun conflict(row:KnowledgeDecisionRow):KnowledgeConflict?=runCatching{
        val j=JSONObject(crypto.open("knowledge-decision:"+row.key,row.sealed))
        KnowledgeConflict(row.key,MetadataFilterIdentity(j.getString("source"),j.getString("id"),j.getString("title"),j.getString("kind"),
            if(j.isNull("releaseDate"))null else j.getLong("releaseDate")),j.getInt("year"),j.getString("namespace"),j.getString("externalId"))
    }.getOrNull()

    /** Keeping the local choice is durable; the same offer is never applied or shown again. */
    suspend fun keepLocal(c:KnowledgeConflict){
        val item=itemKey(c.identity)
        md.knowledge().putDecision(decisionRow(c.key,item,"REJECTED",c.identity,c.year,c.namespace,c.externalId))
        md.knowledge().audit(KnowledgeAuditRow(at=System.currentTimeMillis(),action="REVIEW",outcome="REJECTED",amount=1))
    }
    /** An explicit local choice, therefore a genuine local manual confirmation. */
    suspend fun useReceived(c:KnowledgeConflict):Boolean{
        val row=db.catalog().playableRow(c.identity.source,c.identity.kind,c.identity.id)?.takeIf{locator(it)==c.identity && it.releaseYear==c.year} ?: return false
        val selected=choice()
        val match=RememberedMetadataMatch(selected?.component?.flattenToString() ?: RememberedMetadataMatch.PEER_COMPONENT,
            selected?.fingerprint ?: RememberedMetadataMatch.PEER_COMPONENT,c.namespace,c.externalId,
            mediaIdentity(row.kind,row.title,row.releaseDate).title.take(200),row.kind,c.year,row.releaseYear,"MANUAL")
        cache.replaceByUser(c.identity,language(),match,decisionRow(c.key,itemKey(c.identity),"ACCEPTED",c.identity,c.year,c.namespace,c.externalId))
        refresh(listOf(row))
        return true
    }
    companion object{
        private val applyLock=Mutex()
        fun open(context:Context):BundleKnowledge{
            val app=context.applicationContext;val store=Store(app)
            return BundleKnowledge(CatalogDb.open(app),MetadataCacheDb.get(app),store.catalogCrypto(),{store.sources()},
                {MetadataPreferences(app).language()},{ExtensionPreference(app).read()},{ResourcePreferences(app).posterMode()})
        }
    }
}
