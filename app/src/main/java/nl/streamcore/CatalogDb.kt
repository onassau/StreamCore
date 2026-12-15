package nl.streamcore

import android.content.Context
import androidx.room.*
import androidx.paging.PagingSource
import kotlinx.coroutines.flow.Flow

@Entity(tableName="catalog",primaryKeys=["source","generation","id"],indices=[Index(value=["source","kind","generation"]),Index(value=["kind","title"]),Index(value=["source","epgId"]),Index(value=["source","seriesId"])])
data class CatalogRow(val source:String,val generation:String,val id:String,val kind:String,val title:String,val category:String,val epgId:String,val seriesId:String,val season:Int,val episode:Int,val hls:Boolean,val sealed:ByteArray)

@Entity(tableName="active_catalog",primaryKeys=["source","kind"])
data class ActiveCatalog(val source:String,val kind:String,val generation:String)

@Entity(tableName="programmes",primaryKeys=["source","generation","id"],indices=[Index(value=["source","generation","channel","start"]),Index(value=["source","generation","end"])])
data class ProgrammeRow(val source:String,val generation:String,val id:String,val channel:String,val title:String,val start:Long,val end:Long,val sealed:ByteArray)

@Entity(tableName="active_guide",primaryKeys=["source"])
data class ActiveGuide(val source:String,val generation:String)

@Entity(tableName="import_progress",primaryKeys=["source","kind"])
data class ImportProgress(val source:String,val kind:String,val count:Int,val phase:String,val message:String="",val updated:Long=System.currentTimeMillis())

@Entity(tableName="migrated_sources",primaryKeys=["source"])
data class MigratedSource(val source:String)

@Entity(tableName="favorites",primaryKeys=["id"])
data class FavoriteRow(val id:String)

data class CatalogCount(val source:String,val kind:String,val count:Int)
data class GuideCount(val source:String,val count:Int)
data class GroupCount(val category:String,val count:Int)

@DatabaseView(viewName="visible_catalog",value="SELECT c.* FROM catalog c INNER JOIN active_catalog a ON c.source=a.source AND c.kind=a.kind AND c.generation=a.generation")
data class VisibleCatalog(val source:String,val generation:String,val id:String,val kind:String,val title:String,val category:String,val epgId:String,val seriesId:String,val season:Int,val episode:Int,val hls:Boolean,val sealed:ByteArray)

@DatabaseView(viewName="visible_programmes",value="SELECT p.* FROM programmes p INNER JOIN active_guide a ON p.source=a.source AND p.generation=a.generation")
data class VisibleProgramme(val source:String,val generation:String,val id:String,val channel:String,val title:String,val start:Long,val end:Long,val sealed:ByteArray)

@Dao
interface CatalogDao {
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun insert(rows:List<CatalogRow>)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun insertGuide(rows:List<ProgrammeRow>)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun activate(row:ActiveCatalog)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun activateGuide(row:ActiveGuide)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun progress(row:ImportProgress)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun migrated(row:MigratedSource)
    @Query("SELECT EXISTS(SELECT 1 FROM migrated_sources WHERE source=:source)") suspend fun migrated(source:String):Boolean
    @Query("SELECT COUNT(*) FROM catalog WHERE source=:source AND generation=:gen AND kind=:kind") suspend fun stagedCount(source:String,gen:String,kind:String):Int
    @Query("SELECT COUNT(*) FROM programmes WHERE source=:source AND generation=:gen") suspend fun stagedGuideCount(source:String,gen:String):Int
    @Query("DELETE FROM catalog WHERE source=:source AND kind=:kind AND generation!=:gen") suspend fun prune(source:String,kind:String,gen:String)
    @Query("DELETE FROM programmes WHERE source=:source AND generation!=:gen") suspend fun pruneGuide(source:String,gen:String)
    @Query("DELETE FROM catalog WHERE source=:source AND generation=:gen AND NOT EXISTS(SELECT 1 FROM active_catalog a WHERE a.source=catalog.source AND a.kind=catalog.kind AND a.generation=catalog.generation)") suspend fun discard(source:String,gen:String)
    @Query("DELETE FROM programmes WHERE source=:source AND generation=:gen AND NOT EXISTS(SELECT 1 FROM active_guide a WHERE a.source=programmes.source AND a.generation=programmes.generation)") suspend fun discardGuide(source:String,gen:String)
    @Query("DELETE FROM catalog WHERE source=:source AND NOT EXISTS(SELECT 1 FROM active_catalog a WHERE a.source=catalog.source AND a.kind=catalog.kind AND a.generation=catalog.generation)") suspend fun purgeAbandoned(source:String)
    @Query("DELETE FROM programmes WHERE source=:source AND NOT EXISTS(SELECT 1 FROM active_guide a WHERE a.source=programmes.source AND a.generation=programmes.generation)") suspend fun purgeAbandonedGuide(source:String)
    @Query("SELECT source,kind,COUNT(*) AS count FROM visible_catalog GROUP BY source,kind") fun counts():Flow<List<CatalogCount>>
    @Query("SELECT source,COUNT(*) AS count FROM visible_programmes GROUP BY source") fun guideCounts():Flow<List<GuideCount>>
    @Query("SELECT * FROM import_progress") fun observeProgress():Flow<List<ImportProgress>>
    @Query("UPDATE import_progress SET phase='interrupted',message='Vorige import onderbroken' WHERE source=:source AND phase='running'") suspend fun interrupt(source:String)
    @Query("SELECT * FROM visible_catalog WHERE source IN (:sources) AND kind=:kind AND (:groupName='' OR category=:groupName) AND (:search='' OR instr(lower(title),lower(:search))>0) AND (:onlyFavorites=0 OR id IN (SELECT id FROM favorites)) ORDER BY CASE WHEN :descending=0 THEN title END COLLATE NOCASE ASC, CASE WHEN :descending=1 THEN title END COLLATE NOCASE DESC,source,id") fun page(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean,descending:Boolean=false):PagingSource<Int,VisibleCatalog>
    @Query("SELECT COUNT(*) FROM visible_catalog WHERE source IN (:sources) AND kind=:kind AND (:groupName='' OR category=:groupName) AND (:search='' OR instr(lower(title),lower(:search))>0) AND (:onlyFavorites=0 OR id IN (SELECT id FROM favorites))") fun resultCount(sources:List<String>,kind:String,groupName:String,search:String,onlyFavorites:Boolean):Flow<Int>
    @Query("SELECT DISTINCT category FROM visible_catalog WHERE source IN (:sources) AND kind=:kind AND category!='' ORDER BY category COLLATE NOCASE") fun groups(sources:List<String>,kind:String):Flow<List<String>>
    @Query("SELECT category,COUNT(*) AS count FROM visible_catalog WHERE source IN (:sources) AND kind=:kind AND category!='' GROUP BY category ORDER BY category COLLATE NOCASE,category") fun groupCounts(sources:List<String>,kind:String):Flow<List<GroupCount>>
    @Query("SELECT * FROM visible_catalog WHERE source=:source AND kind='EPISODE' AND seriesId=:id ORDER BY season,episode,title") suspend fun episodes(source:String,id:String):List<VisibleCatalog>
    @Query("SELECT DISTINCT epgId FROM visible_catalog WHERE source=:source AND kind='TV' AND epgId!=''") suspend fun channelIds(source:String):List<String>
    @Query("SELECT * FROM visible_catalog c WHERE c.source IN (:sources) AND c.kind='TV' AND c.epgId!='' AND (:search='' OR instr(lower(c.title),lower(:search))>0) AND EXISTS(SELECT 1 FROM visible_programmes p WHERE p.source=c.source AND p.channel=c.epgId AND p.end>:start AND p.start<:end) ORDER BY c.title COLLATE NOCASE,c.id") fun guidePage(sources:List<String>,search:String,start:Long,end:Long):PagingSource<Int,VisibleCatalog>
    @Query("SELECT * FROM visible_programmes WHERE source=:source AND channel=:channel AND end>:start AND start<:end ORDER BY start") fun programmes(source:String,channel:String,start:Long,end:Long):Flow<List<VisibleProgramme>>
    @Query("SELECT * FROM visible_programmes WHERE source=:source AND channel=:channel AND end>:now AND start<=:now ORDER BY start DESC LIMIT 1") fun current(source:String,channel:String,now:Long):Flow<VisibleProgramme?>
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun favorite(row:FavoriteRow)
    @Query("DELETE FROM favorites WHERE id=:id") suspend fun unfavorite(id:String)
    @Query("SELECT id FROM favorites") fun observeFavorites():Flow<List<String>>
    @Query("DELETE FROM catalog WHERE source=:source") suspend fun deleteCatalog(source:String)
    @Query("DELETE FROM active_catalog WHERE source=:source") suspend fun deleteActive(source:String)
    @Query("DELETE FROM programmes WHERE source=:source") suspend fun deleteGuide(source:String)
    @Query("DELETE FROM active_guide WHERE source=:source") suspend fun deleteActiveGuide(source:String)
    @Query("DELETE FROM import_progress WHERE source=:source") suspend fun deleteProgress(source:String)
    @Query("DELETE FROM migrated_sources WHERE source=:source") suspend fun deleteMigration(source:String)
}

@Database(entities=[CatalogRow::class,ActiveCatalog::class,ProgrammeRow::class,ActiveGuide::class,ImportProgress::class,MigratedSource::class,FavoriteRow::class],views=[VisibleCatalog::class,VisibleProgramme::class],version=1,exportSchema=false)
abstract class CatalogDb:RoomDatabase() {
    abstract fun catalog():CatalogDao
    companion object {
        @Volatile private var instance:CatalogDb?=null
        fun open(context:Context):CatalogDb=instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext,CatalogDb::class.java,"streamcore-catalog.db").build().also{instance=it}
        }
    }
}
