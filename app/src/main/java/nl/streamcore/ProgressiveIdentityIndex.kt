package nl.streamcore

import androidx.room.withTransaction
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

internal class ProgressiveIdentityIndex(private val db:CatalogDb,private val metadata:MetadataCacheDb,
    private val crypto:CatalogCrypto){
    private val dao=db.identityIndex()
    companion object{const val ALGORITHM=1;const val MAX_BUCKET=256;const val MAX_ROWS=100_000}
    private fun rowKey(r:VisibleCatalog)=stableId("identity-member",r.source,r.kind,r.id)
    private fun locator(r:VisibleCatalog)=MetadataFilterIdentity(r.source,r.id,r.title,r.kind,r.releaseDate)
    private data class Approved(val token:String,val verified:String?,val year:Int?)
    private data class Snapshot(val evidence:String,val rows:List<VisibleCatalog>,
        val items:List<IdentityEvidence>,val oversized:Boolean)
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
        val signature=stableId("pmii",ALGORITHM.toString(),kind,title,*rows.zip(items).map{(r,e)->
            stableId(e.key,r.title,r.releaseDate.toString(),e.year.toString(),e.approved.orEmpty(),
                e.verified.orEmpty(),e.approvedYear.toString(),e.uncertain.toString())
        }.toTypedArray())
        return Snapshot(signature,rows,items,false)
    }
    /** Persist only changed evidence; generation itself is not identity. Caller serializes writers. */
    suspend fun process(task:PendingIdentity,sources:List<String>):Boolean{
        val s=snapshot(task.kind,task.identityTitle,sources)
        val previous=dao.checkpoint(task.kind,task.identityTitle)
        val groups=if(s.oversized || previous?.let{it.evidence==s.evidence && it.algorithm==ALGORITHM && it.related==0}==true)emptyList() else identityGroups(s.items)
        val lookup=s.rows.associateBy(::rowKey)
        val members=groups.flatMap{g->
            val id=stableId("logical-v1",task.kind,task.identityTitle,g.discriminator)
            g.keys.map{k->val row=lookup.getValue(k)
                LogicalMember(row.source,row.id,row.kind,task.identityTitle,id,g.confidence,s.evidence)}
        }
        return db.withTransaction{
            // Confirm active catalog evidence has not changed since the metadata snapshot.
            val current=if(sources.isEmpty())emptyList() else dao.candidates(task.kind,task.identityTitle,sources)
            fun fingerprints(rows:List<VisibleCatalog>)=rows.map{listOf(it.source,it.id,it.kind,it.title,it.releaseDate,it.releaseYear,it.generation)}
            if(fingerprints(current)!=fingerprints(s.rows))return@withTransaction false
            if(s.rows.isEmpty()){
                dao.removeBucketMembers(task.kind,task.identityTitle);dao.removeCheckpoint(task.kind,task.identityTitle)
            }else if(previous==null || previous.evidence!=s.evidence || previous.algorithm!=ALGORITHM || dao.members(task.kind,task.identityTitle).size!=members.size){
                if(previous==null && dao.bucketCount()>=MAX_ROWS)return@withTransaction false
                val old=dao.members(task.kind,task.identityTitle)
                if(dao.memberCount()-old.size+members.size>MAX_ROWS)return@withTransaction false
                dao.removeBucketMembers(task.kind,task.identityTitle)
                if(members.isNotEmpty())dao.putMembers(members)
                dao.saveCheckpoint(LogicalMediaCheckpoint(task.kind,task.identityTitle,s.evidence,ALGORITHM,
                    s.rows.size.coerceAtMost(MAX_BUCKET),members.size,System.currentTimeMillis(),s.oversized))
            }
            dao.complete(task.kind,task.identityTitle)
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
    suspend fun prune()=db.withTransaction{
        dao.pruneMissingMembers();dao.pruneEmptyBuckets();dao.pruneEmptyQueue()
    }
}
