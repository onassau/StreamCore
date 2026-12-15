package nl.streamcore

import android.content.Context
import androidx.room.*
import org.json.JSONObject

@Entity(tableName="metadata_cache")
internal data class MetadataCacheRow(@PrimaryKey val key:String,val expiresAt:Long,val savedAt:Long,val sealed:ByteArray)

@Dao internal interface MetadataCacheDao {
    @Query("SELECT * FROM metadata_cache WHERE `key`=:key AND expiresAt>:now LIMIT 1")
    suspend fun get(key:String,now:Long):MetadataCacheRow?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(row:MetadataCacheRow)
    @Query("DELETE FROM metadata_cache WHERE `key`=:key") suspend fun remove(key:String)
    @Query("DELETE FROM metadata_cache WHERE expiresAt<=:now") suspend fun prune(now:Long)
    @Query("DELETE FROM metadata_cache WHERE `key` IN (SELECT `key` FROM metadata_cache ORDER BY savedAt DESC LIMIT -1 OFFSET 1000)")
    suspend fun trim()
    @Query("DELETE FROM metadata_cache") suspend fun clear()
}
@Database(entities=[MetadataCacheRow::class],version=1,exportSchema=false)
internal abstract class MetadataCacheDb:RoomDatabase(){
    abstract fun cache():MetadataCacheDao
    companion object {
        @Volatile private var instance:MetadataCacheDb?=null
        fun get(context:Context):MetadataCacheDb=instance ?: synchronized(this){
            instance ?: Room.databaseBuilder(context.applicationContext,MetadataCacheDb::class.java,"metadata-cache.db").build().also{instance=it}
        }
    }
}

internal class MetadataCache(private val db:MetadataCacheDb,private val crypto:CatalogCrypto){
    suspend fun read(key:String,now:Long=System.currentTimeMillis()):MetadataRecord?{
        val row=db.cache().get(key,now) ?: return null
        return runCatching{
            val j=JSONObject(crypto.open("metadata:"+key,row.sealed))
            MetadataRecord(j.getString("provider"),j.getString("externalId"),j.getString("title"),j.getString("kind"),
                j.optInt("year").takeIf{it!=0},j.getString("overview"),
                if(j.isNull("rating"))null else j.getDouble("rating"),
                if(j.isNull("votes"))null else j.getInt("votes")).takeIf{it.valid()}
        }.getOrNull()
    }
    suspend fun save(key:String,record:MetadataRecord,now:Long=System.currentTimeMillis()){
        require(record.valid())
        val j=JSONObject().put("provider",record.provider).put("externalId",record.externalId)
            .put("title",record.title).put("kind",record.kind).put("year",record.year ?: JSONObject.NULL)
            .put("overview",record.overview).put("rating",record.rating ?: JSONObject.NULL).put("votes",record.votes ?: JSONObject.NULL)
        db.withTransaction {
            db.cache().prune(now)
            db.cache().put(MetadataCacheRow(key,now+MetadataProtocol.TTL,now,crypto.seal("metadata:"+key,j.toString())))
            db.cache().trim()
        }
    }
    suspend fun remove(key:String)=db.cache().remove(key)
    suspend fun clear()=db.cache().clear()
}
