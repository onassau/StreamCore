package nl.streamcore

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/** Opaque reference to a local bundle; the reference is the only value an add-on may store. */
@Entity(tableName="knowledge_request",indices=[Index(value=["kind","source","id"])])
internal data class KnowledgeRequestRow(@PrimaryKey val ref:String,val kind:String,val source:String,val id:String,
    val createdAt:Long,val updatedAt:Long,val state:String,val targets:String="")

@Entity(tableName="knowledge_peer",primaryKeys=["ref","peer"])
internal data class KnowledgePeerRow(val ref:String,val peer:String,val label:String,val state:String,val updatedAt:Long)

/** Durable local answer to received knowledge: PENDING conflict, REJECTED or ACCEPTED. */
@Entity(tableName="knowledge_decision",indices=[Index(value=["item"])])
internal data class KnowledgeDecisionRow(@PrimaryKey val key:String,val item:String,val status:String,
    val updatedAt:Long,val sealed:ByteArray)

/** Counts only: no title, provider, identifier, device or profile. */
@Entity(tableName="knowledge_audit")
internal data class KnowledgeAuditRow(@PrimaryKey(autoGenerate=true) val id:Long=0,val at:Long,val action:String,
    val outcome:String,val amount:Int)

/** An own identity that has not been offered for automatic distribution yet; no metadata in here. */
@Entity(tableName="knowledge_change",primaryKeys=["kind","source","id"])
internal data class KnowledgeChangeRow(val kind:String,val source:String,val id:String,val at:Long)

/** A delivery that is not finished, with what it is about. */
internal data class KnowledgeUnderway(val ref:String,val item:String,val createdAt:Long,val peer:String,val label:String,val state:String,val updatedAt:Long)

internal data class PeerWrite(val identity:MetadataFilterIdentity,val language:String,val match:RememberedMetadataMatch,
    val replace:Boolean=false)

@Dao internal interface KnowledgeDao{
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putChange(row:KnowledgeChangeRow)
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun putChanges(rows:List<KnowledgeChangeRow>)
    @Query("SELECT * FROM knowledge_change ORDER BY `at` LIMIT 1") suspend fun firstChange():KnowledgeChangeRow?
    @Query("SELECT * FROM knowledge_change WHERE kind=:kind AND source=:source ORDER BY `at`,id LIMIT :limit") suspend fun changes(kind:String,source:String,limit:Int):List<KnowledgeChangeRow>
    @Query("DELETE FROM knowledge_change WHERE kind=:kind AND source=:source AND id IN (:ids)") suspend fun removeChanges(kind:String,source:String,ids:List<String>)
    @Query("SELECT COUNT(*) FROM knowledge_change") fun watchChangeCount():Flow<Int>
    @Query("SELECT * FROM knowledge_request WHERE id LIKE 'batch:%'") suspend fun batches():List<KnowledgeRequestRow>
    @Query("DELETE FROM knowledge_request WHERE `ref`=:ref") suspend fun removeRequest(ref:String)
    @Query("SELECT * FROM knowledge_request WHERE `ref`=:ref") suspend fun request(ref:String):KnowledgeRequestRow?
    @Query("SELECT * FROM knowledge_request WHERE kind=:kind AND source IN (:sources) AND id IN (:ids) ORDER BY updatedAt DESC LIMIT 64")
    suspend fun requests(kind:String,sources:List<String>,ids:List<String>):List<KnowledgeRequestRow>
    @Query("SELECT * FROM knowledge_request WHERE kind=:kind AND source IN (:sources) AND id IN (:ids) ORDER BY updatedAt DESC LIMIT 64")
    fun watchRequests(kind:String,sources:List<String>,ids:List<String>):Flow<List<KnowledgeRequestRow>>
    @Query("SELECT * FROM knowledge_request WHERE state='PLANNED' ORDER BY updatedAt LIMIT 16") suspend fun unsubmitted():List<KnowledgeRequestRow>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putRequest(row:KnowledgeRequestRow)
    @Query("UPDATE knowledge_request SET state=:state,updatedAt=:now WHERE `ref`=:ref") suspend fun requestState(ref:String,state:String,now:Long)
    @Query("DELETE FROM knowledge_request WHERE `ref` IN (SELECT `ref` FROM knowledge_request ORDER BY updatedAt DESC LIMIT -1 OFFSET 256)") suspend fun trimRequests()
    @Query("DELETE FROM knowledge_peer WHERE `ref` NOT IN (SELECT `ref` FROM knowledge_request)") suspend fun trimPeers()
    @Query("SELECT * FROM knowledge_peer WHERE `ref`=:ref ORDER BY label,peer") fun watchPeers(ref:String):Flow<List<KnowledgePeerRow>>
    @Query("SELECT * FROM knowledge_peer WHERE `ref`=:ref ORDER BY label,peer") suspend fun peers(ref:String):List<KnowledgePeerRow>
    @Query("SELECT * FROM knowledge_peer WHERE `ref` IN (:refs)") fun watchPeersOf(refs:List<String>):Flow<List<KnowledgePeerRow>>
    @Query("SELECT r.`ref` AS `ref`,r.id AS item,r.createdAt AS createdAt,p.peer AS peer,p.label AS label,p.state AS state,p.updatedAt AS updatedAt FROM knowledge_peer p JOIN knowledge_request r ON r.`ref`=p.`ref` WHERE p.state IN ('PLANNED','WAITING','ACTIVE','SENT') ORDER BY r.createdAt,p.label LIMIT 512")
    fun watchUnderway():Flow<List<KnowledgeUnderway>>
    @Query("DELETE FROM knowledge_peer WHERE `ref`=:ref") suspend fun clearPeers(ref:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putPeers(rows:List<KnowledgePeerRow>)
    @Query("SELECT * FROM knowledge_decision WHERE `key`=:key") suspend fun decision(key:String):KnowledgeDecisionRow?
    @Query("SELECT * FROM knowledge_decision WHERE item IN (:items) AND status='PENDING' ORDER BY updatedAt DESC LIMIT 16")
    fun watchConflicts(items:List<String>):Flow<List<KnowledgeDecisionRow>>
    @Query("SELECT COUNT(*) FROM knowledge_decision WHERE status='PENDING'") fun watchConflictCount():Flow<Int>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putDecision(row:KnowledgeDecisionRow)
    // Local refusals are permanent user decisions; only unresolved offers are bounded.
    @Query("DELETE FROM knowledge_decision WHERE status='PENDING' AND `key` IN (SELECT `key` FROM knowledge_decision WHERE status='PENDING' ORDER BY updatedAt DESC LIMIT -1 OFFSET 512)") suspend fun trimDecisions()
    @Insert suspend fun audit(row:KnowledgeAuditRow)
    @Query("SELECT * FROM knowledge_audit ORDER BY id DESC LIMIT :limit") suspend fun audits(limit:Int):List<KnowledgeAuditRow>
    @Query("DELETE FROM knowledge_audit WHERE id NOT IN (SELECT id FROM knowledge_audit ORDER BY id DESC LIMIT 500)") suspend fun trimAudit()
}
