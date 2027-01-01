package nl.streamcore

import android.content.Context
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.streamcore.ipc.ExternalScore
import nl.streamcore.ipc.RatingsCodec
import nl.streamcore.ipc.RatingsWire
import org.json.JSONArray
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

internal enum class PeerDecision{APPLY,UPGRADE,REPLACE,SAME,CONFLICT,REJECTED}

/** Deterministic policy. [push] is a user pressing synchronize on a trusted device: it replaces every
 * automatic or earlier received identity. Only an explicit choice on this device is never overwritten.
 * Without push (automatic distribution) a different local identity simply stays. */
internal fun decidePeerKnowledge(entry:KnowledgeEntry,local:List<RememberedMetadataMatch>,payloads:List<Pair<String,String>>,
    rejected:Boolean,streamRejected:Boolean=false,push:Boolean=true):PeerDecision{
    fun same(m:RememberedMetadataMatch)=m.provider==entry.namespace && m.externalId==entry.externalId
    if(rejected)return PeerDecision.REJECTED
    if(local.any{!same(it)} || payloads.any{it!=entry.namespace to entry.externalId})return when{
        !push->PeerDecision.REJECTED
        local.any{it.origin=="MANUAL" && !same(it)} || streamRejected->PeerDecision.CONFLICT
        else->PeerDecision.REPLACE
    }
    if(local.any{it.isProtected || it.origin==RememberedMetadataMatch.PEER})return PeerDecision.SAME
    if(streamRejected)return if(push)PeerDecision.CONFLICT else PeerDecision.REJECTED
    if(local.isEmpty())return PeerDecision.APPLY
    return if(entry.basis==KnowledgeEntry.CONFIRMED)PeerDecision.UPGRADE else PeerDecision.SAME
}

/** Raw provider title stays intact, including edition and language markers: variants are distinct items. */
internal fun portableItem(kind:String,year:Int,title:String):String?{
    val raw=Normalizer.normalize(title,Normalizer.Form.NFKC).trim().lowercase(Locale.ROOT)
    return "$kind|$year|$raw".takeIf{raw.isNotBlank() && raw.length<=200 && raw.none{c->c.isISOControl()} &&
        !raw.contains("://") && !raw.contains('@')}
}

internal enum class BundleEvidenceState{READY,NO_METADATA,UNAVAILABLE}
/** What this device currently shows for one physical item, with how sure it is. */
internal data class LocalIdentity(val namespace:String,val externalId:String,val year:Int,val rank:Int){
    fun same(o:LocalIdentity)=namespace==o.namespace && externalId==o.externalId
    val manual get()=rank==MANUAL
    companion object{
        const val MANUAL=5
        fun rank(origin:String)=when(origin){"MANUAL"->MANUAL;"LEGACY"->4;"PEER"->3;"PEER_RELATED","AUTO_VISUAL"->2;else->1}
    }
}
/** Description and artwork that go with a pushed identity. Never a locator, account or profile. */
/** [fetchedAt]: when the source delivered it, also after it went through other devices. An older version ignores it and [scores]. */
internal data class KnowledgeContent(val language:String,val record:MetadataRecord,val fetchedAt:Long?=null,val scores:PeerScores?=null){
    fun encode():ByteArray?{
        val d=record.details
        // Smaller versions first give up what the other device can miss most easily.
        for(r in listOf(record,record.copy(extended=null),record.copy(extended=null,details=d?.copy(backdropBase64=null)),
            record.copy(extended=null,details=d?.copy(backdropBase64=null),posterBase64=null))){
            val bytes=JSONObject().put("language",language).put("record",MetadataCache.encodeJson(r)).apply{
                fetchedAt?.let{put("fetchedAt",it)}
                scores?.let{s->put("ratingSources",RatingsCodec.sources(s.sources)).put("ratings",JSONArray(s.scores.map{JSONObject().put("source",it.source).put("rating",it.rating).put("votes",it.votes ?: JSONObject.NULL).put("fetchedAt",it.fetchedAt)}))}
            }.toString().toByteArray(Charsets.UTF_8)
            if(bytes.size<=BundleWire.MAX_CONTENT)return bytes
        }
        return null
    }
    override fun toString()="KnowledgeContent(redacted)"
    companion object{
        fun decode(bytes:ByteArray):KnowledgeContent?=runCatching{
            require(bytes.size in 2..BundleWire.MAX_CONTENT)
            val j=JSONObject(String(bytes,Charsets.UTF_8));val language=j.getString("language");require(language in metadataLanguages)
            MetadataCache.decodeJson(j.getJSONObject("record"))?.let{KnowledgeContent(language,it,if(j.has("fetchedAt"))j.getLong("fetchedAt").also{at->require(at>0)} else null,runCatching{scores(j)}.getOrNull())}
        }.getOrNull()
        /** Optional next to the description: scores that cannot be read never cost the rest. */
        private fun scores(j:JSONObject):PeerScores?{
            if(!j.has("ratings"))return null
            val sources=RatingsCodec.sources(j.getString("ratingSources"));val rows=j.getJSONArray("ratings")
            require(rows.length()<=RatingsWire.MAX_SOURCES)
            return PeerScores(sources,(0 until rows.length()).map{i->rows.getJSONObject(i).let{o->
                val score=ExternalScore("score",o.getDouble("rating"),if(o.isNull("votes"))0 else o.getInt("votes"));require(score.valid())
                val source=o.getString("source");require(sources.any{it.id==source && !it.own});val at=o.getLong("fetchedAt");require(at>0)
                RatingView("",source,score.rating,if(o.isNull("votes"))null else score.votes,at)
            }}.also{require(it.distinctBy{s->s.source}.size==it.size)})
        }
    }
}
internal data class BundleItem(val row:VisibleCatalog,val domain:String,val basis:String,val identity:LocalIdentity)
internal data class BundleEvidence(val state:BundleEvidenceState,val items:List<BundleItem> = emptyList(),val identity:LocalIdentity?=null)
internal data class PeerApplied(val applied:Int,val same:Int,val conflict:Int,val rejected:Int,val unavailable:Int)
internal data class KnowledgeConflict(val key:String,val identity:MetadataFilterIdentity,val year:Int,val namespace:String,val externalId:String)

/** Single source of truth for sharing and receiving bundle knowledge. Every call resolves the
 * current catalog, provider scope and local evidence again; nothing shareable is staged on disk. */
internal class BundleKnowledge(private val db:CatalogDb,private val md:MetadataCacheDb,private val crypto:CatalogCrypto,
    private val sources:()->List<Source>,private val language:()->String,private val choice:()->ExtensionChoice?,
    private val posterMode:()->Int={0},private val ratings:RatingPreferences?=null){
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

    /** Every remembered identity of one item, in any metadata language. A stored description without
     * a separate match row counts too: it is what the user sees. */
    private suspend fun identities(row:VisibleCatalog):List<LocalIdentity>{
        val identity=locator(row)
        return metadataLanguages.keys.mapNotNull{l->
            val key=identity.key(l);val match=cache.match(key)
            if(match!=null)match.takeIf{it.kind==row.kind}?.let{Triple(it.provider to it.externalId,it.year ?: row.releaseYear,LocalIdentity.rank(it.origin))}
            else cache.readState(key)?.record?.takeIf{it.kind==row.kind}?.let{Triple(it.provider to it.externalId,it.year ?: row.releaseYear,1)}
        }.mapNotNull{(id,year,rank)->year?.takeIf{it in 1888..2100 && KnowledgeEntry.identifier.matches(id.first) && KnowledgeEntry.identifier.matches(id.second)}
            ?.let{LocalIdentity(id.first,id.second,it,rank)}}
    }

    /** The metadata this device has now for the opened item or its bundle. No manual confirmation is
     * needed: the user decides by pressing synchronize. The basis still tells the truth about it. */
    suspend fun evidence(kind:String,source:String,id:String):BundleEvidence{
        val domains=domains()
        val reference=db.catalog().playableRow(source,kind,id)?.takeIf{it.source in domains} ?: return BundleEvidence(BundleEvidenceState.UNAVAILABLE)
        val enabled=sources().filter{it.enabled}.map{it.id}
        val bundled=index.candidatesFor(crypto.media(reference),enabled)
            .filter{it.confidence !in setOf(LocalVersionConfidence.REJECTED,LocalVersionConfidence.REVIEW_REQUIRED)}
        // Shown in the same bundle, but not yet established as the same work by local evidence.
        val possible=bundled.filter{it.confidence==LocalVersionConfidence.POSSIBLE}.map{it.media.source to it.media.id}.toSet()
        val rows=(listOf(reference)+bundled.mapNotNull{db.catalog().playableRow(it.media.source,kind,it.media.id)}).distinctBy{it.source to it.id}.filter{it.source in domains}
        val local=rows.associateWith{identities(it)}
        // The opened item comes first at equal certainty, so the user shares what is on screen.
        fun best(from:List<VisibleCatalog>):Pair<VisibleCatalog,LocalIdentity>?=from.flatMap{r->local.getValue(r).map{r to it}}.maxByOrNull{it.second.rank}
        val (anchor,identity)=best(rows.filter{it===reference || (it.source to it.id) !in possible}) ?: best(rows)
            ?: return BundleEvidence(BundleEvidenceState.NO_METADATA)
        // Relations count from the item that carries the identity, not from whichever variant is opened.
        val established=setOf(anchor.source to anchor.id)+index.candidatesFor(crypto.media(anchor),enabled).filter{it.confidence in
            setOf(LocalVersionConfidence.CONFIRMED,LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.POSTER_CONFIRMED)}.map{it.media.source to it.media.id}
        val items=rows.mapNotNull{row->
            val own=local.getValue(row);val equal=own.filter{it.same(identity)}
            if(own.isNotEmpty() && equal.isEmpty())return@mapNotNull null
            // Never give the receiver more certainty than this device has itself.
            if(equal.isEmpty() && ((row.source to row.id) !in established || row.releaseYear?.let{kotlin.math.abs(it-identity.year)>1}==true))return@mapNotNull null
            BundleItem(row,domains.getValue(row.source),if(equal.any{it.manual})KnowledgeEntry.CONFIRMED else KnowledgeEntry.RELATED,identity)
        }
        // Directly confirmed items first when a very large bundle exceeds one bounded exchange.
        return BundleEvidence(BundleEvidenceState.READY,items.sortedBy{if(it.basis==KnowledgeEntry.CONFIRMED)0 else 1}.take(BundleWire.MAX_ITEMS),identity)
    }
    /** A title that is asked for on another device, or the answer to that: no identity and no metadata, only which title. */
    suspend fun exportAway(kind:String,source:String,id:String,type:String,key:ByteArray,namespace:String=AwayWire.NAMESPACE,wide:Boolean=type==AwayWire.WISH):List<KnowledgeEntry>{
        val domains=domains();val own=db.catalog().playableRow(source,kind,id)?.takeIf{it.source in domains} ?: return emptyList()
        // Other versions of the same title help a device that has another provider.
        val rows=(listOf(own)+if(wide)evidence(kind,source,id).items.map{it.row} else emptyList()).distinctBy{it.source to it.id}
        return entries(rows.map{row->BundleItem(row,domains.getValue(row.source),if(row===own)KnowledgeEntry.CONFIRMED else KnowledgeEntry.RELATED,
            LocalIdentity(namespace,type,row.releaseYear?.takeIf{it in 1888..2100} ?: 2000,1))}.take(BundleWire.MAX_ITEMS),Parcel.namespaces.getValue(namespace)(key))
    }
    /** The titles behind received entries, the version that the other device chose first. */
    suspend fun locateAway(entries:List<KnowledgeEntry>,key:ByteArray):List<VisibleCatalog>{
        val found=resolve(entries.map{it.providerToken to it.itemToken}.toSet(),Parcel.namespaces.getValue(entries.map{it.namespace}.distinct().single())(key))
        return entries.sortedBy{if(it.basis==KnowledgeEntry.CONFIRMED)0 else 1}.flatMap{e->found[e.itemToken].orEmpty().filter{it.kind==e.kind}}
    }
    private fun entries(items:List<BundleItem>,key:ByteArray):List<KnowledgeEntry>{
        val tokens=mutableMapOf<String,Pair<String,ProviderIntersection.ItemTokens>?>()
        return items.mapNotNull{item->
            val (provider,maker)=tokens.getOrPut(item.domain){ProviderIntersection.providerToken("https://"+item.domain,key)?.let{it to ProviderIntersection.ItemTokens(it,key)}} ?: return@mapNotNull null
            val portable=portableItem(item.row.kind,item.row.releaseYear ?: 0,item.row.title) ?: return@mapNotNull null
            KnowledgeEntry(provider,maker.token(portable),item.row.kind,item.identity.year,item.basis,item.identity.namespace,item.identity.externalId)
        // Providers list one film several times under the same title and year: one entry covers all of them.
        }.groupBy{it.itemToken}.values.map{same->same.firstOrNull{it.basis==KnowledgeEntry.CONFIRMED} ?: same.first()}
    }

    suspend fun export(kind:String,source:String,id:String,key:ByteArray):List<KnowledgeEntry>{
        KnowledgeBatch.ids(id)?.let{return exportBatch(kind,source,it,key)}
        val e=evidence(kind,source,id)
        return if(e.state==BundleEvidenceState.READY)entries(e.items,key) else emptyList()
    }
    /** Automatic distribution: independent items, each with only its own current identity. */
    private suspend fun exportBatch(kind:String,source:String,ids:List<String>,key:ByteArray):List<KnowledgeEntry>{
        val domain=domains()[source] ?: return emptyList()
        return entries(ids.mapNotNull{id->
            val row=db.catalog().playableRow(source,kind,id) ?: return@mapNotNull null
            val identity=identities(row).maxByOrNull{it.rank} ?: return@mapNotNull null
            BundleItem(row,domain,if(identity.manual)KnowledgeEntry.CONFIRMED else KnowledgeEntry.RELATED,identity)
        },key)
    }
    /** Description and artwork of the shared identity, preferably in the language used on screen. */
    suspend fun content(kind:String,source:String,id:String):KnowledgeContent?{
        val e=evidence(kind,source,id)
        val identity=e.identity?.takeIf{e.state==BundleEvidenceState.READY} ?: return null
        for(l in listOf(language())+metadataLanguages.keys.filter{it!=language()})for(item in e.items){
            val key=locator(item.row).key(l);val saved=cache.readState(key) ?: continue
            if(saved.record.provider==identity.namespace && saved.record.externalId==identity.externalId)
                return KnowledgeContent(l,saved.record,saved.savedAt,ratings?.let{TitleRatings.share(md,it,key)})
        }
        return null
    }

    fun commonProviders(tokens:Set<String>,key:ByteArray):Set<String>{
        require(tokens.size<=BundleWire.MAX_PROVIDERS && tokens.all(ProviderIntersection::validToken))
        val own=domains().values;val keys=listOf(key)+Parcel.namespaces.values.map{it(key)}
        return own.flatMap{domain->keys.mapNotNull{ProviderIntersection.providerToken("https://"+domain,it)}}.toSet().intersect(tokens)
    }

    /** Exact visible local items for received tokens. Full scan: titles never cross the boundary. The
     * located items are kept briefly, so checking overlap and applying need one scan together. */
    private suspend fun locate(items:Set<Pair<String,String>>,key:ByteArray):Map<String,List<Triple<String,String,String>>>{
        val session=java.security.MessageDigest.getInstance("SHA-256").digest(key).toList();val now=android.os.SystemClock.elapsedRealtime()
        located?.takeIf{it.db.get()===db && it.session==session && now-it.at<LOCATED_MS && it.items.containsAll(items)}?.let{return it.found}
        val wanted=items.groupBy({it.first},{it.second}).mapValues{it.value.toHashSet()}
        val hits=mutableMapOf<String,MutableList<Triple<String,String,String>>>()
        for((source,domain) in domains()){
            val provider=ProviderIntersection.providerToken("https://"+domain,key) ?: continue
            val tokens=wanted[provider] ?: continue;val maker=ProviderIntersection.ItemTokens(provider,key)
            for(kind in listOf("MOVIE","SERIES")){
                var after=""
                while(true){
                    currentCoroutineContext().ensureActive()
                    val page=db.catalog().knowledgeRows(source,kind,after,2000)
                    for(row in page){
                        val token=maker.token(portableItem(row.kind,row.releaseYear ?: 0,row.title) ?: continue)
                        if(token in tokens)hits.getOrPut(token){mutableListOf()}.let{if(it.size<MAX_COPIES)it.add(Triple(row.source,row.kind,row.id))}
                    }
                    if(page.size<2000)break
                    after=page.last().id
                }
            }
        }
        located=Located(java.lang.ref.WeakReference(db),session,now,items,hits)
        return hits
    }
    private suspend fun resolve(items:Set<Pair<String,String>>,key:ByteArray):Map<String,List<VisibleCatalog>>{
        if(items.isEmpty())return emptyMap()
        val tokens=items.map{it.second}.toSet()
        return locate(items,key).filterKeys{it in tokens}.mapValues{(_,rows)->
            rows.mapNotNull{(source,kind,id)->db.catalog().playableRow(source,kind,id)}.filter{it.changeToken!=null}
        }.filterValues{it.isNotEmpty()}
    }
    suspend fun overlap(items:Set<Pair<String,String>>,key:ByteArray):Set<String>{
        require(items.size<=BundleWire.MAX_ITEMS)
        // What is not metadata has tokens under a key of its own; the provider token tells which.
        val domains=domains().values;var left=items;val found=mutableSetOf<String>()
        for(own in Parcel.namespaces.values.map{it(key)}){
            val providers=domains.mapNotNull{ProviderIntersection.providerToken("https://"+it,own)}.toSet()
            val (asked,rest)=left.partition{it.first in providers};found+=resolve(asked.toSet(),own).keys;left=rest.toSet()
        }
        return found+resolve(left,key).keys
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

    /** Atomic for all entries, idempotent, and only successful after the durable commit. Counts are
     * per entry; an entry may cover several equal listings of one film. */
    suspend fun apply(entries:List<KnowledgeEntry>,key:ByteArray,push:Boolean=true,content:KnowledgeContent?=null):PeerApplied=applyLock.withLock{
        require(entries.size in 1..BundleWire.MAX_ITEMS)
        require(entries.distinctBy{it.itemToken}.size==entries.size)
        require(!push || entries.map{it.namespace to it.externalId}.distinct().size==1)
        repeat(3){
            val found=resolve(entries.map{it.providerToken to it.itemToken}.toSet(),key)
            val incoming=found.values.flatten().map{it.source to it.id}.toSet()
            val lang=language();val selected=choice()
            val observed=mutableMapOf<String,RememberedMetadataMatch?>()
            val writes=mutableListOf<PeerWrite>();val decisions=mutableListOf<KnowledgeDecisionRow>()
            val accepted=mutableListOf<VisibleCatalog>();val equal=mutableListOf<Pair<VisibleCatalog,KnowledgeEntry>>()
            var applied=0;var same=0;var conflict=0;var rejected=0;var unavailable=0
            for(entry in entries){
                val rows=found[entry.itemToken].orEmpty().filter{it.kind==entry.kind}
                if(rows.isEmpty()){unavailable++;continue}
                val outcomes=rows.map{row->
                    val identity=locator(row)
                    val current=matches(identity);observed.putAll(current)
                    val payloads=metadataLanguages.keys.mapNotNull{cache.readState(identity.key(it))?.record}.map{it.provider to it.externalId}.distinct()
                    val item=itemKey(identity);val decision=decisionKey(item,entry.namespace,entry.externalId)
                    val prior=md.knowledge().decision(decision)
                    val outcome=decidePeerKnowledge(entry,current.values.filterNotNull(),payloads,prior?.status=="REJECTED" || crypto.externalRef(entry.namespace,entry.kind,entry.externalId) in cache.refused(identity),rejectedStreamHasIdentity(row,entry,incoming),push)
                    when(outcome){
                        PeerDecision.SAME->equal+=row to entry
                        PeerDecision.REJECTED->Unit
                        PeerDecision.CONFLICT->if(prior?.status!="PENDING")
                            decisions+=decisionRow(decision,item,"PENDING",identity,entry.year,entry.namespace,entry.externalId)
                        PeerDecision.APPLY,PeerDecision.UPGRADE,PeerDecision.REPLACE->{
                            val origin=if(entry.basis==KnowledgeEntry.CONFIRMED)RememberedMetadataMatch.PEER else RememberedMetadataMatch.PEER_RELATED
                            val replace=outcome==PeerDecision.REPLACE
                            // Correct every language that already has an equal weaker match; otherwise the active one.
                            val languages=metadataLanguages.keys.filter{!replace && current[identity.key(it)]!=null}.ifEmpty{listOf(lang)}
                            for(l in languages){
                                val old=current[identity.key(l)]?.takeIf{!replace}
                                writes+=PeerWrite(identity,l,old?.copy(origin=origin) ?: peerMatch(row,entry,origin,selected),replace)
                            }
                            accepted+=row;equal+=row to entry
                        }
                    }
                    outcome
                }
                when{
                    outcomes.any{it==PeerDecision.CONFLICT}->conflict++
                    outcomes.any{it in setOf(PeerDecision.APPLY,PeerDecision.UPGRADE,PeerDecision.REPLACE)}->applied++
                    outcomes.any{it==PeerDecision.SAME}->same++
                    else->rejected++
                }
            }
            val now=System.currentTimeMillis()
            val audit=listOf("APPLIED" to applied,"SAME" to same,"CONFLICT" to conflict,"REJECTED" to rejected,"UNAVAILABLE" to unavailable)
                .filter{it.second>0}.map{KnowledgeAuditRow(at=now,action="RECEIVE",outcome=it.first,amount=it.second)}
            val committed=(writes.isEmpty() && decisions.isEmpty()) || cache.commitPeers(writes,observed,decisions,audit){
                val scope=domains()
                choice()==selected && accepted.all{row->
                    val live=db.catalog().playableRow(row.source,row.kind,row.id)
                    row.source in scope && live!=null && live.generation==row.generation && live.changeToken==row.changeToken && live.title==row.title
                }
            }
            if(committed){
                if(content!=null)for((row,entry) in equal)describe(row,entry,content,lang,selected)
                refresh(accepted)
                return@withLock PeerApplied(applied,same,conflict,rejected,unavailable)
            }
        }
        error("Local evidence kept changing")
    }
    private fun peerMatch(row:VisibleCatalog,entry:KnowledgeEntry,origin:String,selected:ExtensionChoice?)=RememberedMetadataMatch(
        selected?.component?.flattenToString() ?: RememberedMetadataMatch.PEER_COMPONENT,
        selected?.fingerprint ?: RememberedMetadataMatch.PEER_COMPONENT,entry.namespace,entry.externalId,
        mediaIdentity(row.kind,row.title,row.releaseDate).title.take(200),row.kind,entry.year,row.releaseYear,origin)
    /** Shows the received description and artwork directly, also without a metadata add-on. A text in
     * another language or an own description is not touched; failure leaves only the identity. */
    private suspend fun describe(row:VisibleCatalog,entry:KnowledgeEntry,content:KnowledgeContent,lang:String,selected:ExtensionChoice?){
        val record=content.record
        if(content.language!=lang || record.provider!=entry.namespace || record.externalId!=entry.externalId || record.kind!=row.kind)return
        runCatching{
            val identity=locator(row);val key=identity.key(lang)
            suspend fun scores(){content.scores?.let{s->ratings?.let{TitleRatings.receive(md,it,key,s)}}}
            cache.readState(key)?.let{if(it.record.provider==record.provider && it.record.externalId==record.externalId)scores();return}
            // The time on which the source delivered it, not the time on which it arrived here.
            val now=System.currentTimeMillis();val delivered=minOf(content.fetchedAt ?: now,now)
            if(delivered<now-MetadataRetention.KEEP)return
            val match=cache.match(key)
            if(match!=null && (match.provider!=record.provider || match.externalId!=record.externalId))return
            val stored=cache.save(key,record,now=delivered,identity=identity,language=lang,expectedMatch=match,requireUnchanged=true,
                match=match ?: peerMatch(row,entry,if(entry.basis==KnowledgeEntry.CONFIRMED)RememberedMetadataMatch.PEER else RememberedMetadataMatch.PEER_RELATED,selected))
            if(stored)scores()
        }.onFailure{if(it is kotlinx.coroutines.CancellationException)throw it}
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
        val row=db.catalog().playableRow(c.identity.source,c.identity.kind,c.identity.id)?.takeIf{locator(it)==c.identity} ?: return false
        val selected=choice()
        val match=RememberedMetadataMatch(selected?.component?.flattenToString() ?: RememberedMetadataMatch.PEER_COMPONENT,
            selected?.fingerprint ?: RememberedMetadataMatch.PEER_COMPONENT,c.namespace,c.externalId,
            mediaIdentity(row.kind,row.title,row.releaseDate).title.take(200),row.kind,c.year,row.releaseYear,"MANUAL")
        cache.replaceByUser(c.identity,language(),match,decisionRow(c.key,itemKey(c.identity),"ACCEPTED",c.identity,c.year,c.namespace,c.externalId))
        refresh(listOf(row))
        return true
    }
    private class Located(val db:java.lang.ref.WeakReference<CatalogDb>,val session:List<Byte>,val at:Long,
        val items:Set<Pair<String,String>>,val found:Map<String,List<Triple<String,String,String>>>)
    companion object{
        private const val LOCATED_MS=60_000L
        /** Equal listings of one film that one received entry may cover. */
        const val MAX_COPIES=8
        @Volatile private var located:Located?=null
        private val applyLock=Mutex()
        fun open(context:Context):BundleKnowledge{
            val app=context.applicationContext;val store=Store(app)
            return BundleKnowledge(CatalogDb.open(app),MetadataCacheDb.get(app),store.catalogCrypto(),{store.sources()},
                {MetadataPreferences(app).language()},{ExtensionPreference(app).read()},{ResourcePreferences(app).posterMode()},RatingPreferences(app))
        }
    }
}
