package nl.streamcore

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Definitions belong to one profile. The contents of an external list are shared by every collection that uses it. */
@Entity(tableName="media_collection",indices=[Index(value=["profile"])])
data class MediaCollectionRow(@PrimaryKey val id:String,val profile:String,val name:String,val filter:String,val sort:String,val hideSeen:Boolean,
    val refreshHours:Int,val visible:Boolean,val position:Int,val updatedAt:Long)
@Entity(tableName="media_collection_source",primaryKeys=["collectionId","position"],indices=[Index(value=["type","value"])])
data class MediaCollectionSourceRow(val collectionId:String,val position:Int,val type:String,val value:String,val label:String)

/** [sealed] holds the reference of the list at its extension. The rest is what the user sees, also offline. */
@Entity(tableName="external_list")
data class ExternalListRow(@PrimaryKey val key:String,val title:String,val description:String,val attribution:String,val kind:String,val total:Int,
    val language:String,val fetchedAt:Long,val attemptedAt:Long,val problem:String,val sealed:ByteArray)
@Entity(tableName="external_item",primaryKeys=["listKey","ref"],indices=[Index(value=["ref"]),Index(value=["listKey","position"])])
data class ExternalItemRow(val listKey:String,val ref:String,val position:Int)
/** One canonical external title, once, in however many lists it occurs. */
@Entity(tableName="external_title",indices=[Index(value=["kind","titleKey"])])
data class ExternalTitleRow(@PrimaryKey val ref:String,val space:String,val kind:String,val title:String,val titleKey:String,val originalKey:String,
    val year:Int?,val releaseDate:Long?,val state:String,val everAvailable:Boolean,val changedAt:Long,val updatedAt:Long,val sealed:ByteArray)
/** Which physical items are, or may be, this title. Derived data: always rebuilt from the current catalog. */
@Entity(tableName="external_link",primaryKeys=["ref","source","id"],indices=[Index(value=["source","id"])])
data class ExternalLinkRow(val ref:String,val source:String,val id:String,val confirmed:Boolean)
/** An explicit choice of the user. [identityTitle] makes sure that a reused provider number does not inherit it. */
@Entity(tableName="external_decision",primaryKeys=["ref","source","id"])
data class ExternalDecisionRow(val ref:String,val source:String,val id:String,val identityTitle:String,val decision:String,val updatedAt:Long)
@Entity(tableName="external_watch",primaryKeys=["profile","ref"],indices=[Index(value=["ref"])])
data class ExternalWatchRow(val profile:String,val ref:String,val addedAt:Long,val notifiedAt:Long?=null)

@Entity(tableName="swipe_session",indices=[Index(value=["profile","updatedAt"])])
data class SwipeSessionRow(@PrimaryKey val id:String,val profile:String,val createdAt:Long,val updatedAt:Long,val sealed:ByteArray)
@Entity(tableName="swipe_candidate",primaryKeys=["sessionId","position"])
data class SwipeCandidateRow(val sessionId:String,val position:Int,val subject:String,val kind:String,val title:String,val ref:String?,val source:String?,val id:String?)
/** Ratings belong to their session; they never change a library, profile preference or recommendation. */
@Entity(tableName="swipe_vote",primaryKeys=["sessionId","participant","subject"],indices=[Index(value=["participant","subject"])])
data class SwipeVoteRow(val sessionId:String,val participant:String,val subject:String,val value:Int,val at:Long)

data class ExternalEntryRow(val ref:String,val kind:String,val title:String,val titleKey:String,val year:Int?,val releaseDate:Long?,val state:String)
data class ExternalMatchRow(val ref:String,val space:String,val kind:String,val titleKey:String,val originalKey:String,val year:Int?,val releaseDate:Long?,val state:String,val everAvailable:Boolean)
data class CatalogCandidateRow(val source:String,val id:String,val kind:String,val title:String,val identityTitle:String,val releaseYear:Int?,val releaseDate:Long?)
data class AmbiguousTitle(val titleKey:String,val year:Int?)
data class DueList(val key:String,val hours:Int)
private const val ENTRY="t.ref,t.kind,t.title,t.titleKey,t.year,t.releaseDate,t.state"
private const val MATCH="ref,space,kind,titleKey,originalKey,year,releaseDate,state,everAvailable"
private const val CANDIDATE="source,id,kind,title,identityTitle,releaseYear,releaseDate"

@Dao interface CollectionDao{
    @Query("SELECT * FROM media_collection WHERE profile=:profile ORDER BY position,name COLLATE NOCASE") suspend fun collections(profile:String):List<MediaCollectionRow>
    @Query("SELECT COUNT(*) FROM media_collection WHERE profile=:profile") suspend fun collectionCount(profile:String):Int
    @Query("SELECT * FROM media_collection_source WHERE collectionId IN (:ids) ORDER BY collectionId,position") suspend fun sources(ids:List<String>):List<MediaCollectionSourceRow>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(row:MediaCollectionRow)
    @Insert suspend fun putSources(rows:List<MediaCollectionSourceRow>)
    @Query("DELETE FROM media_collection_source WHERE collectionId=:id") suspend fun clearSources(id:String)
    @Query("DELETE FROM media_collection WHERE id=:id AND profile=:profile") suspend fun delete(id:String,profile:String)

    @Query("SELECT * FROM external_list WHERE `key`=:key") suspend fun list(key:String):ExternalListRow?
    @Query("SELECT * FROM external_list WHERE `key` IN (:keys)") suspend fun lists(keys:List<String>):List<ExternalListRow>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putList(row:ExternalListRow)
    @Query("UPDATE external_list SET attemptedAt=:at,problem=:problem WHERE `key`=:key") suspend fun attempted(key:String,at:Long,problem:String)
    /** A list follows the shortest interval of the collections that use it; 0 means by hand, and after 120 days on its own: see [MetadataRetention]. */
    @Query("SELECT l.`key`,MIN(CASE WHEN c.refreshHours>0 THEN c.refreshHours ELSE 2880 END) AS hours FROM external_list l JOIN media_collection_source s ON s.type='EXTERNAL' AND s.value=l.`key` JOIN media_collection c ON c.id=s.collectionId WHERE (l.attemptedAt=0 OR l.attemptedAt+:retry<=:now OR l.attemptedAt>:now) GROUP BY l.`key` HAVING l.fetchedAt=0 OR l.fetchedAt+hours*3600000<=:now ORDER BY l.fetchedAt LIMIT 1")
    suspend fun due(now:Long,retry:Long):DueList?
    @Query("DELETE FROM external_item WHERE listKey=:key") suspend fun clearItems(key:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putItems(rows:List<ExternalItemRow>)
    @Query("SELECT * FROM external_title WHERE ref IN (:refs)") suspend fun titles(refs:List<String>):List<ExternalTitleRow>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putTitles(rows:List<ExternalTitleRow>)
    @Query("DELETE FROM external_list WHERE NOT EXISTS(SELECT 1 FROM media_collection_source s WHERE s.type='EXTERNAL' AND s.value=external_list.`key`) AND attemptedAt<:before") suspend fun pruneLists(before:Long)
    @Query("DELETE FROM external_item WHERE NOT EXISTS(SELECT 1 FROM external_list l WHERE l.`key`=external_item.listKey)") suspend fun pruneItems()
    @Query("DELETE FROM external_title WHERE NOT EXISTS(SELECT 1 FROM external_item i WHERE i.ref=external_title.ref) AND NOT EXISTS(SELECT 1 FROM external_series_item f WHERE f.ref=external_title.ref) AND NOT EXISTS(SELECT 1 FROM external_series_edit x WHERE x.ref=external_title.ref) AND NOT EXISTS(SELECT 1 FROM external_watch w WHERE w.ref=external_title.ref) AND NOT EXISTS(SELECT 1 FROM external_decision d WHERE d.ref=external_title.ref) AND NOT EXISTS(SELECT 1 FROM swipe_candidate c WHERE c.ref=external_title.ref) AND NOT EXISTS(SELECT 1 FROM external_schedule e WHERE e.ref=external_title.ref)") suspend fun pruneTitles()
    @Query("DELETE FROM external_item WHERE listKey IN (SELECT `key` FROM external_list WHERE fetchedAt>0 AND fetchedAt<:before)") suspend fun expireItems(before:Long)
    @Query("UPDATE external_list SET fetchedAt=0 WHERE fetchedAt>0 AND fetchedAt<:before") suspend fun expireLists(before:Long)
    @Query("DELETE FROM external_link WHERE NOT EXISTS(SELECT 1 FROM external_title t WHERE t.ref=external_link.ref)") suspend fun pruneLinks()

    @Query("SELECT "+ENTRY+" FROM external_item i JOIN external_title t ON t.ref=i.ref WHERE i.listKey=:key ORDER BY i.position") suspend fun entries(key:String):List<ExternalEntryRow>
    @Query("SELECT l.* FROM external_item i JOIN external_link l ON l.ref=i.ref WHERE i.listKey=:key AND l.confirmed=1 ORDER BY l.source,l.id") suspend fun links(key:String):List<ExternalLinkRow>
    @Query("SELECT "+ENTRY+" FROM external_watch w JOIN external_title t ON t.ref=w.ref WHERE w.profile=:profile ORDER BY w.addedAt DESC") suspend fun watchEntries(profile:String):List<ExternalEntryRow>
    @Query("SELECT l.* FROM external_watch w JOIN external_link l ON l.ref=w.ref WHERE w.profile=:profile AND l.confirmed=1 ORDER BY l.source,l.id") suspend fun watchLinks(profile:String):List<ExternalLinkRow>
    @Query("SELECT * FROM external_link WHERE ref IN (:refs)") suspend fun linksOf(refs:List<String>):List<ExternalLinkRow>

    @Query("SELECT l.attribution FROM external_item i JOIN external_list l ON l.`key`=i.listKey WHERE i.ref=:ref LIMIT 1") suspend fun attribution(ref:String):String?
    @Query("SELECT COALESCE(MAX(position),-1)+1 FROM external_item WHERE listKey=:key") suspend fun nextPosition(key:String):Int
    @Query("SELECT COUNT(*) FROM external_title") suspend fun titleCount():Int
    @Query("SELECT "+MATCH+" FROM external_title WHERE ref>:after ORDER BY ref LIMIT :limit") suspend fun matchPage(after:String,limit:Int):List<ExternalMatchRow>
    @Query("SELECT "+MATCH+" FROM external_title WHERE ref IN (:refs)") suspend fun matchRows(refs:List<String>):List<ExternalMatchRow>
    /** Two different works of one external source with the same title and year cannot be told apart by title. */
    @Query("SELECT titleKey,year FROM external_title WHERE kind=:kind AND titleKey IN (:keys) GROUP BY space,titleKey,year HAVING COUNT(*)>1") suspend fun ambiguous(kind:String,keys:List<String>):List<AmbiguousTitle>
    @Query("SELECT "+CANDIDATE+" FROM managed_catalog WHERE hidden=0 AND kind=:kind AND source IN (:sources) AND identityTitle IN (:keys)") suspend fun candidatesByTitle(kind:String,sources:List<String>,keys:List<String>):List<CatalogCandidateRow>
    @Query("SELECT "+CANDIDATE+" FROM managed_catalog WHERE hidden=0 AND kind=:kind AND source IN (:sources) AND id IN (:ids)") suspend fun candidatesById(kind:String,sources:List<String>,ids:List<String>):List<CatalogCandidateRow>
    @Query("SELECT * FROM external_decision WHERE ref IN (:refs)") suspend fun decisions(refs:List<String>):List<ExternalDecisionRow>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun decide(row:ExternalDecisionRow)
    /** What the user said that these streams are not. */
    @Query("SELECT * FROM external_decision WHERE decision='REJECT' AND source IN (:sources) AND id IN (:ids)") suspend fun refusals(sources:List<String>,ids:List<String>):List<ExternalDecisionRow>
    @Query("DELETE FROM external_decision WHERE ref=:ref AND source=:source AND id=:id") suspend fun undecide(ref:String,source:String,id:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putLinks(rows:List<ExternalLinkRow>)
    @Query("DELETE FROM external_link WHERE ref=:ref AND source=:source AND id=:id") suspend fun removeLink(ref:String,source:String,id:String)
    @Query("UPDATE external_title SET state=:state,everAvailable=:ever,changedAt=:at WHERE ref=:ref") suspend fun state(ref:String,state:String,ever:Boolean,at:Long)

    @Query("SELECT * FROM logical_review WHERE kind=:kind AND decision='REJECT' AND identityTitle IN (:titles)") suspend fun rejectedPairs(kind:String,titles:List<String>):List<LogicalReview>
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun watch(row:ExternalWatchRow)
    @Query("DELETE FROM external_watch WHERE profile=:profile AND ref=:ref") suspend fun unwatch(profile:String,ref:String)
    @Query("SELECT ref FROM external_watch WHERE profile=:profile") fun observeWatch(profile:String):Flow<List<String>>
    @Query("SELECT * FROM external_watch WHERE notifiedAt IS NULL AND ref IN (SELECT ref FROM external_title WHERE state='AVAILABLE')") suspend fun newlyAvailable():List<ExternalWatchRow>
    @Query("UPDATE external_watch SET notifiedAt=:at WHERE profile=:profile AND ref=:ref") suspend fun notified(profile:String,ref:String,at:Long)
    @Query("UPDATE external_watch SET notifiedAt=NULL WHERE ref IN (SELECT ref FROM external_title WHERE state!='AVAILABLE')") suspend fun rearm()

    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putSession(row:SwipeSessionRow)
    @Insert suspend fun putCandidates(rows:List<SwipeCandidateRow>)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun vote(row:SwipeVoteRow)
    @Query("DELETE FROM swipe_vote WHERE sessionId=:session AND participant=:participant AND subject=:subject") suspend fun unvote(session:String,participant:String,subject:String)
    @Query("SELECT * FROM swipe_session WHERE profile=:profile ORDER BY updatedAt DESC LIMIT 20") suspend fun sessions(profile:String):List<SwipeSessionRow>
    @Query("SELECT * FROM swipe_candidate WHERE sessionId=:session ORDER BY position") suspend fun candidates(session:String):List<SwipeCandidateRow>
    @Query("SELECT * FROM swipe_vote WHERE sessionId=:session ORDER BY at") suspend fun votes(session:String):List<SwipeVoteRow>
    @Query("SELECT DISTINCT v.subject FROM swipe_vote v JOIN swipe_session s ON s.id=v.sessionId WHERE s.profile=:profile AND v.participant IN (:participants) AND v.value!=0 AND v.at>=:since") suspend fun rated(profile:String,participants:List<String>,since:Long):List<String>
    @Query("DELETE FROM swipe_session WHERE id=:id AND profile=:profile") suspend fun deleteSession(id:String,profile:String)
    @Query("DELETE FROM swipe_session WHERE id IN (SELECT id FROM swipe_session ORDER BY updatedAt DESC LIMIT -1 OFFSET 40)") suspend fun trimSessions()
    @Query("DELETE FROM swipe_candidate WHERE sessionId NOT IN (SELECT id FROM swipe_session)") suspend fun pruneCandidates()
    @Query("DELETE FROM swipe_vote WHERE sessionId NOT IN (SELECT id FROM swipe_session)") suspend fun pruneVotes()
}
/** Tables only: nothing existing is read, changed or removed. */
internal val COLLECTION_MIGRATION=object:Migration(16,17){
    override fun migrate(db:SupportSQLiteDatabase){
        for(sql in listOf(
            "CREATE TABLE IF NOT EXISTS media_collection (id TEXT NOT NULL,profile TEXT NOT NULL,name TEXT NOT NULL,filter TEXT NOT NULL,sort TEXT NOT NULL,hideSeen INTEGER NOT NULL,refreshHours INTEGER NOT NULL,visible INTEGER NOT NULL,position INTEGER NOT NULL,updatedAt INTEGER NOT NULL,PRIMARY KEY(id))",
            "CREATE INDEX IF NOT EXISTS index_media_collection_profile ON media_collection(profile)",
            "CREATE TABLE IF NOT EXISTS media_collection_source (collectionId TEXT NOT NULL,position INTEGER NOT NULL,type TEXT NOT NULL,value TEXT NOT NULL,label TEXT NOT NULL,PRIMARY KEY(collectionId,position))",
            "CREATE INDEX IF NOT EXISTS index_media_collection_source_type_value ON media_collection_source(type,value)",
            "CREATE TABLE IF NOT EXISTS external_list (`key` TEXT NOT NULL,title TEXT NOT NULL,description TEXT NOT NULL,attribution TEXT NOT NULL,kind TEXT NOT NULL,total INTEGER NOT NULL,language TEXT NOT NULL,fetchedAt INTEGER NOT NULL,attemptedAt INTEGER NOT NULL,problem TEXT NOT NULL,sealed BLOB NOT NULL,PRIMARY KEY(`key`))",
            "CREATE TABLE IF NOT EXISTS external_item (listKey TEXT NOT NULL,ref TEXT NOT NULL,position INTEGER NOT NULL,PRIMARY KEY(listKey,ref))",
            "CREATE INDEX IF NOT EXISTS index_external_item_ref ON external_item(ref)",
            "CREATE INDEX IF NOT EXISTS index_external_item_listKey_position ON external_item(listKey,position)",
            "CREATE TABLE IF NOT EXISTS external_title (ref TEXT NOT NULL,space TEXT NOT NULL,kind TEXT NOT NULL,title TEXT NOT NULL,titleKey TEXT NOT NULL,originalKey TEXT NOT NULL,year INTEGER,releaseDate INTEGER,state TEXT NOT NULL,everAvailable INTEGER NOT NULL,changedAt INTEGER NOT NULL,updatedAt INTEGER NOT NULL,sealed BLOB NOT NULL,PRIMARY KEY(ref))",
            "CREATE INDEX IF NOT EXISTS index_external_title_kind_titleKey ON external_title(kind,titleKey)",
            "CREATE TABLE IF NOT EXISTS external_link (ref TEXT NOT NULL,source TEXT NOT NULL,id TEXT NOT NULL,confirmed INTEGER NOT NULL,PRIMARY KEY(ref,source,id))",
            "CREATE INDEX IF NOT EXISTS index_external_link_source_id ON external_link(source,id)",
            "CREATE TABLE IF NOT EXISTS external_decision (ref TEXT NOT NULL,source TEXT NOT NULL,id TEXT NOT NULL,identityTitle TEXT NOT NULL,decision TEXT NOT NULL,updatedAt INTEGER NOT NULL,PRIMARY KEY(ref,source,id))",
            "CREATE TABLE IF NOT EXISTS external_watch (profile TEXT NOT NULL,ref TEXT NOT NULL,addedAt INTEGER NOT NULL,notifiedAt INTEGER,PRIMARY KEY(profile,ref))",
            "CREATE INDEX IF NOT EXISTS index_external_watch_ref ON external_watch(ref)",
            "CREATE TABLE IF NOT EXISTS swipe_session (id TEXT NOT NULL,profile TEXT NOT NULL,createdAt INTEGER NOT NULL,updatedAt INTEGER NOT NULL,sealed BLOB NOT NULL,PRIMARY KEY(id))",
            "CREATE INDEX IF NOT EXISTS index_swipe_session_profile_updatedAt ON swipe_session(profile,updatedAt)",
            "CREATE TABLE IF NOT EXISTS swipe_candidate (sessionId TEXT NOT NULL,position INTEGER NOT NULL,subject TEXT NOT NULL,kind TEXT NOT NULL,title TEXT NOT NULL,ref TEXT,source TEXT,id TEXT,PRIMARY KEY(sessionId,position))",
            "CREATE TABLE IF NOT EXISTS swipe_vote (sessionId TEXT NOT NULL,participant TEXT NOT NULL,subject TEXT NOT NULL,value INTEGER NOT NULL,at INTEGER NOT NULL,PRIMARY KEY(sessionId,participant,subject))",
            "CREATE INDEX IF NOT EXISTS index_swipe_vote_participant_subject ON swipe_vote(participant,subject)"
        ))db.execSQL(sql)
    }
}

/** Which physical item an accepted identity belongs to. Written together with the match, so a list can find
 * an item under any title without opening every stored match. Only local tokens, no readable identifier. */
@Entity(tableName="metadata_link",indices=[Index(value=["ref"]),Index(value=["id"])])
internal data class MetadataLinkRow(@PrimaryKey val key:String,val ref:String,val space:String,val source:String,val kind:String,val id:String)
@Dao internal interface MetadataLinkDao{
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(row:MetadataLinkRow)
    @Query("DELETE FROM metadata_link WHERE `key`=:key") suspend fun remove(key:String)
    @Query("SELECT l.* FROM metadata_link l JOIN metadata_match m ON m.`key`=l.`key` WHERE l.ref IN (:refs)") suspend fun byRef(refs:List<String>):List<MetadataLinkRow>
    @Query("SELECT l.* FROM metadata_link l JOIN metadata_match m ON m.`key`=l.`key` WHERE l.id IN (:ids)") suspend fun byItem(ids:List<String>):List<MetadataLinkRow>
    @Query("SELECT m.`key` FROM metadata_match m LEFT JOIN metadata_link l ON l.`key`=m.`key` WHERE l.`key` IS NULL") suspend fun unlinked():List<String>
}
internal val METADATA_LINK_MIGRATION=object:Migration(5,6){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("CREATE TABLE IF NOT EXISTS metadata_link (`key` TEXT NOT NULL,ref TEXT NOT NULL,space TEXT NOT NULL,source TEXT NOT NULL,kind TEXT NOT NULL,id TEXT NOT NULL,PRIMARY KEY(`key`))")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_metadata_link_ref ON metadata_link(ref)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_metadata_link_id ON metadata_link(id)")
    }
}
internal fun CatalogCrypto.externalSpace(namespace:String)=identityToken("external-space-v1",namespace.lowercase(java.util.Locale.ROOT))
internal fun CatalogCrypto.externalRef(namespace:String,kind:String,id:String)=identityToken("external-title-v1",namespace.lowercase(java.util.Locale.ROOT),kind,id)
