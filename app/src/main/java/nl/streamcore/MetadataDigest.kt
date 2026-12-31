package nl.streamcore

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * What [KnownTitles] needs of a stored description, so that looking through all of them does not open each whole record.
 * Derived data: it belongs to one stored description and disappears together with it, whoever removes or replaces that. A row
 * that is here therefore always fits its description. [savedAt] is no longer used.
 */
@Entity(tableName="metadata_digest",foreignKeys=[ForeignKey(entity=MetadataCacheRow::class,parentColumns=["key"],childColumns=["key"],onDelete=ForeignKey.CASCADE)])
internal data class MetadataDigestRow(@PrimaryKey val key:String,val savedAt:Long,val sealed:ByteArray)

@Dao internal interface MetadataDigestDao{
    @Query("SELECT `key`,rowid AS place,sealed FROM metadata_digest WHERE rowid>=:from ORDER BY rowid LIMIT :limit") suspend fun since(from:Long,limit:Int):List<SealedRow>
    @Query("SELECT `key`,rowid AS place,sealed FROM metadata_digest WHERE `key` IN (:keys)") suspend fun some(keys:List<String>):List<SealedRow>
    @Query("SELECT `key` FROM metadata_digest") suspend fun keys():List<String>
    @Query("SELECT COUNT(*) FROM metadata_digest") suspend fun count():Int
    @Query("SELECT COUNT(*) FROM metadata_cache") suspend fun descriptions():Int
    @Query("SELECT `key` FROM metadata_cache WHERE `key` NOT IN (SELECT `key` FROM metadata_digest) LIMIT :limit") suspend fun missing(limit:Int):List<String>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(rows:List<MetadataDigestRow>)
    @Query("SELECT savedAt FROM metadata_cache WHERE `key`=:key") suspend fun savedAt(key:String):Long?
    @Query("SELECT COUNT(*) FROM metadata_digest WHERE `key`=:key") suspend fun has(key:String):Int
    @Transaction suspend fun fill(rows:List<Pair<Long,MetadataDigestRow>>){for((time,row) in rows)if(savedAt(row.key)==time && has(row.key)==0)put(listOf(row))}
    @Query("SELECT `key`,rowid AS place,sealed FROM metadata_match WHERE rowid>=:from ORDER BY rowid LIMIT :limit") suspend fun matchesSince(from:Long,limit:Int):List<SealedRow>
    @Query("SELECT `key`,rowid AS place,sealed FROM metadata_match WHERE `key` IN (:keys)") suspend fun someMatches(keys:List<String>):List<SealedRow>
}
/** A new table only; it fills itself the first time that all descriptions are looked through. */
internal val DIGEST_MIGRATION=object:Migration(8,9){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("CREATE TABLE IF NOT EXISTS metadata_digest (`key` TEXT NOT NULL, savedAt INTEGER NOT NULL, sealed BLOB NOT NULL, PRIMARY KEY(`key`), FOREIGN KEY(`key`) REFERENCES metadata_cache(`key`) ON UPDATE NO ACTION ON DELETE CASCADE)")
    }
}
/** Digests from before build 163 have another form and existed for the newest titles only; they are made again from their descriptions. */
internal val KNOWN_TITLES_MIGRATION=object:Migration(9,10){
    override fun migrate(db:SupportSQLiteDatabase){db.execSQL("DELETE FROM metadata_digest")}
}
