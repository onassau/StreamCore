package nl.streamcore

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONObject

@Entity(tableName="metadata_cache")
internal data class MetadataCacheRow(@PrimaryKey val key:String,val expiresAt:Long,val savedAt:Long,val sealed:ByteArray)

@Entity(tableName="metadata_check",indices=[Index(value=["expiresAt"])])
internal data class MetadataCheckRow(@PrimaryKey val key:String,val expiresAt:Long,val checkedAt:Long)

@Entity(tableName="metadata_match")
internal data class MetadataMatchRow(@PrimaryKey val key:String,val savedAt:Long,val sealed:ByteArray)

internal data class MetadataPayloadSize(val key:String,val bytes:Long)
internal data class CachedMetadata(val record:MetadataRecord,val stale:Boolean,val savedAt:Long)
internal data class MetadataCacheStamp(val key:String,val expiresAt:Long,val savedAt:Long)
internal data class SearchEvidenceStamp(val key:String,val expiresAt:Long,val savedAt:Long,val matchSavedAt:Long?)
internal data class MetadataFilterEntry(val record:MetadataRecord,val identity:MetadataFilterIdentity?,val language:String?)

@Dao internal interface MetadataCacheDao {
    @Query("SELECT COUNT(*) FROM metadata_check WHERE `key` IN (:keys) AND expiresAt>:now AND checkedAt<=:now")
    suspend fun recentChecks(keys:List<String>,now:Long):Int
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putChecks(rows:List<MetadataCheckRow>)
    @Query("DELETE FROM metadata_check WHERE expiresAt<=:now OR checkedAt>:now") suspend fun pruneChecks(now:Long)
    @Query("DELETE FROM metadata_check WHERE `key` IN (SELECT `key` FROM metadata_check ORDER BY checkedAt DESC LIMIT -1 OFFSET 100000)") suspend fun trimChecks()
    @Query("DELETE FROM metadata_check") suspend fun clearChecks()
    @Query("SELECT c.`key`,c.expiresAt,c.savedAt,m.savedAt AS matchSavedAt FROM metadata_cache c LEFT JOIN metadata_match m ON m.`key`=c.`key` ORDER BY c.`key` LIMIT 1000")
    fun searchEvidenceStamps():kotlinx.coroutines.flow.Flow<List<SearchEvidenceStamp>>
    @Query("SELECT `key`,expiresAt,savedAt FROM metadata_cache ORDER BY `key` LIMIT 1000")
    fun stamps():kotlinx.coroutines.flow.Flow<List<MetadataCacheStamp>>
    @Query("SELECT * FROM metadata_cache WHERE `key`=:key AND expiresAt>:now LIMIT 1")
    suspend fun get(key:String,now:Long):MetadataCacheRow?
    @Query("SELECT * FROM metadata_cache WHERE `key`=:key LIMIT 1") suspend fun retained(key:String):MetadataCacheRow?
    @Query("SELECT `key`,length(sealed) AS bytes FROM metadata_cache ORDER BY savedAt DESC,`key`") suspend fun payloadSizes():List<MetadataPayloadSize>
    @Query("DELETE FROM metadata_cache WHERE `key` IN (:keys)") suspend fun removePayloads(keys:List<String>)
    @Query("SELECT * FROM metadata_cache WHERE `key`=:key LIMIT 1")
    fun watch(key:String):kotlinx.coroutines.flow.Flow<MetadataCacheRow?>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(row:MetadataCacheRow)
    @Query("DELETE FROM metadata_cache WHERE `key`=:key") suspend fun remove(key:String)
    @Query("DELETE FROM metadata_cache WHERE expiresAt<=:now") suspend fun prune(now:Long)
    @Query("DELETE FROM metadata_cache WHERE `key` IN (SELECT `key` FROM metadata_cache ORDER BY savedAt DESC LIMIT -1 OFFSET 1000)")
    suspend fun trim()
    @Query("SELECT `key` FROM metadata_cache WHERE savedAt<:before") suspend fun olderThan(before:Long):List<String>
    @Query("DELETE FROM metadata_cache") suspend fun clear()
    @Query("SELECT * FROM metadata_match WHERE `key`=:key") suspend fun match(key:String):MetadataMatchRow?
    @Query("SELECT * FROM metadata_match WHERE `key` IN (:keys)") suspend fun matches(keys:List<String>):List<MetadataMatchRow>
    @Query("SELECT * FROM metadata_cache WHERE `key` IN (:keys)") suspend fun evidenceRecords(keys:List<String>):List<MetadataCacheRow>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putMatch(row:MetadataMatchRow)
    @Query("DELETE FROM metadata_match WHERE `key`=:key") suspend fun removeMatch(key:String)
    @Query("DELETE FROM metadata_match") suspend fun clearMatches()
    @Query("SELECT COUNT(*) FROM metadata_match") suspend fun matchCount():Int
    @Query("SELECT `key` FROM metadata_match") suspend fun matchKeys():List<String>
}
@Database(entities=[MetadataCacheRow::class,MetadataMatchRow::class,MetadataCheckRow::class,
    KnowledgeRequestRow::class,KnowledgePeerRow::class,KnowledgeDecisionRow::class,KnowledgeAuditRow::class,
    KnowledgeChangeRow::class,MetadataLinkRow::class,MetadataRatingRow::class,PersonRow::class,MetadataDigestRow::class],version=9,exportSchema=false)
internal abstract class MetadataCacheDb:RoomDatabase(){
    abstract fun cache():MetadataCacheDao
    abstract fun knowledge():KnowledgeDao
    abstract fun links():MetadataLinkDao
    abstract fun ratings():MetadataRatingDao
    abstract fun people():PersonDao
    abstract fun digests():MetadataDigestDao
    internal val digestMemory=DigestMemory()
    companion object {
        val MIGRATION_1_2=object:Migration(1,2){
            override fun migrate(db:SupportSQLiteDatabase){db.execSQL("CREATE TABLE IF NOT EXISTS metadata_match (`key` TEXT NOT NULL PRIMARY KEY, savedAt INTEGER NOT NULL, sealed BLOB NOT NULL)")}
        }
        val MIGRATION_2_3=object:Migration(2,3){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS metadata_check (`key` TEXT NOT NULL PRIMARY KEY, expiresAt INTEGER NOT NULL, checkedAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_metadata_check_expiresAt ON metadata_check(expiresAt)")
            }
        }
        val MIGRATION_3_4=object:Migration(3,4){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS knowledge_request (`ref` TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, source TEXT NOT NULL, id TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, state TEXT NOT NULL, targets TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_request_kind_source_id ON knowledge_request(kind,source,id)")
                db.execSQL("CREATE TABLE IF NOT EXISTS knowledge_peer (`ref` TEXT NOT NULL, peer TEXT NOT NULL, label TEXT NOT NULL, state TEXT NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(`ref`,peer))")
                db.execSQL("CREATE TABLE IF NOT EXISTS knowledge_decision (`key` TEXT NOT NULL PRIMARY KEY, item TEXT NOT NULL, status TEXT NOT NULL, updatedAt INTEGER NOT NULL, sealed BLOB NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_decision_item ON knowledge_decision(item)")
                db.execSQL("CREATE TABLE IF NOT EXISTS knowledge_audit (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `at` INTEGER NOT NULL, `action` TEXT NOT NULL, outcome TEXT NOT NULL, amount INTEGER NOT NULL)")
            }
        }
        val MIGRATION_4_5=object:Migration(4,5){
            override fun migrate(db:SupportSQLiteDatabase){
                db.execSQL("CREATE TABLE IF NOT EXISTS knowledge_change (kind TEXT NOT NULL, source TEXT NOT NULL, id TEXT NOT NULL, `at` INTEGER NOT NULL, PRIMARY KEY(kind,source,id))")
            }
        }
        val MIGRATION_5_6=METADATA_LINK_MIGRATION
        val MIGRATION_6_7=RATING_MIGRATION
        val MIGRATION_7_8=PERSON_MIGRATION
        val MIGRATION_8_9=DIGEST_MIGRATION
        @Volatile private var instance:MetadataCacheDb?=null
        fun get(context:Context):MetadataCacheDb=instance ?: synchronized(this){
            instance ?: Room.databaseBuilder(context.applicationContext,MetadataCacheDb::class.java,"metadata-cache.db").addMigrations(MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4,MIGRATION_4_5,MIGRATION_5_6,MIGRATION_6_7,MIGRATION_7_8,MIGRATION_8_9).build().also{instance=it}
        }
    }
}

internal class MetadataCache(internal val db:MetadataCacheDb,internal val crypto:CatalogCrypto,private val catalog:CatalogDb?=null){
    /** Unpublish only the exact active bucket, before changing its evidence. Unknown locator fails closed. */
    private suspend fun invalidateLocator(identity:MetadataFilterIdentity?,invalidateAll:()->Unit){
        val cat=catalog
        if(cat==null || identity==null){invalidateAll();return}
        cat.withTransaction{
            val title=cat.catalog().identityBucketForLocator(identity.source,identity.id,identity.kind,identity.title,identity.releaseDate)
            if(title.isNullOrBlank())invalidateAll()
            else{
                val dao=cat.identityIndex()
                dao.unpublish(identity.kind,title)
                // In front of what else is on screen, but not before it: the lookups of the other cards go on meanwhile.
                // The 0 marks a title that was just matched: ProgressiveIdentityRunner compares it without waiting for posters.
                dao.putPending(listOf(PendingIdentity(identity.kind,title,1,0L)))
                dao.trimQueue()
            }
        }
    }
    private suspend fun link(key:String,identity:MetadataFilterIdentity?,match:RememberedMetadataMatch){
        if(identity==null)db.links().remove(key)
        else db.links().put(MetadataLinkRow(key,crypto.externalRef(match.provider,match.kind,match.externalId),crypto.externalSpace(match.provider),identity.source,identity.kind,identity.id))
    }
    /** Matches from before the link table. A match has no locator; its item is found through the visible catalog. */
    suspend fun backfillLinks(rows:List<MetadataFilterIdentity>,unlinked:Set<String>){
        for(identity in rows)for(language in metadataLanguages.keys){
            val key=identity.key(language)
            if(key in unlinked)match(key)?.let{link(key,identity,it)}
        }
    }
    suspend fun read(key:String,now:Long=System.currentTimeMillis()):MetadataRecord?{
        return readState(key,now)?.record
    }
    suspend fun readState(key:String,now:Long=System.currentTimeMillis()):CachedMetadata?{
        val row=db.cache().retained(key) ?: return null
        return decode(row,now)?.let{CachedMetadata(it,row.expiresAt<=now,row.savedAt)}
    }
    fun watch(key:String)=db.cache().watch(key)
    fun decode(row:MetadataCacheRow,now:Long=System.currentTimeMillis()):MetadataRecord?{
        return runCatching{decodeJson(JSONObject(crypto.open("metadata:"+row.key,row.sealed)))}.getOrNull()
    }
    fun stamps()=db.cache().stamps()
    suspend fun filterEntry(key:String,now:Long):MetadataFilterEntry?{
        val row=db.cache().retained(key) ?: return null
        return runCatching{filterEntry(key,JSONObject(crypto.open("metadata:"+key,row.sealed)))}.getOrNull()
    }
    internal fun filterEntry(key:String,j:JSONObject):MetadataFilterEntry?{
        val record=decodeJson(j) ?: return null
        val l=j.optJSONObject("locator")
        val lang=l?.optString("language")
        val identity=l?.let{MetadataFilterIdentity(it.getString("source"),it.getString("id"),it.getString("title"),
            it.getString("kind"),if(it.isNull("releaseDate"))null else it.getLong("releaseDate"))}
        if(identity!=null && (lang==null || identity.key(lang)!=key || identity.kind!=record.kind))return null
        return MetadataFilterEntry(record,identity,lang)
    }
    suspend fun save(key:String,record:MetadataRecord,now:Long=System.currentTimeMillis(),
        identity:MetadataFilterIdentity?=null,language:String?=null,match:RememberedMetadataMatch?=null,
        refreshOf:CachedMetadata?=null,expectedMatch:RememberedMetadataMatch?=null,requireUnchanged:Boolean=false,guard:(suspend ()->Boolean)?=null,lease:(()->Unit)?=null):Boolean{
        require(match==null || match.valid() && match.externalId==record.externalId && match.provider==record.provider && match.kind==record.kind)
        require(identity==null || language!=null && identity.key(language)==key && identity.kind==record.kind)
        require(record.valid())
        val j=encodeJson(record)
        if(identity!=null)j.put("locator",JSONObject().put("source",identity.source).put("id",identity.id)
            .put("title",identity.title).put("kind",identity.kind).put("releaseDate",identity.releaseDate ?: JSONObject.NULL).put("language",language))
        var committed=false
        val write:suspend (()->Unit)->Unit = write@{ invalidateAll ->
            if(guard!=null && !guard())return@write
            // All production cache mutations share this lease; do not invalidate on failed CAS.
            if(requireUnchanged || refreshOf!=null){
                val current=db.cache().retained(key)
                if(this@MetadataCache.match(key)!=expectedMatch || (refreshOf==null && current!=null) ||
                    (refreshOf!=null && (current==null || current.savedAt!=refreshOf.savedAt || decode(current)!=refreshOf.record)))return@write
            }
            invalidateLocator(identity,invalidateAll)
        db.withTransaction {
            val before=if(match==null)null else this@MetadataCache.match(key)
            if(match!=null && db.cache().match(key)==null)require(db.cache().matchCount()<100_000){tr("Limiet opgeslagen matches bereikt")}
            db.cache().put(MetadataCacheRow(key,now+MetadataProtocol.TTL,now,crypto.seal("metadata:"+key,j.toString())))
            val payloads=db.cache().payloadSizes()
            var bytes=0L
            val evict=mutableListOf<String>()
            for(payload in payloads.take(1000)){
                if(bytes+payload.bytes>100L*MIB)evict.add(payload.key) else bytes+=payload.bytes
            }
            // Evicting a legacy payload can remove identity evidence. Durable matches survive eviction.
            val removed=(payloads.drop(1000).map{it.key}+evict).filter{it!=key}
            for(batch in removed.chunked(128)){
                val remembered=db.cache().matches(batch).map{it.key}.toSet()
                if(batch.any{it !in remembered})invalidateAll()
            }
            db.cache().trim()
            for(batch in evict.chunked(256))db.cache().removePayloads(batch)
            if(match==null)db.cache().removeMatch(key)
            else {
                db.cache().putMatch(MetadataMatchRow(key,now,crypto.seal("metadata-match:"+key,match.json())))
                link(key,identity,match)
                if(identity!=null && match.origin in OWN_ORIGINS && (before==null || !before.sameIdentity(match) || before.origin!=match.origin))
                    db.knowledge().putChange(KnowledgeChangeRow(identity.kind,identity.source,identity.id,now))
            }
        }
        db.digestMemory.forget(key)
        committed=true
        }
        if(lease==null)IdentityPublication.mutateScoped(write) else write(lease)
        return committed
    }
    suspend fun match(key:String):RememberedMetadataMatch?=db.cache().match(key)?.let{row->
        runCatching{RememberedMetadataMatch.decode(crypto.open("metadata-match:"+key,row.sealed))}.getOrNull()
    }
    /** All-or-nothing commit of received identities. Payloads are only removed when a different
     * automatic identity is replaced; a received description follows separately. False means local evidence changed; the caller must re-evaluate. */
    suspend fun commitPeers(writes:List<PeerWrite>,observed:Map<String,RememberedMetadataMatch?>,
        decisions:List<KnowledgeDecisionRow>,audit:List<KnowledgeAuditRow>,guard:suspend ()->Boolean):Boolean{
        require(writes.size<=BundleWire.MAX_WRITES && decisions.size<=BundleWire.MAX_WRITES)
        require(writes.all{it.match.valid() && it.match.peer && it.match.kind==it.identity.kind})
        var committed=false
        IdentityPublication.mutateScoped{invalidateAll->
            if(!guard() || observed.any{(key,value)->match(key)!=value})return@mutateScoped
            for(w in writes)invalidateLocator(w.identity,invalidateAll)
            val now=System.currentTimeMillis()
            db.withTransaction{
                require(db.cache().matchCount()+writes.size<=100_000){tr("Limiet opgeslagen matches bereikt")}
                for(w in writes.filter{it.replace})for(l in metadataLanguages.keys){
                    db.cache().remove(w.identity.key(l));db.cache().removeMatch(w.identity.key(l))
                }
                for(w in writes){
                    val key=w.identity.key(w.language)
                    db.cache().putMatch(MetadataMatchRow(key,now,crypto.seal("metadata-match:"+key,w.match.json())))
                    link(key,w.identity,w.match)
                }
                decisions.forEach{db.knowledge().putDecision(it)}
                audit.forEach{db.knowledge().audit(it)}
                db.knowledge().trimDecisions();db.knowledge().trimAudit()
            }
            committed=true
        }
        return committed
    }
    /** Explicit local decision over a received conflict: old identities and their descriptions are
     * replaced in every language, so no contradicting evidence remains for this physical item. */
    suspend fun replaceByUser(identity:MetadataFilterIdentity,language:String,match:RememberedMetadataMatch,decision:KnowledgeDecisionRow)=
        IdentityPublication.mutateScoped{invalidateAll->
            require(match.valid() && match.origin=="MANUAL" && match.kind==identity.kind && language in metadataLanguages)
            invalidateLocator(identity,invalidateAll)
            val key=identity.key(language)
            db.withTransaction{
                for(l in metadataLanguages.keys){db.cache().remove(identity.key(l));db.cache().removeMatch(identity.key(l))}
                db.cache().putMatch(MetadataMatchRow(key,System.currentTimeMillis(),crypto.seal("metadata-match:"+key,match.json())))
                link(key,identity,match)
                db.knowledge().putDecision(decision)
                db.knowledge().audit(KnowledgeAuditRow(at=System.currentTimeMillis(),action="REVIEW",outcome="ACCEPTED",amount=1))
            }
        }
    suspend fun remove(key:String,identity:MetadataFilterIdentity?=null,language:String?=null)=IdentityPublication.mutateScoped{invalidateAll->
        require(identity==null || language!=null && identity.key(language)==key)
        invalidateLocator(identity,invalidateAll)
        db.withTransaction{db.cache().remove(key);db.cache().removeMatch(key)}
    }
    /** Removes descriptions that were delivered before [before]. The match stays, so the title is fetched again when it is shown. */
    suspend fun expire(before:Long):Int{
        val old=db.cache().olderThan(before);if(old.isEmpty())return 0
        IdentityPublication.mutateScoped{invalidateAll->db.withTransaction{
            for(batch in old.chunked(128)){
                // A description without a match can be the only identity evidence of a title.
                if(db.cache().matches(batch).size<batch.size)invalidateAll()
                db.cache().removePayloads(batch)
            }
        }}
        return old.size
    }
    suspend fun clear()=IdentityPublication.mutate{db.withTransaction{db.cache().clear();db.cache().clearMatches();db.cache().clearChecks();db.ratings().clear();db.people().clear()};db.digestMemory.clear()}
    companion object{
        /** Record only: no locator, provider item, account or profile. */
        fun encodeJson(record:MetadataRecord)=JSONObject().put("provider",record.provider).put("externalId",record.externalId)
            .put("title",record.title).put("kind",record.kind).put("year",record.year ?: JSONObject.NULL)
            .put("overview",record.overview).put("rating",record.rating ?: JSONObject.NULL).put("votes",record.votes ?: JSONObject.NULL)
            .apply{
                record.posterBase64?.let{put("poster",it)}
                record.extended?.let{put("extended",MetadataExtendedCodec.encode(it))}
                record.details?.let{d->put("details",MetadataDetailCodec.encode(d));d.backdropBase64?.let{put("backdrop",it)}}
            }
        fun decodeJson(j:JSONObject):MetadataRecord? =
                MetadataRecord(j.getString("provider"),j.getString("externalId"),j.getString("title"),j.getString("kind"),
                    j.optInt("year").takeIf{it!=0},j.getString("overview"),
                    if(j.isNull("rating"))null else j.getDouble("rating"),
                    if(j.isNull("votes"))null else j.getInt("votes"),
                    j.optString("poster","").takeUnless{it.isBlank() || it=="null"},
                    MetadataDetailCodec.parse(j.optString("details","").takeIf{it.isNotBlank()},j.getString("kind"),j.optString("backdrop","").takeIf{it.isNotBlank()}),
                    MetadataExtendedCodec.parse(j.optString("extended","").takeIf{it.isNotBlank()})).takeIf{it.valid()}
        /** Identities found or chosen here; received knowledge is never passed on by itself. */
        val OWN_ORIGINS=setOf("MANUAL","AUTO_TITLE","AUTO_VISUAL")
    }
}
