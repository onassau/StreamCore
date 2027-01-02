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

data class IdentityQueueCount(val kind:String,val priority:Int,val count:Int)
@Entity(tableName="pending_identity",primaryKeys=["kind","identityTitle"])
data class PendingIdentity(val kind:String,val identityTitle:String,val priority:Int,val queuedAt:Long)


@Entity(tableName="logical_publication",primaryKeys=["kind","identityTitle"])
data class LogicalPublication(val kind:String,val identityTitle:String,val evidence:String,val session:String,val catalogStamp:String,val sourceScope:String,@ColumnInfo(defaultValue="0") val publishedAt:Long=0L)

@Entity(tableName="logical_poster",primaryKeys=["source","kind","id"])
data class PosterEvidenceRow(val source:String,val kind:String,val id:String,val generation:String,val locator:String,val algorithm:Int,val sealed:ByteArray)

@Entity(tableName="logical_review",primaryKeys=["kind","identityTitle","leftKey","rightKey"],
    indices=[Index(value=["leftSource"]),Index(value=["rightSource"])])
data class LogicalReview(val kind:String,val identityTitle:String,val leftKey:String,val rightKey:String,
    val leftSource:String,val rightSource:String,val leftEvidence:String,val rightEvidence:String,val decision:String)

/** A session publication is only valid for the exact active catalog generation set. */
internal const val ACTIVE_IDENTITY_STAMP="SELECT COALESCE(group_concat(token,','),'') FROM (SELECT hex(source)||':'||hex(kind)||':'||hex(generation) AS token FROM active_catalog ORDER BY source,kind)"

/** SQL fragments shared by published-card readers. Aliases m (member) and p (publication)
 * are intentional; query-specific visibility, cutoffs and confidence remain explicit. */
internal const val MEMBER_PUBLICATION_LINK="p.kind=m.kind AND p.identityTitle=m.identityTitle AND p.evidence=m.evidence"
internal const val CANONICAL_MEMBER="m.logicalId LIKE 'canonical:%'"
internal const val CONFIRMED_MEMBER="m.confidence IN ('CONFIRMED','USER_CONFIRMED','POSTER_CONFIRMED')"
internal const val CONFIRMED_CANONICAL_MEMBER=CANONICAL_MEMBER+" AND "+CONFIRMED_MEMBER
internal const val PUBLICATION_STAMP_MATCH="p.catalogStamp=("+ACTIVE_IDENTITY_STAMP+")"
internal const val CURRENT_PUBLICATION_SOURCE_SCOPE="p.session=:session AND p.sourceScope=:sourceScope AND "+PUBLICATION_STAMP_MATCH
internal const val CURRENT_MEMBER_PUBLICATION_SOURCE_SCOPE=MEMBER_PUBLICATION_LINK+" AND "+CURRENT_PUBLICATION_SOURCE_SCOPE
internal const val CURRENT_PUBLICATION_SCOPE="p.session=:session AND p.sourceScope=:scope AND "+PUBLICATION_STAMP_MATCH

data class PublishedMember(val source:String,val id:String,val logicalId:String)
data class PmiiConfidenceCount(val confidence:String,val count:Int)

// The plus signs keep SQLite, which has no statistics here, from walking the whole source in primary-key order.
internal const val TITLE_CANDIDATES_SQL="SELECT * FROM visible_catalog WHERE kind=:kind AND identityTitle=:title AND source IN (:sources) ORDER BY +source,+id LIMIT 257"

@Dao
interface ProgressiveIdentityDao{
    @Query("SELECT * FROM logical_poster WHERE source=:source AND kind=:kind AND id=:id") suspend fun poster(source:String,kind:String,id:String):PosterEvidenceRow?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putPoster(row:PosterEvidenceRow)
    @Query("DELETE FROM logical_poster WHERE source=:source AND kind=:kind AND id=:id") suspend fun removePoster(source:String,kind:String,id:String)
    @Query("DELETE FROM logical_poster WHERE source=:source") suspend fun deleteSourcePosters(source:String)
    @Query("DELETE FROM logical_poster WHERE NOT EXISTS (SELECT 1 FROM visible_catalog v WHERE v.source=logical_poster.source AND v.kind=logical_poster.kind AND v.id=logical_poster.id)") suspend fun prunePosters()
    @Query("DELETE FROM logical_poster") suspend fun clearPosters()
    @Query("SELECT COUNT(*) FROM logical_poster") suspend fun posterCount():Int

    @Query("SELECT m.source,m.id,m.logicalId FROM logical_member m JOIN logical_publication p ON "+MEMBER_PUBLICATION_LINK+" JOIN managed_catalog v ON v.source=m.source AND v.id=m.id AND v.kind=m.kind AND v.identityTitle=m.identityTitle WHERE v.hidden=0 AND m.kind=:kind AND m.source IN (:sources) AND m.id IN (:ids) AND "+CURRENT_PUBLICATION_SCOPE)
    fun publishedMembers(kind:String,sources:List<String>,ids:List<String>,session:String,scope:String):kotlinx.coroutines.flow.Flow<List<PublishedMember>>
    /** The bundle of each stream that a list has loaded, also of one that is alone in it so far. */
    @Query("SELECT m.source,m.id,m.logicalId FROM logical_member m JOIN logical_publication p ON "+MEMBER_PUBLICATION_LINK+" WHERE m.kind=:kind AND m.source IN (:sources) AND m.id IN (:ids) AND "+CURRENT_PUBLICATION_SCOPE)
    suspend fun loadedMembers(kind:String,sources:List<String>,ids:List<String>,session:String,scope:String):List<PublishedMember>
    /** The bundles that were made after [since], a small read next to the one of a whole list. */
    @Query("SELECT m.source,m.id,m.logicalId FROM logical_publication p JOIN logical_member m ON m.kind=p.kind AND m.identityTitle=p.identityTitle AND m.evidence=p.evidence WHERE p.kind=:kind AND p.publishedAt>:since AND m.source IN (:sources) AND "+CURRENT_PUBLICATION_SCOPE)
    suspend fun membersSince(kind:String,sources:List<String>,session:String,scope:String,since:Long):List<PublishedMember>
    @Query("SELECT m.logicalId FROM logical_member m JOIN logical_publication p ON "+MEMBER_PUBLICATION_LINK+" WHERE m.source=:source AND m.id=:id AND m.kind=:kind AND "+CURRENT_PUBLICATION_SCOPE)
    suspend fun currentLogicalId(source:String,id:String,kind:String,session:String,scope:String):String?
    @Query("SELECT m.logicalId FROM logical_member m JOIN logical_publication p ON "+MEMBER_PUBLICATION_LINK+" WHERE m.source=:source AND m.id=:id AND m.kind=:kind AND "+CONFIRMED_MEMBER+" AND "+CURRENT_PUBLICATION_SCOPE)
    suspend fun confirmedLogicalId(source:String,id:String,kind:String,session:String,scope:String):String?
    @Query("SELECT v.* FROM visible_catalog v JOIN logical_member m ON v.source=m.source AND v.id=m.id AND v.kind=m.kind AND v.identityTitle=m.identityTitle JOIN logical_publication p ON "+MEMBER_PUBLICATION_LINK+" WHERE m.kind=:kind AND m.logicalId=:logicalId AND m.source IN (:sources) AND "+CURRENT_PUBLICATION_SCOPE+" ORDER BY v.source,v.id LIMIT 257")
    suspend fun canonicalPeers(kind:String,logicalId:String,sources:List<String>,session:String,scope:String):List<VisibleCatalog>
    @Query("SELECT COUNT(*) FROM logical_publication WHERE kind=:kind AND session=:session AND sourceScope=:scope AND catalogStamp=("+ACTIVE_IDENTITY_STAMP+") AND publishedAt>:cutoff")
    fun newerPublications(kind:String,session:String,scope:String,cutoff:Long):kotlinx.coroutines.flow.Flow<Int>
    @Query("SELECT confidence,COUNT(*) AS count FROM logical_member GROUP BY confidence") suspend fun confidenceCounts():List<PmiiConfidenceCount>
    @Query("SELECT COUNT(DISTINCT logicalId) FROM logical_member") suspend fun logicalCount():Int
    @Query("SELECT COUNT(*) FROM logical_publication") suspend fun publicationCount():Int
    @Query("DELETE FROM logical_publication") suspend fun clearPublications()
    @Query("DELETE FROM logical_member") suspend fun clearMembers()
    @Query("DELETE FROM logical_media") suspend fun clearBuckets()
    @Query("DELETE FROM pending_identity") suspend fun clearQueue()
    // Conservative estimated allocation, including allowance for primary/secondary indexes.
    @Query("SELECT COALESCE((SELECT SUM(192+2*length(CAST(kind AS BLOB))+2*length(CAST(identityTitle AS BLOB))+length(CAST(evidence AS BLOB))) FROM logical_media),0)+COALESCE((SELECT SUM(256+3*length(CAST(source AS BLOB))+3*length(CAST(id AS BLOB))+3*length(CAST(identityTitle AS BLOB))+2*length(CAST(logicalId AS BLOB))+length(CAST(evidence AS BLOB))) FROM logical_member),0)+COALESCE((SELECT SUM(192+2*length(CAST(identityTitle AS BLOB))+length(CAST(evidence AS BLOB))+length(CAST(session AS BLOB))+length(CAST(catalogStamp AS BLOB))+length(CAST(sourceScope AS BLOB))) FROM logical_publication),0)+COALESCE((SELECT SUM(256+2*length(CAST(identityTitle AS BLOB))+length(CAST(leftKey AS BLOB))+length(CAST(rightKey AS BLOB))+2*length(CAST(leftSource AS BLOB))+2*length(CAST(rightSource AS BLOB))+length(CAST(leftEvidence AS BLOB))+length(CAST(rightEvidence AS BLOB))) FROM logical_review),0)+COALESCE((SELECT SUM(128+2*length(CAST(identityTitle AS BLOB))) FROM pending_identity),0)+COALESCE((SELECT SUM(256+2*length(CAST(source AS BLOB))+2*length(CAST(id AS BLOB))+length(CAST(generation AS BLOB))+length(CAST(locator AS BLOB))+length(sealed)) FROM logical_poster),0)")
    suspend fun estimatedBytes():Long

    @Query(ACTIVE_IDENTITY_STAMP) suspend fun activeStamp():String
    @Query("SELECT generation FROM active_catalog WHERE source=:source AND kind=:kind")
    suspend fun activeGeneration(source:String,kind:String):String?
    // Complete keyed payload equality proves unchanged physical evidence without decrypting the whole catalog.
    // Unknown legacy tokens, new/removed rows and changes in raw identity invalidate both affected titles.
    @Query("DELETE FROM logical_publication WHERE kind=:kind AND identityTitle IN ("+
        "SELECT n.identityTitle FROM catalog n LEFT JOIN catalog o ON o.source=n.source AND o.kind=n.kind AND o.id=n.id AND o.generation=:oldGen "+
        "WHERE n.source=:source AND n.kind=:kind AND n.generation=:newGen AND (o.id IS NULL OR n.changeToken IS NULL OR o.changeToken IS NULL OR n.changeToken!=o.changeToken OR n.title IS NOT o.title OR n.releaseDate IS NOT o.releaseDate OR n.releaseYear IS NOT o.releaseYear OR n.identityTitle IS NOT o.identityTitle OR n.category IS NOT o.category) "+
        "UNION SELECT o.identityTitle FROM catalog o LEFT JOIN catalog n ON n.source=o.source AND n.kind=o.kind AND n.id=o.id AND n.generation=:newGen "+
        "WHERE o.source=:source AND o.kind=:kind AND o.generation=:oldGen AND (n.id IS NULL OR n.changeToken IS NULL OR o.changeToken IS NULL OR n.changeToken!=o.changeToken OR n.title IS NOT o.title OR n.releaseDate IS NOT o.releaseDate OR n.releaseYear IS NOT o.releaseYear OR n.identityTitle IS NOT o.identityTitle OR n.category IS NOT o.category))")
    suspend fun invalidateChangedPublications(source:String,kind:String,oldGen:String,newGen:String)
    /** Streams that come back because the account that showed them is gone: their titles are looked at again. */
    @Query("DELETE FROM logical_publication WHERE kind=:kind AND identityTitle IN (SELECT identityTitle FROM catalog WHERE source=:source AND kind=:kind AND generation=:label AND (streamKey IS NULL OR streamKey NOT IN ("+EARLIER_KEYS+")))")
    suspend fun unpublishReturning(source:String,kind:String,label:String,earlier:List<String>)
    @Query("UPDATE logical_publication SET catalogStamp=:newStamp WHERE catalogStamp=:oldStamp")
    suspend fun rebindUnchangedPublications(oldStamp:String,newStamp:String)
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

    @Query(TITLE_CANDIDATES_SQL)
    suspend fun candidates(kind:String,title:String,sources:List<String>):List<VisibleCatalog>
    @Query("SELECT kind,identityTitle,0 AS priority,0 AS queuedAt FROM visible_catalog WHERE source IN (:sources) AND kind IN ('MOVIE','SERIES') AND identityTitle!='' AND (kind>:afterKind OR (kind=:afterKind AND identityTitle>:afterTitle)) GROUP BY kind,identityTitle HAVING COUNT(*)>1 OR EXISTS (SELECT 1 FROM logical_media l WHERE l.kind=visible_catalog.kind AND l.identityTitle=visible_catalog.identityTitle) ORDER BY kind,identityTitle LIMIT :limit")
    suspend fun catalogBuckets(sources:List<String>,afterKind:String,afterTitle:String,limit:Int):List<PendingIdentity>
    @Query("SELECT kind,identityTitle,0 AS priority,0 AS queuedAt FROM visible_catalog WHERE source IN (:sources) AND kind IN ('MOVIE','SERIES') AND identityTitle!='' AND ((:preferred!='' AND kind=:preferred AND :afterKind=:preferred AND identityTitle>:afterTitle) OR (:afterKind='' ) OR (:afterKind=:preferred AND kind!=:preferred) OR (:afterKind!=:preferred AND kind!=:preferred AND (kind>:afterKind OR (kind=:afterKind AND identityTitle>:afterTitle)))) GROUP BY kind,identityTitle HAVING :allTitles OR COUNT(*)>1 OR EXISTS (SELECT 1 FROM logical_media l WHERE l.kind=visible_catalog.kind AND l.identityTitle=visible_catalog.identityTitle) ORDER BY CASE WHEN kind=:preferred THEN 0 ELSE 1 END,kind,identityTitle LIMIT :limit")
    suspend fun prioritizedCatalogBuckets(sources:List<String>,preferred:String,afterKind:String,afterTitle:String,limit:Int,allTitles:Boolean):List<PendingIdentity>
    @Query("SELECT kind,identityTitle,0 AS priority,0 AS queuedAt FROM visible_catalog WHERE source IN (:sources) AND kind=:kind AND identityTitle>:afterTitle GROUP BY identityTitle HAVING :allTitles OR COUNT(*)>1 OR EXISTS (SELECT 1 FROM logical_media l WHERE l.kind=visible_catalog.kind AND l.identityTitle=visible_catalog.identityTitle) ORDER BY identityTitle LIMIT :limit")
    suspend fun categoryBuckets(sources:List<String>,kind:String,afterTitle:String,limit:Int,allTitles:Boolean):List<PendingIdentity>
    @Query("SELECT * FROM logical_media WHERE kind=:kind AND identityTitle=:title")
    suspend fun checkpoint(kind:String,title:String):LogicalMediaCheckpoint?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun saveCheckpoint(row:LogicalMediaCheckpoint)
    @Query("SELECT * FROM logical_member WHERE kind=:kind AND identityTitle=:title ORDER BY source,id")
    suspend fun members(kind:String,title:String):List<LogicalMember>
    /** The titles that stand on these cards. */
    @Query("SELECT DISTINCT identityTitle FROM logical_member WHERE logicalId IN (:ids) AND kind=:kind ORDER BY identityTitle LIMIT 64")
    suspend fun titlesOf(kind:String,ids:List<String>):List<String>
    @Query("DELETE FROM logical_member WHERE kind=:kind AND identityTitle=:title")
    suspend fun removeBucketMembers(kind:String,title:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putMembers(rows:List<LogicalMember>)
    @Query("DELETE FROM logical_media WHERE kind=:kind AND identityTitle=:title")
    suspend fun removeCheckpoint(kind:String,title:String)
    @Query("SELECT * FROM pending_identity WHERE kind=:kind AND identityTitle=:title")
    suspend fun pending(kind:String,title:String):PendingIdentity?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putPending(rows:List<PendingIdentity>)
    @Query("SELECT * FROM pending_identity ORDER BY CASE WHEN priority<0 THEN 0.5 ELSE priority END DESC,CASE WHEN kind=:preferred THEN 0 ELSE 1 END,queuedAt ASC,kind,identityTitle LIMIT :limit")
    suspend fun next(limit:Int,preferred:String=""):List<PendingIdentity>
    /** Titles that a match was just saved for, see MetadataCache.invalidateLocator. */
    @Query("SELECT * FROM pending_identity WHERE queuedAt=0 ORDER BY priority DESC,kind,identityTitle LIMIT 8")
    fun justMatched():kotlinx.coroutines.flow.Flow<List<PendingIdentity>>
    @Query("DELETE FROM pending_identity WHERE kind=:kind AND identityTitle=:title")
    suspend fun complete(kind:String,title:String)
    @Query("DELETE FROM pending_identity WHERE rowid IN (SELECT rowid FROM pending_identity ORDER BY CASE WHEN priority<0 THEN 0.5 ELSE priority END DESC,queuedAt ASC,kind,identityTitle LIMIT -1 OFFSET 512)")
    suspend fun trimQueue()
    @Query("UPDATE pending_identity SET priority=1 WHERE priority>1") suspend fun lowerPending()
    /** No longer on screen: after what is, but before the rest of the catalog. A title that was just matched keeps its place. */
    @Query("UPDATE pending_identity SET priority=-1 WHERE priority=1 AND queuedAt!=0 AND kind=:kind AND identityTitle=:title") suspend fun leftScreen(kind:String,title:String)
    /** What an earlier visit left behind. The titles that are on screen now report themselves. */
    @Query("UPDATE pending_identity SET priority=-1 WHERE priority=1 AND queuedAt!=0") suspend fun leftScreen()
    @Query("SELECT COUNT(*) FROM pending_identity") suspend fun pendingCount():Int
    @Query("SELECT kind,priority,COUNT(*) AS count FROM pending_identity GROUP BY kind,priority")
    suspend fun queueCounts():List<IdentityQueueCount>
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
