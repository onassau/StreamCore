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
    @Query("DELETE FROM metadata_cache") suspend fun clear()
    @Query("SELECT * FROM metadata_match WHERE `key`=:key") suspend fun match(key:String):MetadataMatchRow?
    @Query("SELECT * FROM metadata_match WHERE `key` IN (:keys)") suspend fun matches(keys:List<String>):List<MetadataMatchRow>
    @Query("SELECT * FROM metadata_cache WHERE `key` IN (:keys)") suspend fun evidenceRecords(keys:List<String>):List<MetadataCacheRow>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun putMatch(row:MetadataMatchRow)
    @Query("DELETE FROM metadata_match WHERE `key`=:key") suspend fun removeMatch(key:String)
    @Query("DELETE FROM metadata_match") suspend fun clearMatches()
    @Query("SELECT COUNT(*) FROM metadata_match") suspend fun matchCount():Int
}
@Database(entities=[MetadataCacheRow::class,MetadataMatchRow::class,MetadataCheckRow::class],version=3,exportSchema=false)
internal abstract class MetadataCacheDb:RoomDatabase(){
    abstract fun cache():MetadataCacheDao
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
        @Volatile private var instance:MetadataCacheDb?=null
        fun get(context:Context):MetadataCacheDb=instance ?: synchronized(this){
            instance ?: Room.databaseBuilder(context.applicationContext,MetadataCacheDb::class.java,"metadata-cache.db").addMigrations(MIGRATION_1_2,MIGRATION_2_3).build().also{instance=it}
        }
    }
}

internal class MetadataCache(private val db:MetadataCacheDb,private val crypto:CatalogCrypto,private val catalog:CatalogDb?=null){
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
                dao.putPending(listOf(PendingIdentity(identity.kind,title,2,System.currentTimeMillis())))
                dao.trimQueue()
            }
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
    private fun decodeJson(j:JSONObject):MetadataRecord? =
            MetadataRecord(j.getString("provider"),j.getString("externalId"),j.getString("title"),j.getString("kind"),
                j.optInt("year").takeIf{it!=0},j.getString("overview"),
                if(j.isNull("rating"))null else j.getDouble("rating"),
                if(j.isNull("votes"))null else j.getInt("votes"),
                j.optString("poster","").takeUnless{it.isBlank() || it=="null"},
                MetadataDetailCodec.parse(j.optString("details","").takeIf{it.isNotBlank()},j.getString("kind"),j.optString("backdrop","").takeIf{it.isNotBlank()}),
                MetadataExtendedCodec.parse(j.optString("extended","").takeIf{it.isNotBlank()})).takeIf{it.valid()}
    fun stamps()=db.cache().stamps()
    suspend fun filterEntry(key:String,now:Long):MetadataFilterEntry?{
        val row=db.cache().retained(key) ?: return null
        return runCatching{
            val j=JSONObject(crypto.open("metadata:"+key,row.sealed))
            val record=decodeJson(j) ?: return null
            val l=j.optJSONObject("locator")
            val lang=l?.optString("language")
            val identity=l?.let{MetadataFilterIdentity(it.getString("source"),it.getString("id"),it.getString("title"),
                it.getString("kind"),if(it.isNull("releaseDate"))null else it.getLong("releaseDate"))}
            if(identity!=null && (lang==null || identity.key(lang)!=key || identity.kind!=record.kind))return null
            MetadataFilterEntry(record,identity,lang)
        }.getOrNull()
    }
    suspend fun save(key:String,record:MetadataRecord,now:Long=System.currentTimeMillis(),
        identity:MetadataFilterIdentity?=null,language:String?=null,match:RememberedMetadataMatch?=null,
        refreshOf:CachedMetadata?=null,expectedMatch:RememberedMetadataMatch?=null,requireUnchanged:Boolean=false,guard:(suspend ()->Boolean)?=null,lease:(()->Unit)?=null):Boolean{
        require(match==null || match.valid() && match.externalId==record.externalId && match.provider==record.provider && match.kind==record.kind)
        require(identity==null || language!=null && identity.key(language)==key && identity.kind==record.kind)
        require(record.valid())
        val j=JSONObject().put("provider",record.provider).put("externalId",record.externalId)
            .put("title",record.title).put("kind",record.kind).put("year",record.year ?: JSONObject.NULL)
            .put("overview",record.overview).put("rating",record.rating ?: JSONObject.NULL).put("votes",record.votes ?: JSONObject.NULL)
            .apply{
                if(identity!=null)put("locator",JSONObject().put("source",identity.source).put("id",identity.id)
                    .put("title",identity.title).put("kind",identity.kind).put("releaseDate",identity.releaseDate ?: JSONObject.NULL).put("language",language))
                record.posterBase64?.let{put("poster",it)}
                record.extended?.let{put("extended",MetadataExtendedCodec.encode(it))}
                record.details?.let{d->put("details",MetadataDetailCodec.encode(d));d.backdropBase64?.let{put("backdrop",it)}}
            }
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
            if(match!=null && db.cache().match(key)==null)require(db.cache().matchCount()<100_000){"Limiet opgeslagen matches bereikt"}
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
            else {db.cache().putMatch(MetadataMatchRow(key,now,crypto.seal("metadata-match:"+key,match.json())))}
        }
        committed=true
        }
        if(lease==null)IdentityPublication.mutateScoped(write) else write(lease)
        return committed
    }
    suspend fun match(key:String):RememberedMetadataMatch?=db.cache().match(key)?.let{row->
        runCatching{RememberedMetadataMatch.decode(crypto.open("metadata-match:"+key,row.sealed))}.getOrNull()
    }
    suspend fun remove(key:String,identity:MetadataFilterIdentity?=null,language:String?=null)=IdentityPublication.mutateScoped{invalidateAll->
        require(identity==null || language!=null && identity.key(language)==key)
        invalidateLocator(identity,invalidateAll)
        db.withTransaction{db.cache().remove(key);db.cache().removeMatch(key)}
    }
    suspend fun clear()=IdentityPublication.mutate{db.withTransaction{db.cache().clear();db.cache().clearMatches();db.cache().clearChecks()}}
}
