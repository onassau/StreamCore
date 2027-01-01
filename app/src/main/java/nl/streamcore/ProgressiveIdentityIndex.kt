package nl.streamcore

import androidx.room.withTransaction
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

internal class ProgressiveIdentityIndex(private val db:CatalogDb,private val metadata:MetadataCacheDb,
    private val crypto:CatalogCrypto,private val reconciliationChoice:()->ExtensionChoice?={null},private val posterMode:()->Int={0}){
    private val dao=db.identityIndex()
    companion object{
        /**
         * What an identifier is, whoever vouched for it. The release and the test version of an extension, a version with another key
         * and a paired device all mean the same title with the same provider and identifier. A match is only stored for an extension
         * that the user chose or a device that the user paired, and which of those it was stays with the match.
         */
        private fun verified(crypto:CatalogCrypto,m:RememberedMetadataMatch)=crypto.identityToken("verified",m.provider,m.externalId)
        /** The name of a bundle until build 167, when the extension was part of it: what the user kept under it is found again. */
        fun earlierLogicalId(crypto:CatalogCrypto,m:RememberedMetadataMatch):String?=(m.sourceYear ?: m.year)?.let{year->
            "canonical:"+stableId("canonical-v2",crypto.identityToken("verified",m.component,m.fingerprint,m.provider,m.externalId),year.toString())}
        const val ALGORITHM=8;const val MAX_BUCKET=256;const val MAX_ROWS=100_000}
    private fun rowKey(r:VisibleCatalog)=stableId("identity-member",r.source,r.kind,r.id)
    private fun locator(r:VisibleCatalog)=MetadataFilterIdentity(r.source,r.id,r.title,r.kind,r.releaseDate)
    private data class Approved(val token:String,val verified:String?,val year:Int?,val soft:Boolean=false,val ref:String?=null)
    private data class Snapshot(val evidence:String,val rows:List<VisibleCatalog>,
        val items:List<IdentityEvidence>,val oversized:Boolean,val reviews:List<LogicalReview> = emptyList(),val edges:List<ReviewEdge> = emptyList(),val posters:Map<String,PosterFingerprint> = emptyMap(),val mode:Int=0,val hardItems:List<IdentityEvidence> = items,val copies:List<List<String>> = emptyList())
    private fun remember(r:MetadataMatchRow,kind:String,year:Int?,named:Boolean):Approved{
        val value= requireNotNull(RememberedMetadataMatch.decode(crypto.open("metadata-match:"+r.key,r.sealed)))
        require(value.kind==kind && value.sourceYear==year)
        return Approved(crypto.identityToken("approved",value.provider,value.externalId),
            verified(crypto,value),value.year,!value.isProtected,if(named)crypto.externalRef(value.provider,kind,value.externalId) else null)
    }
    private fun legacy(r:MetadataCacheRow,kind:String,named:Boolean):Approved{
        val j=JSONObject(openMetadata(crypto,r.key,r.sealed))
        require(j.getString("kind")==kind)
        val provider=j.getString("provider");val id=j.getString("externalId")
        require(provider.length in 1..100 && id.length in 1..128)
        val year=j.optInt("year").takeIf{it in 1800..2199}
        return Approved(crypto.identityToken("approved",provider,id),null,year,ref=if(named)crypto.externalRef(provider,kind,id) else null)
    }
    private suspend fun snapshot(kind:String,title:String,sources:List<String>):Snapshot{
        val rows=if(sources.isEmpty())emptyList() else dao.candidates(kind,title,sources)
        if(rows.size>MAX_BUCKET)return Snapshot("oversized",rows,emptyList(),true)
        val keys=rows.associate{r->rowKey(r) to metadataLanguages.keys.map{locator(r).key(it)}}
        val refusals=if(rows.isEmpty())emptyMap() else db.collections().refusals(sources,rows.map{it.id}.distinct()).filter{it.identityTitle==title}
            .groupBy({PhysicalCatalogKey(it.source,it.id)},{it.ref})
        val named=refusals.isNotEmpty()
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
                    try{
                        val match= requireNotNull(RememberedMetadataMatch.decode(crypto.open("metadata-match:"+row.key,row.sealed)))
                        if(!match.derived)found[row.key]=remember(row,kind,sourceYears[row.key],named)
                    }
                    catch(_:Exception){invalid.add(row.key)}
                }
                val matched=remembered.map{it.key}.toSet()
                for(small in batch.filter{it !in matched}.chunked(8)){
                    currentCoroutineContext().ensureActive()
                    for(row in metadata.cache().evidenceRecords(small)){
                        try{found[row.key]=legacy(row,kind,named)}
                        catch(_:Exception){invalid.add(row.key)}
                    }
                }
            }
            found to invalid
        }
        val tokenOf=if(named)approvalsByKey.values.filter{it.ref!=null}.associate{it.ref!! to it.token} else emptyMap()
        fun evidence(hardOnly:Boolean)=rows.map{r->
            val key=rowKey(r)
            var uncertain=false
            // A null indexed year can mean a genuine unknown OR conflicting release evidence.
            if(r.releaseYear==null)uncertain=runCatching{crypto.media(r).identity().conflict}.getOrDefault(true)
            val memberKeys=keys.getValue(key)
            if(memberKeys.any{it in invalidKeys})uncertain=true
            val approvals=memberKeys.mapNotNull{approvalsByKey[it]}.filter{!hardOnly || !it.soft}
            val tokens=approvals.map{it.token}.distinct()
            val namespaces=approvals.mapNotNull{it.verified}.distinct()
            val years=approvals.mapNotNull{it.year}.distinct()
            if(tokens.size>1 || namespaces.size>1 || years.size>1)uncertain=true
            IdentityEvidence(key,r.releaseYear,tokens.singleOrNull(),namespaces.singleOrNull(),
                years.singleOrNull(),uncertain,refusals[PhysicalCatalogKey(r.source,r.id)].orEmpty().mapNotNull{tokenOf[it]}.toSet())
        }
        val items=evidence(false)
        val hardItems=evidence(true)
        val reviews=dao.reviews(kind,title)
        val rowByKey=rows.associateBy(::rowKey);val itemByKey=items.associateBy{it.key}
        val edges=reviews.mapNotNull{review->
            val a=rowByKey[review.leftKey] ?: return@mapNotNull null
            val b=rowByKey[review.rightKey] ?: return@mapNotNull null
            val ea=itemByKey.getValue(review.leftKey);val eb=itemByKey.getValue(review.rightKey)
            val same=review.leftEvidence==reviewEvidence(a,ea) && review.rightEvidence==reviewEvidence(b,eb) ||
                review.leftEvidence==physicalReviewEvidence(a) && review.rightEvidence==physicalReviewEvidence(b)
            ReviewEdge(review.leftKey,review.rightKey,if(same)review.decision else "REVIEW_REQUIRED")
        }.sortedWith(compareBy<ReviewEdge>{it.left}.thenBy{it.right})
        val mode=posterMode()
        val posters=if(mode==0)emptyMap() else rows.mapNotNull{r->
            PosterEvidence.read(db,crypto,r)?.let{rowKey(r) to it}
        }.toMap()
        val copies=accountCopies(kind,rows)
        val signature=stableId("pmii",ALGORITHM.toString(),kind,title,mode.toString(),*rows.zip(items).map{(r,e)->
            stableId(e.key,r.title,r.releaseDate.toString(),e.year.toString(),e.approved.orEmpty(),
                e.verified.orEmpty(),e.approvedYear.toString(),e.uncertain.toString())
        }.plus(edges.map{stableId(it.left,it.right,it.decision)}).plus(posters.map{(k,v)->crypto.identityToken("visual",k,v.encode())})
            .plus(copies.map{stableId("account",*it.toTypedArray())})
            .plus(items.filter{it.refused.isNotEmpty()}.map{stableId("refused",it.key,*it.refused.sorted().toTypedArray())}).toTypedArray())
        return Snapshot(signature,rows,items,false,reviews,edges,posters,mode,hardItems,copies)
    }
    /** Addresses are opened only when a title comes from more than one source, and only their comparison leaves this function. */
    private fun accountCopies(kind:String,rows:List<VisibleCatalog>):List<List<String>>{
        if(kind!=MediaKind.MOVIE.name || rows.distinctBy{it.source}.size<2)return emptyList()
        return rows.mapNotNull{r->streamFile(runCatching{crypto.media(r).url}.getOrDefault(""))?.let{Triple(it.host,it.prefix,it.name) to r}}
            .groupBy({it.first},{it.second}).values.filter{same->same.distinctBy{it.source}.size>1}.map{same->same.map(::rowKey).sorted()}.sortedBy{it.first()}
    }
    private fun groups(s:Snapshot):List<IdentityGroup>{
        val base=reviewedGroups(s.items,s.edges)
        return accountGroups(s.items,s.edges,s.copies,if(s.mode==PosterMatching.AUTO)posterGroups(s.items,s.edges,s.posters,base) else base)
    }
    private fun canonicalUnits(s:Snapshot):List<Pair<IdentityGroup,String?>>{
        if(s.oversized)return emptyList()
        val base=groups(s)
        val used=base.flatMap{it.keys}.toSet()
        val items=s.items.associateBy{it.key}
        val units=base+s.items.filter{it.key !in used}.map{IdentityGroup(listOf(it.key),"CONFIRMED","single:"+it.key)}
        return units.mapNotNull{g->
            val evidence=g.keys.map{items.getValue(it)}
            val year=evidence.mapNotNull{it.effectiveYear}.distinct().singleOrNull()
            // A conflicting independent ID at the same local title/year must not escape
            // the local rejection simply by joining a translated title elsewhere.
            val competition=s.items.any{outside->outside.key !in g.keys && outside.verified!=null &&
                (outside.effectiveYear==null || year==outside.effectiveYear) &&
                evidence.any{inside->inside.verified!=null && inside.verified!=outside.verified && inside.approved !in outside.refused}}
            // A provisional group is one card already: same title, same year, one identifier. It then stands with the other titles
            // of that identifier too. Its members keep their confidence, so nothing here becomes a stream to switch to.
            val canonical=if(competition) null
                else canonicalIdentity(evidence,s.edges)?.let{"canonical:"+it}
            if(g.keys.size==1 && canonical==null)null else g to canonical
        }
    }

    private fun physicalReviewEvidence(row:VisibleCatalog)="v2:"+crypto.identityToken("review-physical",rowKey(row),
        row.title,row.releaseDate.toString(),row.releaseYear.toString(),posterLocator(crypto,crypto.media(row)))

    /** Reconcile from independent direct evidence, not from already inherited cache copies.
     * The caller owns the catalog gate; the publication lease covers snapshot, mutation and CAS. */
    private suspend fun reconcile(task:PendingIdentity,sources:List<String>,choice:ExtensionChoice,lease:()->Unit):Boolean{
        val s=snapshot(task.kind,task.identityTitle,sources)
        if(s.oversized || s.mode!=PosterMatching.AUTO)return false
        val cache=MetadataCache(metadata,crypto,db)
        val rows=s.rows.associateBy(::rowKey)
        val hardGroups=posterGroups(s.hardItems,s.edges,s.posters,reviewedGroups(s.hardItems,s.edges))
            .filter{it.confidence!="PROVISIONAL"}
        val confirmed=groups(s).filter{it.confidence!="PROVISIONAL"}
        var writes=0
        var more=false
        // Retain already valid legacy reviews when upgrading their evidence format.
        for(review in s.reviews){
            val edge=s.edges.firstOrNull{it.left==review.leftKey && it.right==review.rightKey}
            if(edge?.decision==review.decision && !review.leftEvidence.startsWith("v2:")){
                val a=rows.getValue(review.leftKey);val b=rows.getValue(review.rightKey)
                dao.putReview(review.copy(leftEvidence=physicalReviewEvidence(a),rightEvidence=physicalReviewEvidence(b)))
            }
        }
        // A single trusted identity is selected across ALL metadata languages. Localized
        // payloads are copied only within the same language; durable ID is language independent.
        val matches=mutableMapOf<Pair<String,String>,RememberedMetadataMatch>()
        for((member,row) in rows)for(language in metadataLanguages.keys){
            currentCoroutineContext().ensureActive()
            val match=cache.match(locator(row).key(language)) ?: continue
            if(match.trusted(choice) && match.sourceYear==row.releaseYear)matches[member to language]=match
        }
        fun token(match:RememberedMetadataMatch)=crypto.identityToken("canonical",match.provider,match.externalId,match.year.toString())
        val desired=mutableMapOf<String,Pair<IdentityGroup,RememberedMetadataMatch>>()
        for(group in (hardGroups+confirmed).distinctBy{it.keys}){
            val votes=matches.mapNotNull{(key,match)->
                val member=key.first
                if(member !in group.keys || match.year==null ||
                    group.keys.any{other->rows.getValue(other).releaseYear?.let{it!=match.year}==true})null
                else CanonicalVote(member,rows.getValue(member).source,token(match),match.origin)
            }
            val winner=canonicalWinner(votes) ?: continue
            val anchor=matches.entries.firstOrNull{(key,match)->key.first in group.keys && !match.derived && token(match)==winner}?.value ?: continue
            for(member in group.keys)desired.putIfAbsent(member,group to anchor)
        }
        for(language in metadataLanguages.keys){
            for((key,row) in rows){
                currentCoroutineContext().ensureActive()
                val physical=locator(row);val target=physical.key(language)
                val old=cache.match(target)
                val want=desired[key]
                if(want==null){
                    if(old?.derived!=true || !old.trusted(choice))continue
                    // A derived match cannot survive an unsupported split/rejection.
                    dao.unpublish(task.kind,task.identityTitle)
                    if(writes>=8){more=true;continue}
                    metadata.withTransaction{metadata.cache().remove(target);metadata.cache().removeMatch(target)}
                    metadata.known.forget(target)
                    writes++
                    continue
                }
                if(old?.isProtected==true || (old!=null && !old.trusted(choice)))continue
                val (group,match)=want
                // Background evaluation may only replace received knowledge on local human evidence.
                if(old?.peer==true && !match.isProtected)continue
                if(old!=null && token(old)==token(match) && !old.derived)continue
                val retained=cache.readState(target)
                if(old==null && retained!=null)continue // legacy payload without provenance
                val replacement=match.copy(sourceYear=row.releaseYear,origin="DERIVED")
                var fresh:CachedMetadata?=null
                for(member in group.keys){
                    val direct=matches[member to language]
                    if(direct==null || direct.derived || token(direct)!=token(match))continue
                    val state=cache.readState(locator(rows.getValue(member)).key(language))
                    if(state!=null && !state.stale && state.record.externalId==match.externalId &&
                        state.record.provider==match.provider && state.record.year==match.year){fresh=state;break}
                }
                val anchor=fresh
                // Do not create a match for an unused locale; correct existing linked locales
                // even if the replacement localized description has not been fetched yet.
                if(old==null && anchor==null)continue
                if(old==replacement && (anchor==null || retained?.record==anchor.record ||
                    (retained==null && metadata.cache().match(target)?.savedAt==anchor.savedAt)))continue
                if(writes>=8){more=true;continue}
                if(anchor!=null){
                    cache.save(target,anchor.record,now=anchor.savedAt,identity=physical,language=language,
                        match=replacement,refreshOf=retained,expectedMatch=old,requireUnchanged=true,lease=lease)
                }else if(old!=null && token(old)!=token(match)){
                    // Identity changes immediately. Wrong localized artwork/description may not
                    // remain visible until a later refresh through the selected metadata app.
                    dao.unpublish(task.kind,task.identityTitle)
                    metadata.withTransaction{
                        metadata.cache().remove(target)
                        metadata.cache().putMatch(MetadataMatchRow(target,System.currentTimeMillis(),
                            crypto.seal("metadata-match:"+target,replacement.json())))
                    }
                    metadata.known.forget(target)
                }else continue
                writes++
            }
        }
        return more
    }
    private fun bundleKey(task:PendingIdentity,sources:List<String>,evidence:String):String{
        val choice=reconciliationChoice()
        return stableId("bundle-evaluation-v2",posterMode().toString(),task.kind,task.identityTitle,evidence,identitySourceScope(sources),
            choice?.component?.flattenToString().orEmpty(),choice?.fingerprint.orEmpty())
    }
    /** Validate the saved local snapshot before skipping comparisons. Never reuse an invalid publication. */
    suspend fun recentlyBundled(task:PendingIdentity,sources:List<String>):Boolean=compared(task,sources)==Compared.CURRENT
    /** OUTDATED: the comparison still holds, only its publication is from before a restart or an import. */
    private enum class Compared{NO,OUTDATED,CURRENT}
    /** There is no time after which the same streams are compared again: other streams, posters, matches or decisions give other evidence. */
    private suspend fun compared(task:PendingIdentity,sources:List<String>):Compared=IdentityPublication.read{session->
        val saved=dao.checkpoint(task.kind,task.identityTitle) ?: return@read Compared.NO
        if(saved.algorithm!=ALGORITHM || saved.oversized ||
            !RecentMetadataChecks.recent(metadata,listOf(bundleKey(task,sources,saved.evidence))))return@read Compared.NO
        var current=true
        if(saved.related>0){
            val publication=dao.publication(task.kind,task.identityTitle) ?: return@read Compared.NO
            current=publication.session==session && publication.evidence==saved.evidence && publication.catalogStamp==dao.activeStamp() &&
                publication.sourceScope==identitySourceScope(sources)
        }
        val s=snapshot(task.kind,task.identityTitle,sources)
        if(s.oversized || s.evidence!=saved.evidence)Compared.NO else if(current)Compared.CURRENT else Compared.OUTDATED
    }

    /** Persist only changed evidence; generation itself is not identity. Caller serializes writers. */
    suspend fun process(task:PendingIdentity,sources:List<String>,budget:IndexBudget?=null):Boolean{
        val known=compared(task,sources)
        if(known==Compared.CURRENT){dao.complete(task.kind,task.identityTitle);return true}
        val choice=reconciliationChoice()
        val more=if(known==Compared.NO && choice!=null && posterMode()==PosterMatching.AUTO)IdentityPublication.mutateScoped{lease->
            reconcile(task,sources,choice,lease)
        }else false
        return IdentityPublication.read{session->
            val result=processLocked(task,sources,session,budget)
            if(more && result)dao.putPending(listOf(task))
            if(result && !more)dao.checkpoint(task.kind,task.identityTitle)?.takeUnless{it.oversized}?.let{
                RecentMetadataChecks.completed(metadata,listOf(bundleKey(task,sources,it.evidence)),wait=MetadataRetention.KEEP)
            }
            result
        }
    }
    private suspend fun processLocked(task:PendingIdentity,sources:List<String>,session:String,budget:IndexBudget?):Boolean{
        val stamp=dao.activeStamp()
        val s=snapshot(task.kind,task.identityTitle,sources)
        val previous=dao.checkpoint(task.kind,task.identityTitle)
        val units=canonicalUnits(s)
        val groups=units.map{it.first}
        val lookup=s.rows.associateBy(::rowKey)
        val oldIds=dao.members(task.kind,task.identityTitle).associate{stableId("identity-member",it.source,it.kind,it.id) to it.logicalId}
        val overlaps=groups.map{g->g.keys.mapNotNull{oldIds[it]}.distinct()}
        val members=groups.flatMapIndexed{i,g->
            // Keep canonical IDs when one existing identity grows or is revalidated. A split
            // or merge gets a fresh deterministic identity rather than silently aliasing two works.
            val reusable=overlaps[i].singleOrNull()?.takeIf{id->overlaps.count{id in it}==1}
            val id=units[i].second ?: reusable?.takeUnless{old->old.startsWith("canonical:")} ?: stableId("logical-v1",task.kind,task.identityTitle,g.discriminator)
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
                // A new way of comparing can give a bundle another name. What stood on this card under another title comes along now,
                // instead of when that title happens to be on screen: until then a version, and the place in it, would be missing here.
                if(previous!=null && previous.algorithm!=ALGORITHM)comeAlong(task,old)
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
    private suspend fun comeAlong(task:PendingIdentity,old:List<LogicalMember>){
        val names=old.map{it.logicalId}.filter{it.startsWith("canonical:")}.distinct()
        if(names.isEmpty())return
        val titles=dao.titlesOf(task.kind,names).filter{it!=task.identityTitle && dao.checkpoint(task.kind,it)?.algorithm!=ALGORITHM}
        if(titles.isEmpty())return
        val now=System.currentTimeMillis()
        dao.putPending(titles.map{title->
            val waiting=dao.pending(task.kind,title)
            PendingIdentity(task.kind,title,maxOf(waiting?.priority ?: task.priority,task.priority),waiting?.queuedAt ?: now)
        })
        dao.trimQueue()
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
        val canonicalUnit=canonicalUnits(s).firstOrNull{key in it.first.keys && it.second!=null}
        val local=s.rows.mapNotNull{row->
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
                s.copies.any{key in it && other in it}->LocalVersionConfidence.CONFIRMED
                sameGroup?.keys?.contains(other)==true && sameGroup.confidence=="POSTER_CONFIRMED"->LocalVersionConfidence.POSTER_CONFIRMED
                decision=="CONFIRM"->LocalVersionConfidence.REVIEW_REQUIRED
                else->LocalVersionConfidence.POSSIBLE
            }
            val candidate=runCatching{crypto.media(row)}.getOrNull() ?: return@mapNotNull null
            val imageMatch=if(s.mode==0)null else s.posters[key]?.let{a->s.posters[other]?.let{b->when{
                PosterMatching.strong(a,b)->tr("Sterke poster-overeenkomst")
                PosterMatching.possible(a,b)->tr("Mogelijke poster-overeenkomst")
                else->tr("Poster vergeleken · geen sterke overeenkomst")
            }}} ?: if(s.mode!=0)tr("Posterbewijs nog niet beschikbaar") else null
            LocalStreamVersion(candidate,confidence,reviewAllowed=pairCompatible(first,evidence),posterHint=imageMatch,
                canonicalPeer=canonicalUnit?.first?.keys?.contains(other)==true && confidence in setOf(LocalVersionConfidence.CONFIRMED,LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.POSTER_CONFIRMED))
        }
        // Validate every participating title bucket against current raw metadata evidence.
        // Publication is an index, not permission to bypass source visibility or a stale review.
        val canonical=canonicalUnit?.second ?: return@read local
        if(dao.currentLogicalId(reference.source,reference.id,kind,it,identitySourceScope(sources))!=canonical)return@read local
        val peers=dao.canonicalPeers(kind,canonical,sources,it,identitySourceScope(sources))
        if(peers.size>MAX_BUCKET)return@read local
        val cross=mutableListOf<LocalStreamVersion>()
        /** A stream in a provisional group is only certain when it has the identifier itself. */
        fun certain(unit:IdentityGroup,evidence:IdentityEvidence)=unit.confidence!="PROVISIONAL" || evidence.verified!=null
        val ownCertain=certain(canonicalUnit.first,first)
        for((peerTitle,peerRows) in peers.filter{r->r.identityTitle!=title}.groupBy{r->r.identityTitle}){
            val peerSnapshot=snapshot(kind,peerTitle,sources)
            val allowed=canonicalUnits(peerSnapshot).filter{unit->unit.second==canonical}.flatMap{unit->unit.first.keys.map{k->k to unit.first}}.toMap()
            val peerItems=peerSnapshot.items.associateBy{item->item.key}
            val peerVisible=dao.visibleKeys(kind,peerTitle,sources).toSet()
            for(row in peerRows){
                val unit=allowed[rowKey(row)] ?: continue
                if(PhysicalCatalogKey(row.source,row.id) !in peerVisible)continue
                val certain=ownCertain && certain(unit,peerItems.getValue(rowKey(row)))
                val candidate=runCatching{crypto.media(row)}.getOrNull() ?: continue
                cross+=if(certain)LocalStreamVersion(candidate,LocalVersionConfidence.CONFIRMED,reviewAllowed=false,
                    posterHint=tr("Geverifieerde metadata-identiteit over titeltalen"),canonicalPeer=true)
                    else LocalStreamVersion(candidate,LocalVersionConfidence.POSSIBLE,reviewAllowed=false)
            }
        }
        local+cross
    }
    /** Read actual decisions, including candidates filtered out by conflicting evidence. */
    suspend fun explainMatching(reference:Media,sources:List<String>):List<String> = IdentityPublication.read{
        val s=snapshot(reference.kind.name,reference.identity().key,sources)
        if(s.oversized)return@read listOf(tr("Titelgroep te groot voor automatische beoordeling"))
        val key=mediaKey(reference)
        val first=s.items.find{it.key==key} ?: return@read listOf(tr("Referentie niet meer beschikbaar"))
        val groups=groups(s)
        val same=groups.find{key in it.keys}
        val visible=dao.visibleKeys(reference.kind.name,reference.identity().key,sources).toSet()
        val rows=s.rows.filter{rowKey(it)!=key && PhysicalCatalogKey(it.source,it.id) in visible}
        val canonical=canonicalUnits(s).firstOrNull{key in it.first.keys}?.second
        val crossCount=if(canonical==null)0 else dao.canonicalPeers(reference.kind.name,canonical,sources,it,identitySourceScope(sources))
            .count{row->row.identityTitle!=reference.identity().key}
        listOf(when(s.mode){0->tr("Automatische posterherkenning staat uit");1->tr("Observeren: geen automatische groepswijzigingen");else->tr("Automatische posterherkenning staat aan")},
            if(crossCount>0)tr("Geverifieerde identiteit: ")+crossCount+tr(" versies uit andere titelgroepen") else tr("Geen gepubliceerde koppeling naar andere titelgroepen"))+
            rows.take(24).map{row->
                val other=rowKey(row);val item=s.items.first{it.key==other}
                val edge=s.edges.find{setOf(it.left,it.right)==setOf(key,other)}
                val a=s.posters[key];val b=s.posters[other]
                val reason=when{
                    edge?.decision=="REJECT"->tr("Eerder afgewezen")
                    edge?.decision=="REVIEW_REQUIRED"->tr("Eerdere beslissing vereist herbeoordeling")
                    !pairCompatible(first,item)->tr("Tegenstrijdig releasejaar, metadata-ID of onzekere identiteit; automatische koppelingen worden door de index herbeoordeeld")
                    same?.keys?.contains(other)==true && same.confidence!="PROVISIONAL"->tr("Bevestigd")
                    s.mode!=PosterMatching.AUTO->tr("Geen automatische bevestiging in deze modus")
                    a==null || b==null->tr("Posterbewijs ontbreekt")
                    !PosterMatching.possible(a,b)->tr("Geen voldoende poster-overeenkomst")
                    else->tr("Overige groepsleden: conflict of geen directe gemeenschappelijke referentie")
                }
                val cache=MetadataCache(metadata,crypto)
                val origins=metadataLanguages.keys.mapNotNull{lang->cache.match(locator(row).key(lang))?.origin}.distinct()
                val metadataReason=origins.joinToString(", "){when(it){
                    "LEGACY"->tr("oude koppeling: herkomst onbekend, beschermd")
                    "MANUAL"->tr("handmatig bevestigd, beschermd")
                    "AUTO_VISUAL"->tr("automatische beeldmatch, herbeoordeelbaar")
                    "AUTO_TITLE"->tr("automatische titelmatch, herbeoordeelbaar")
                    "PEER","PEER_RELATED"->tr("ontvangen van vertrouwd apparaat")
                    else->tr("afgeleide metadata")
                }}
                row.title.take(100)+": "+reason+if(metadataReason.isBlank())"" else " · "+metadataReason
            }+if(rows.size>24)listOf(tr("Meer kandidaten: ")+(rows.size-24)) else emptyList()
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
            require(decision!="CONFIRM" || pairCompatible(ea,eb)){tr("Tegenstrijdige matchgegevens")}
            db.withTransaction{
                require(dao.activeStamp()==stamp){tr("Catalogus gewijzigd")}
                val visible=dao.visibleKeys(kind,title,sources).toSet()
                require(PhysicalCatalogKey(a.source,a.id) in visible && PhysicalCatalogKey(b.source,b.id) in visible)
                if(decision=="RESET")dao.removeReview(kind,title,keys[0],keys[1])
                else{
                    require(s.reviews.any{it.leftKey==keys[0]&&it.rightKey==keys[1]} || dao.reviewCount()<MAX_ROWS)
                    dao.putReview(LogicalReview(kind,title,keys[0],keys[1],a.source,b.source,physicalReviewEvidence(a),physicalReviewEvidence(b),decision))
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
