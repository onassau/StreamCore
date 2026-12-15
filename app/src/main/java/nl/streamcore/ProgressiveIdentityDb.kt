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

@Dao
interface ProgressiveIdentityDao{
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
