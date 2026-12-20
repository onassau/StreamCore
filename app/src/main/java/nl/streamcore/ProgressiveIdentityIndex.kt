package nl.streamcore

import androidx.room.withTransaction
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

internal class ProgressiveIdentityIndex(private val db:CatalogDb,private val metadata:MetadataCacheDb,
    private val crypto:CatalogCrypto,private val posterMode:()->Int={0}){
    private val dao=db.identityIndex()
    companion object{const val ALGORITHM=4;const val MAX_BUCKET=256;const val MAX_ROWS=100_000}
    private fun rowKey(r:VisibleCatalog)=stableId("identity-member",r.source,r.kind,r.id)
    private fun locator(r:VisibleCatalog)=MetadataFilterIdentity(r.source,r.id,r.title,r.kind,r.releaseDate)
    private data class Approved(val token:String,val verified:String?,val year:Int?)
    private data class Snapshot(val evidence:String,val rows:List<VisibleCatalog>,
        val items:List<IdentityEvidence>,val oversized:Boolean,val reviews:List<LogicalReview> = emptyList(),val edges:List<ReviewEdge> = emptyList(),val posters:Map<String,PosterFingerprint> = emptyMap(),val mode:Int=0)
    private fun remember(r:MetadataMatchRow,kind:String,year:Int?):Approved{
        val value= requireNotNull(RememberedMetadataMatch.decode(crypto.open("metadata-match:"+r.key,r.sealed)))
        require(value.kind==kind && value.sourceYear==year)
        return Approved(crypto.identityToken("approved",value.provider,value.externalId),
            crypto.identityToken("verified",value.component,value.fingerprint,value.provider,value.externalId),value.year)
    }
    private fun legacy(r:MetadataCacheRow,kind:String):Approved{
        val j=JSONObject(crypto.open("metadata:"+r.key,r.sealed))
        require(j.getString("kind")==kind)
        val provider=j.getString("provider");val id=j.getString("externalId")
        require(provider.length in 1..100 && id.length in 1..128)
        val year=j.optInt("year").takeIf{it in 1800..2199}
        return Approved(crypto.identityToken("approved",provider,id),null,year)
    }
    private suspend fun snapshot(kind:String,title:String,sources:List<String>):Snapshot{
        val rows=if(sources.isEmpty())emptyList() else dao.candidates(kind,title,sources)
        if(rows.size>MAX_BUCKET)return Snapshot("oversized",rows,emptyList(),true)
        val keys=rows.associate{r->rowKey(r) to metadataLanguages.keys.map{locator(r).key(it)}}
        // Decode inside one coherent transaction but retain only small opaque evidence.
        // Old cache records can contain images; never accumulate their BLOBs across batches.
        val sourceYears=rows.flatMap{r->keys.getValue(rowKey(r)).map{k->k to r.releaseYear}}.toMap()
        val (approvalsByKey,invalidKeys)=metadata.withTransaction{
            val found=mutableMapOf<String,Approved>()
            val invalid=mutableSetOf<String>()
            for(batch in keys.values.flatten().distinct().chunked(128)){
                currentCoroutineContext().ensureActive()
                val remembered=metadata.cache().matches(batch)
                for(row in remembered){
                    try{found[row.key]=remember(row,kind,sourceYears[row.key])}
                    catch(_:Exception){invalid.add(row.key)}
                }
                val matched=remembered.map{it.key}.toSet()
                for(small in batch.filter{it !in matched}.chunked(8)){
                    currentCoroutineContext().ensureActive()
                    for(row in metadata.cache().evidenceRecords(small)){
                        try{found[row.key]=legacy(row,kind)}
                        catch(_:Exception){invalid.add(row.key)}
                    }
                }
            }
            found to invalid
        }
        val items=rows.map{r->
            currentCoroutineContext().ensureActive()
            val key=rowKey(r)
            var uncertain=false
            // A null indexed year can mean a genuine unknown OR conflicting release evidence.
            if(r.releaseYear==null)uncertain=runCatching{crypto.media(r).identity().conflict}.getOrDefault(true)
            val memberKeys=keys.getValue(key)
            if(memberKeys.any{it in invalidKeys})uncertain=true
            val approvals=memberKeys.mapNotNull{approvalsByKey[it]}
            val tokens=approvals.map{it.token}.distinct()
            val namespaces=approvals.mapNotNull{it.verified}.distinct()
            val years=approvals.mapNotNull{it.year}.distinct()
            if(tokens.size>1 || namespaces.size>1 || years.size>1)uncertain=true
            IdentityEvidence(key,r.releaseYear,tokens.singleOrNull(),namespaces.singleOrNull(),
                years.singleOrNull(),uncertain)
        }
        val reviews=dao.reviews(kind,title)
        val rowByKey=rows.associateBy(::rowKey);val itemByKey=items.associateBy{it.key}
        val edges=reviews.mapNotNull{review->
            val a=rowByKey[review.leftKey] ?: return@mapNotNull null
            val b=rowByKey[review.rightKey] ?: return@mapNotNull null
            val ea=itemByKey.getValue(review.leftKey);val eb=itemByKey.getValue(review.rightKey)
            val same=review.leftEvidence==reviewEvidence(a,ea) && review.rightEvidence==reviewEvidence(b,eb)
            ReviewEdge(review.leftKey,review.rightKey,if(same)review.decision else "REVIEW_REQUIRED")
        }.sortedWith(compareBy<ReviewEdge>{it.left}.thenBy{it.right})
        val mode=posterMode()
        val posters=if(mode==0)emptyMap() else rows.mapNotNull{r->
            PosterEvidence.read(db,crypto,r)?.let{rowKey(r) to it}
        }.toMap()
        val signature=stableId("pmii",ALGORITHM.toString(),kind,title,mode.toString(),*rows.zip(items).map{(r,e)->
            stableId(e.key,r.title,r.releaseDate.toString(),e.year.toString(),e.approved.orEmpty(),
                e.verified.orEmpty(),e.approvedYear.toString(),e.uncertain.toString())
        }.plus(edges.map{stableId(it.left,it.right,it.decision)}).plus(posters.map{(k,v)->crypto.identityToken("visual",k,v.encode())}).toTypedArray())
        return Snapshot(signature,rows,items,false,reviews,edges,posters,mode)
    }
    private fun groups(s:Snapshot):List<IdentityGroup>{
        val base=reviewedGroups(s.items,s.edges)
        return if(s.mode==PosterMatching.AUTO)posterGroups(s.items,s.edges,s.posters,base) else base
    }
    /** Persist only changed evidence; generation itself is not identity. Caller serializes writers. */
    suspend fun process(task:PendingIdentity,sources:List<String>,budget:IndexBudget?=null):Boolean=IdentityPublication.read{session->processLocked(task,sources,session,budget)}
    private suspend fun processLocked(task:PendingIdentity,sources:List<String>,session:String,budget:IndexBudget?):Boolean{
        val stamp=dao.activeStamp()
        val s=snapshot(task.kind,task.identityTitle,sources)
        val previous=dao.checkpoint(task.kind,task.identityTitle)
        val groups=if(s.oversized || previous?.let{it.evidence==s.evidence && it.algorithm==ALGORITHM && it.related==0}==true)emptyList() else groups(s)
        val lookup=s.rows.associateBy(::rowKey)
        val members=groups.flatMap{g->
            val id=stableId("logical-v1",task.kind,task.identityTitle,g.discriminator)
            g.keys.map{k->val row=lookup.getValue(k)
                LogicalMember(row.source,row.id,row.kind,task.identityTitle,id,g.confidence,s.evidence)}
        }
        val growth=estimatedBucketGrowth(task,members,stamp)
        return db.withTransaction{
            // Confirm active catalog evidence has not changed since the metadata snapshot.
            val current=if(sources.isEmpty())emptyList() else dao.candidates(task.kind,task.identityTitle,sources)
            fun fingerprints(rows:List<VisibleCatalog>)=rows.map{listOf(it.source,it.id,it.kind,it.title,it.releaseDate,it.releaseYear,it.generation)}
            if(posterMode()!=s.mode || dao.activeStamp()!=stamp || fingerprints(current)!=fingerprints(s.rows))return@withTransaction false
            if(budget!=null && s.rows.isNotEmpty() && previous==null && !budget.allows(growth))return@withTransaction false
            val priorPublication=dao.publication(task.kind,task.identityTitle)
            if(budget!=null && previous!=null && (members.size>previous.related || (members.isNotEmpty() && priorPublication==null)) && !budget.allows(growth)){
                // Unsafe old links cannot stay published just because expansion is paused.
                dao.unpublish(task.kind,task.identityTitle)
                return@withTransaction false
            }
            if(s.rows.isEmpty()){
                dao.removeBucketMembers(task.kind,task.identityTitle);dao.removeCheckpoint(task.kind,task.identityTitle);dao.unpublish(task.kind,task.identityTitle)
            }else if(previous==null || previous.evidence!=s.evidence || previous.algorithm!=ALGORITHM || dao.members(task.kind,task.identityTitle).size!=members.size){
                if(previous==null && dao.bucketCount()>=MAX_ROWS)return@withTransaction false
                val old=dao.members(task.kind,task.identityTitle)
                if(dao.memberCount()-old.size+members.size>MAX_ROWS)return@withTransaction false
                dao.removeBucketMembers(task.kind,task.identityTitle)
                if(members.isNotEmpty())dao.putMembers(members)
                dao.saveCheckpoint(LogicalMediaCheckpoint(task.kind,task.identityTitle,s.evidence,ALGORITHM,
                    s.rows.size.coerceAtMost(MAX_BUCKET),members.size,System.currentTimeMillis(),s.oversized))
            }
            if(s.rows.isNotEmpty() && members.isNotEmpty()){
                val publication=LogicalPublication(task.kind,task.identityTitle,s.evidence,session,stamp,identitySourceScope(sources))
                val oldPublication=dao.publication(task.kind,task.identityTitle)
                if(oldPublication?.copy(publishedAt=0L)!=publication)dao.publish(publication.copy(publishedAt=android.os.SystemClock.elapsedRealtimeNanos()))
            }else dao.unpublish(task.kind,task.identityTitle)
            dao.complete(task.kind,task.identityTitle)
            if(s.rows.isNotEmpty() && (previous==null || members.size>previous.related || (members.isNotEmpty() && priorPublication==null)))budget?.charge(growth)
            true
        }
    }
    /** Consumers must call this or equivalent evidence validation before using persisted relations. */
    suspend fun validatedMembers(kind:String,title:String,sources:List<String>):List<LogicalMember>{
        val saved=dao.checkpoint(kind,title) ?: return emptyList()
        if(saved.algorithm!=ALGORITHM || saved.oversized)return emptyList()
        val current=snapshot(kind,title,sources)
        if(current.oversized || current.evidence!=saved.evidence)return emptyList()
        val members=dao.members(kind,title)
        return members.takeIf{it.size==saved.related && it.all{m->m.evidence==saved.evidence}} ?: emptyList()
    }

    private fun reviewEvidence(row:VisibleCatalog,e:IdentityEvidence)=crypto.identityToken("review-v1",e.key,
        row.title,row.releaseDate.toString(),e.year.toString(),e.approved.orEmpty(),e.verified.orEmpty(),
        e.approvedYear.toString(),e.uncertain.toString())
    private fun mediaKey(m:Media)=stableId("identity-member",m.source,m.kind.name,m.id)
    /** Re-read whole title bucket, never infer a conflict-free pair from only one language. */
    suspend fun candidatesFor(reference:Media,sources:List<String>):List<LocalStreamVersion> = IdentityPublication.read{
        val kind=reference.kind.name;val title=reference.identity().key
        val s=snapshot(kind,title,sources)
        if(s.oversized)return@read emptyList()
        val byKey=s.items.associateBy{it.key}
        val key=mediaKey(reference);val first=byKey[key] ?: return@read emptyList()
        val visible=dao.visibleKeys(kind,title,sources).toSet()
        if(PhysicalCatalogKey(reference.source,reference.id) !in visible)return@read emptyList()
        val groups=groups(s)
        val sameGroup=groups.find{key in it.keys}
        // An extended poster component never relabels the original human/verified links.
        val anchoredGroup=if(sameGroup?.confidence=="POSTER_CONFIRMED")
            reviewedGroups(s.items,s.edges).find{key in it.keys && it.confidence!="PROVISIONAL"} else sameGroup
        s.rows.mapNotNull{row->
            val other=rowKey(row)
            if(other==key || PhysicalCatalogKey(row.source,row.id) !in visible)return@mapNotNull null
            val evidence=byKey.getValue(other)
            val decision=s.edges.find{setOf(it.left,it.right)==setOf(key,other)}?.decision
            val confidence=when{
                decision=="REJECT"->LocalVersionConfidence.REJECTED
                decision=="REVIEW_REQUIRED"->LocalVersionConfidence.REVIEW_REQUIRED
                !pairCompatible(first,evidence)->return@mapNotNull null
                anchoredGroup?.keys?.contains(other)==true && anchoredGroup.confidence=="USER_CONFIRMED"->LocalVersionConfidence.USER_CONFIRMED
                anchoredGroup?.keys?.contains(other)==true && anchoredGroup.confidence=="CONFIRMED"->LocalVersionConfidence.CONFIRMED
                sameGroup?.keys?.contains(other)==true && sameGroup.confidence=="POSTER_CONFIRMED"->LocalVersionConfidence.POSTER_CONFIRMED
                decision=="CONFIRM"->LocalVersionConfidence.REVIEW_REQUIRED
                else->LocalVersionConfidence.POSSIBLE
            }
            val candidate=runCatching{crypto.media(row)}.getOrNull() ?: return@mapNotNull null
            val imageMatch=if(s.mode==0)null else s.posters[key]?.let{a->s.posters[other]?.let{b->when{
                PosterMatching.strong(a,b)->"Sterke poster-overeenkomst"
                PosterMatching.possible(a,b)->"Mogelijke poster-overeenkomst"
                else->"Poster vergeleken · geen sterke overeenkomst"
            }}} ?: if(s.mode!=0)"Posterbewijs nog niet beschikbaar" else null
            LocalStreamVersion(candidate,confidence,reviewAllowed=pairCompatible(first,evidence),posterHint=imageMatch)
        }
    }
    /** Read actual decisions, including candidates filtered out by conflicting evidence. */
    suspend fun explainMatching(reference:Media,sources:List<String>):List<String> = IdentityPublication.read{
        val s=snapshot(reference.kind.name,reference.identity().key,sources)
        if(s.oversized)return@read listOf("Titelgroep te groot voor automatische beoordeling")
        val key=mediaKey(reference)
        val first=s.items.find{it.key==key} ?: return@read listOf("Referentie niet meer beschikbaar")
        val groups=groups(s)
        val same=groups.find{key in it.keys}
        val visible=dao.visibleKeys(reference.kind.name,reference.identity().key,sources).toSet()
        val rows=s.rows.filter{rowKey(it)!=key && PhysicalCatalogKey(it.source,it.id) in visible}
        listOf(when(s.mode){0->"Automatische posterherkenning staat uit";1->"Observeren: geen automatische groepswijzigingen";else->"Automatische posterherkenning staat aan"})+
            rows.take(24).map{row->
                val other=rowKey(row);val item=s.items.first{it.key==other}
                val edge=s.edges.find{setOf(it.left,it.right)==setOf(key,other)}
                val a=s.posters[key];val b=s.posters[other]
                val reason=when{
                    edge?.decision=="REJECT"->"Eerder afgewezen"
                    edge?.decision=="REVIEW_REQUIRED"->"Eerdere beslissing vereist herbeoordeling"
                    !pairCompatible(first,item)->"Tegenstrijdig releasejaar, metadata-ID of onzekere identiteit"
                    same?.keys?.contains(other)==true && same.confidence!="PROVISIONAL"->"Bevestigd"
                    s.mode!=PosterMatching.AUTO->"Geen automatische bevestiging in deze modus"
                    a==null || b==null->"Posterbewijs ontbreekt"
                    !PosterMatching.possible(a,b)->"Geen voldoende poster-overeenkomst"
                    else->"Overige groepsleden: conflict of geen directe gemeenschappelijke referentie"
                }
                row.title.take(100)+": "+reason
            }+if(rows.size>24)listOf("Meer kandidaten: "+(rows.size-24)) else emptyList()
    }

    /** Caller holds the publication lease; revalidate the exact current physical rows and group. */
    suspend fun canInheritMetadataLocked(reference:Media,target:Media,sources:List<String>):Boolean{
        if(reference.kind!=target.kind || reference.identity().key!=target.identity().key || posterMode()!=PosterMatching.AUTO)return false
        val s=snapshot(reference.kind.name,reference.identity().key,sources)
        if(s.oversized)return false
        val a=mediaKey(reference);val b=mediaKey(target)
        val rowA=s.rows.find{rowKey(it)==a} ?: return false
        val rowB=s.rows.find{rowKey(it)==b} ?: return false
        if(crypto.media(rowA).let{posterLocator(crypto,it)}!=posterLocator(crypto,reference) ||
            crypto.media(rowB).let{posterLocator(crypto,it)}!=posterLocator(crypto,target))return false
        val visible=dao.visibleKeys(reference.kind.name,reference.identity().key,sources).toSet()
        if(PhysicalCatalogKey(reference.source,reference.id) !in visible || PhysicalCatalogKey(target.source,target.id) !in visible)return false
        return groups(s).any{a in it.keys && b in it.keys && it.confidence=="POSTER_CONFIRMED"}
    }

    /** Explicit local decisions, not a transfer of an external metadata identity. */
    suspend fun review(reference:Media,candidate:Media,sources:List<String>,decision:String){
        require(decision in setOf("CONFIRM","REJECT","RESET"))
        require(reference.kind==candidate.kind && reference.identity().key==candidate.identity().key)
        val kind=reference.kind.name;val title=reference.identity().key
        IdentityPublication.mutateScoped{_ ->
            val stamp=dao.activeStamp()
            val s=snapshot(kind,title,sources)
            require(!s.oversized)
            val keys=listOf(mediaKey(reference),mediaKey(candidate)).sorted()
            require(keys[0]!=keys[1])
            val a=s.rows.first{rowKey(it)==keys[0]};val b=s.rows.first{rowKey(it)==keys[1]}
            val ea=s.items.first{it.key==keys[0]};val eb=s.items.first{it.key==keys[1]}
            require(decision!="CONFIRM" || pairCompatible(ea,eb)){"Tegenstrijdige matchgegevens"}
            db.withTransaction{
                require(dao.activeStamp()==stamp){"Catalogus gewijzigd"}
                val visible=dao.visibleKeys(kind,title,sources).toSet()
                require(PhysicalCatalogKey(a.source,a.id) in visible && PhysicalCatalogKey(b.source,b.id) in visible)
                if(decision=="RESET")dao.removeReview(kind,title,keys[0],keys[1])
                else{
                    require(s.reviews.any{it.leftKey==keys[0]&&it.rightKey==keys[1]} || dao.reviewCount()<MAX_ROWS)
                    dao.putReview(LogicalReview(kind,title,keys[0],keys[1],a.source,b.source,reviewEvidence(a,ea),reviewEvidence(b,eb),decision))
                }
                dao.unpublish(kind,title)
                dao.putPending(listOf(PendingIdentity(kind,title,2,System.currentTimeMillis())));dao.trimQueue()
            }
        }
        // Immediate local revalidation even if the foreground runner is disabled.
        process(PendingIdentity(kind,title,2,System.currentTimeMillis()),sources)
    }
    suspend fun prune()=db.withTransaction{
        dao.pruneMissingMembers();dao.pruneEmptyBuckets();dao.pruneEmptyQueue();dao.prunePublications();dao.prunePosters()
    }
}
