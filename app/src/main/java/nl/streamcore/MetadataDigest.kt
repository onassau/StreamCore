package nl.streamcore

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.lang.ref.SoftReference
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

/**
 * A stored description without its pictures. Rails, filters, search and recommendations look through all descriptions at once,
 * and need the genres, scores and names, never the poster and backdrop that make up nearly all of a record.
 * Derived data: it belongs to one stored description and disappears together with it, whoever removes or replaces that.
 */
@Entity(tableName="metadata_digest",foreignKeys=[ForeignKey(entity=MetadataCacheRow::class,parentColumns=["key"],childColumns=["key"],onDelete=ForeignKey.CASCADE)])
internal data class MetadataDigestRow(@PrimaryKey val key:String,val savedAt:Long,val sealed:ByteArray)

@Dao internal interface MetadataDigestDao{
    @Query("SELECT d.* FROM metadata_digest d JOIN metadata_cache c ON c.`key`=d.`key` AND c.savedAt=d.savedAt WHERE d.`key` IN (:keys)") suspend fun current(keys:List<String>):List<MetadataDigestRow>
    @Query("SELECT `key`,expiresAt,savedAt FROM metadata_cache WHERE `key`=:key") suspend fun stamp(key:String):MetadataCacheStamp?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(rows:List<MetadataDigestRow>)
    /** Only descriptions that are looked through need one. */
    @Query("DELETE FROM metadata_digest WHERE `key` NOT IN (SELECT `key` FROM metadata_cache ORDER BY rowid DESC LIMIT :keep)") suspend fun trim(keep:Int)
    @Query("SELECT COUNT(*) FROM metadata_digest") suspend fun count():Int
}
/** A new table only; it fills itself the first time that all descriptions are looked through. */
internal val DIGEST_MIGRATION=object:Migration(8,9){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("CREATE TABLE IF NOT EXISTS metadata_digest (`key` TEXT NOT NULL, savedAt INTEGER NOT NULL, sealed BLOB NOT NULL, PRIMARY KEY(`key`), FOREIGN KEY(`key`) REFERENCES metadata_cache(`key`) ON UPDATE NO ACTION ON DELETE CASCADE)")
    }
}

/** What was read before, for as long as the process has room for it. A description that is saved again has another time. */
internal class DigestMemory{
    class Known(val savedAt:Long,val entry:MetadataFilterEntry?)
    @Volatile private var held=SoftReference(ConcurrentHashMap<String,Known>())
    @Synchronized fun known():ConcurrentHashMap<String,Known> = held.get() ?: ConcurrentHashMap<String,Known>().also{held=SoftReference(it)}
    fun forget(key:String){known().remove(key)}
    fun clear(){known().clear()}
}

/** The descriptions of these [stamps] without their pictures; one that cannot be read is left out. */
internal suspend fun MetadataCache.digests(stamps:List<MetadataCacheStamp>):Map<String,MetadataFilterEntry>{
    val memory=db.digestMemory.known()
    // A look through all reads a thousand descriptions at most; what is beyond that belongs to removed ones.
    if(memory.size>2000)memory.clear()
    for(batch in stamps.filter{memory[it.key]?.savedAt!=it.savedAt}.chunked(200)){
        currentCoroutineContext().ensureActive()
        val stored=db.digests().current(batch.map{it.key}).associateBy{it.key}
        val fresh=mutableListOf<MetadataDigestRow>()
        for(stamp in batch){
            val row=stored[stamp.key]?.takeIf{it.savedAt==stamp.savedAt}
            val entry=row?.let{runCatching{filterEntry(stamp.key,JSONObject(unpackText(crypto.openBytes("metadata-digest:"+stamp.key,it.sealed))))}.getOrNull()}
            if(entry!=null){memory[stamp.key]=DigestMemory.Known(stamp.savedAt,entry);continue}
            currentCoroutineContext().ensureActive()
            // Its first time: read the whole record once and keep what was needed of it.
            val whole=db.cache().retained(stamp.key) ?: continue
            val json=runCatching{JSONObject(openMetadata(crypto,stamp.key,whole.sealed)).apply{remove("poster");remove("backdrop")}}.getOrNull()
            val found=json?.let{runCatching{filterEntry(stamp.key,it)}.getOrNull()}
            memory[stamp.key]=DigestMemory.Known(whole.savedAt,found)
            if(found!=null)fresh+=MetadataDigestRow(stamp.key,whole.savedAt,crypto.sealBytes("metadata-digest:"+stamp.key,packText(json.toString())))
        }
        // Another screen may remove a description in the meantime; then there is nothing to keep a digest for.
        if(fresh.isNotEmpty())db.withTransaction{db.digests().put(fresh.filter{db.digests().stamp(it.key)?.savedAt==it.savedAt})}
    }
    return buildMap{for(stamp in stamps)memory[stamp.key]?.entry?.let{put(stamp.key,it)}}
}
internal suspend fun MetadataCache.digest(key:String):MetadataFilterEntry? = db.digests().stamp(key)?.let{digests(listOf(it))[key]}
