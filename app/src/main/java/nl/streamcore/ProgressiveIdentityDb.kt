package nl.streamcore

import androidx.room.*

/** A title bucket checkpoint. Singleton entries have no member rows and keep their original paging key. */
@Entity(tableName="logical_media",primaryKeys=["kind","identityTitle"])
data class LogicalMediaCheckpoint(val kind:String,val identityTitle:String,val evidence:String,
    val algorithm:Int,val examined:Int,val related:Int,val checkedAt:Long,val oversized:Boolean=false)

@Entity(tableName="logical_member",primaryKeys=["source","id","kind"],
    indices=[Index(value=["kind","identityTitle"]),Index(value=["logicalId"])])
data class LogicalMember(val source:String,val id:String,val kind:String,val identityTitle:String,
    val logicalId:String,val confidence:String,val evidence:String)

@Entity(tableName="pending_identity",primaryKeys=["kind","identityTitle"])
data class PendingIdentity(val kind:String,val identityTitle:String,val priority:Int,val queuedAt:Long)


@Entity(tableName="logical_publication",primaryKeys=["kind","identityTitle"])
data class LogicalPublication(val kind:String,val identityTitle:String,val evidence:String,val session:String,val catalogStamp:String,val sourceScope:String)

@Entity(tableName="logical_review",primaryKeys=["kind","identityTitle","leftKey","rightKey"],
    indices=[Index(value=["leftSource"]),Index(value=["rightSource"])])
data class LogicalReview(val kind:String,val identityTitle:String,val leftKey:String,val rightKey:String,
    val leftSource:String,val rightSource:String,val leftEvidence:String,val rightEvidence:String,val decision:String)

/** A session publication is only valid for the exact active catalog generation set. */
internal const val ACTIVE_IDENTITY_STAMP="SELECT COALESCE(group_concat(token,','),'') FROM (SELECT hex(source)||':'||hex(kind)||':'||hex(generation) AS token FROM active_catalog ORDER BY source,kind)"

@Dao
interface ProgressiveIdentityDao{
    @Query(ACTIVE_IDENTITY_STAMP) suspend fun activeStamp():String
    @Query("SELECT * FROM logical_publication WHERE kind=:kind AND identityTitle=:title") suspend fun publication(kind:String,title:String):LogicalPublication?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun publish(row:LogicalPublication)
    @Query("DELETE FROM logical_publication WHERE kind=:kind AND identityTitle=:title") suspend fun unpublish(kind:String,title:String)
    @Query("DELETE FROM logical_publication WHERE NOT EXISTS (SELECT 1 FROM logical_media m WHERE m.kind=logical_publication.kind AND m.identityTitle=logical_publication.identityTitle)") suspend fun prunePublications()
    @Query("SELECT * FROM logical_review WHERE kind=:kind AND identityTitle=:title") suspend fun reviews(kind:String,title:String):List<LogicalReview>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putReview(row:LogicalReview)
    @Query("DELETE FROM logical_review WHERE kind=:kind AND identityTitle=:title AND leftKey=:left AND rightKey=:right") suspend fun removeReview(kind:String,title:String,left:String,right:String)
    @Query("SELECT COUNT(*) FROM logical_review") suspend fun reviewCount():Int
    @Query("DELETE FROM logical_review WHERE leftSource=:source OR rightSource=:source") suspend fun deleteSourceReviews(source:String)
    @Query("SELECT source,id FROM managed_catalog WHERE hidden=0 AND source IN (:sources) AND kind=:kind AND identityTitle=:title")
    suspend fun visibleKeys(kind:String,title:String,sources:List<String>):List<PhysicalCatalogKey>

    @Query("SELECT * FROM visible_catalog WHERE kind=:kind AND identityTitle=:title AND source IN (:sources) ORDER BY source,id LIMIT 257")
    suspend fun candidates(kind:String,title:String,sources:List<String>):List<VisibleCatalog>
    @Query("SELECT * FROM logical_media WHERE kind=:kind AND identityTitle=:title")
    suspend fun checkpoint(kind:String,title:String):LogicalMediaCheckpoint?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun saveCheckpoint(row:LogicalMediaCheckpoint)
    @Query("SELECT * FROM logical_member WHERE kind=:kind AND identityTitle=:title ORDER BY source,id")
    suspend fun members(kind:String,title:String):List<LogicalMember>
    @Query("DELETE FROM logical_member WHERE kind=:kind AND identityTitle=:title")
    suspend fun removeBucketMembers(kind:String,title:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putMembers(rows:List<LogicalMember>)
    @Query("DELETE FROM logical_media WHERE kind=:kind AND identityTitle=:title")
    suspend fun removeCheckpoint(kind:String,title:String)
    @Query("SELECT * FROM pending_identity WHERE kind=:kind AND identityTitle=:title")
    suspend fun pending(kind:String,title:String):PendingIdentity?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putPending(rows:List<PendingIdentity>)
    @Query("SELECT * FROM pending_identity ORDER BY priority DESC,queuedAt ASC,kind,identityTitle LIMIT :limit")
    suspend fun next(limit:Int):List<PendingIdentity>
    @Query("DELETE FROM pending_identity WHERE kind=:kind AND identityTitle=:title")
    suspend fun complete(kind:String,title:String)
    @Query("DELETE FROM pending_identity WHERE rowid IN (SELECT rowid FROM pending_identity ORDER BY priority DESC,queuedAt DESC,kind,identityTitle LIMIT -1 OFFSET 512)")
    suspend fun trimQueue()
    @Query("SELECT COUNT(*) FROM pending_identity") suspend fun pendingCount():Int
    @Query("SELECT COUNT(*) FROM logical_media") suspend fun bucketCount():Int
    @Query("SELECT COUNT(*) FROM logical_member") suspend fun memberCount():Int
    @Query("SELECT COALESCE(SUM(examined),0) FROM logical_media") suspend fun examinedCount():Long
    @Query("DELETE FROM logical_member WHERE source=:source") suspend fun deleteSourceMembers(source:String)
    // Only prune physically removed entries, not disabled sources or unchanged rows in a new generation.
    @Query("DELETE FROM logical_member WHERE NOT EXISTS (SELECT 1 FROM visible_catalog v WHERE v.source=logical_member.source AND v.id=logical_member.id AND v.kind=logical_member.kind AND v.identityTitle=logical_member.identityTitle)")
    suspend fun pruneMissingMembers()
    @Query("DELETE FROM logical_media WHERE NOT EXISTS (SELECT 1 FROM visible_catalog v WHERE v.kind=logical_media.kind AND v.identityTitle=logical_media.identityTitle)")
    suspend fun pruneEmptyBuckets()
    @Query("DELETE FROM pending_identity WHERE NOT EXISTS (SELECT 1 FROM visible_catalog v WHERE v.kind=pending_identity.kind AND v.identityTitle=pending_identity.identityTitle)")
    suspend fun pruneEmptyQueue()
}
