package nl.streamcore

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/** A snapshot of the current enabled sources and identity publication, not a stored membership. */
internal data class LibraryBundleScope(val sources:List<String>,val session:String,val sourceScope:String)
internal data class LibraryBundleMarks(val scope:LibraryBundleScope,val favorites:Set<LibraryMediaRef>,val watchlist:Set<LibraryMediaRef>)

@Entity(tableName="personal_library_entries",primaryKeys=["profile","collection","source","kind","id"])
data class LibraryEntryRow(val profile:String,val collection:String,val source:String,val kind:String,val id:String){
    fun ref()=LibraryMediaRef(source,kind,id)
}

@Entity(tableName="personal_library_migrations",primaryKeys=["name"])
data class LibraryMigrationRow(val name:String)

@Dao
interface PersonalLibraryDao {
    @Query("SELECT * FROM personal_library_entries WHERE profile=:profile AND collection=:collection")
    fun observe(profile:String,collection:String):Flow<List<LibraryEntryRow>>
    @Query("SELECT COUNT(*) FROM personal_library_entries WHERE profile=:profile AND collection=:collection AND source=:source AND kind=:kind AND id=:id")
    suspend fun contains(profile:String,collection:String,source:String,kind:String,id:String):Int
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun put(row:LibraryEntryRow)
    @Query("DELETE FROM personal_library_entries WHERE profile=:profile AND collection=:collection AND source=:source AND kind=:kind AND id=:id")
    suspend fun remove(profile:String,collection:String,source:String,kind:String,id:String)
    @Query("SELECT COUNT(*) FROM personal_library_migrations WHERE name=:name") suspend fun migrated(name:String):Int
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun mark(row:LibraryMigrationRow)
    @Query("SELECT source,kind,id FROM visible_catalog WHERE id IN (SELECT id FROM favorites) GROUP BY id HAVING COUNT(*)=1")
    suspend fun unambiguousLegacyRefs():List<LibraryMediaRef>
}

/** Core-owned write boundary. Entries grant no permission to browse or play their targets. */
internal class PersonalLibraryRepository(private val db:CatalogDb,private val profile:ProfileContext){
    private val dao=db.personalLibrary()
    fun observe(collection:LibraryCollection)=dao.observe(profile.id,collection.name)
    fun observeBundleMarks(collection:LibraryCollection,scope:LibraryBundleScope)=db.catalog().markedLibraryPeers(profile.id,collection.name,scope.sources,scope.session,scope.sourceScope)
    suspend fun toggle(collection:LibraryCollection,chosen:LibraryMediaRef,scope:LibraryBundleScope?=null)=db.withTransaction {
        // Chosen while watching through another account: the row that the catalog shows is the one to keep.
        val ref=if(db.catalog().copyRow(chosen.source,chosen.kind,chosen.id)==null)chosen
            else db.catalog().shownTwins(chosen.source,chosen.kind,chosen.id).firstOrNull()?.let{LibraryMediaRef(it.source,it.kind,it.id)} ?: chosen
        val markedPeers=if(scope!=null && ref.source in scope.sources && ref.kind in listOf("MOVIE","SERIES"))
            db.catalog().selectedSavedLibraryPeers(profile.id,collection.name,scope.sources,scope.session,scope.sourceScope,ref.source,ref.kind,ref.id) else emptyList()
        if(markedPeers.isNotEmpty()){
            // Remove only the currently eligible saved versions of this confirmed card. Hidden, disabled or revoked entries stay intact.
            for(peer in markedPeers)dao.remove(profile.id,collection.name,peer.source,peer.kind,peer.id)
        }else if(dao.contains(profile.id,collection.name,ref.source,ref.kind,ref.id)>0)
            dao.remove(profile.id,collection.name,ref.source,ref.kind,ref.id)
        else dao.put(LibraryEntryRow(profile.id,collection.name,ref.source,ref.kind,ref.id))
    }
    suspend fun migrateLegacy(readLegacy:()->Set<String>)=db.withTransaction {
        require(profile==ProfileContext.LOCAL)
        val marker="legacy-favorites-v1"
        if(dao.migrated(marker)==0){
            // Preserve both old stores; do not infer a provider from an ambiguous or absent ID.
            for(id in readLegacy())db.catalog().favorite(FavoriteRow(id))
            for(ref in dao.unambiguousLegacyRefs())
                dao.put(LibraryEntryRow(profile.id,LibraryCollection.FAVORITE.name,ref.source,ref.kind,ref.id))
            dao.mark(LibraryMigrationRow(marker))
        }
    }
}
