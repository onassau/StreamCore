package nl.streamcore

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.withTransaction

/** Local bundle revision, not a catalog generation, cross-device identity or permission. */
@Entity(tableName = "bundle_revisions", primaryKeys = ["kind", "logicalId"])
data class BundleRevisionRow(val kind: String, val logicalId: String, val revision: Long,
    val fingerprint: String?, val retired: Boolean)

@Dao
interface BundleRevisionDao {
    @Query("SELECT * FROM bundle_revisions WHERE kind=:kind AND logicalId=:logicalId")
    suspend fun find(kind: String, logicalId: String): BundleRevisionRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: BundleRevisionRow)
}

/** Atomic compare-and-set storage primitive. Publication integration, canonical snapshot
 * generation, merge/split lineage and change cursors are separate follow-up work.
 * The caller must commit affected membership and revision in the same outer Room transaction.
 * A null fingerprint retires an existing ID permanently; no peer may allocate local IDs. */
internal class BundleRevisionRepository(private val db: CatalogDb) {
    sealed interface Result {
        data class Applied(val row: BundleRevisionRow, val changed: Boolean) : Result
        data object Conflict : Result
    }

    suspend fun update(kind: String, logicalId: String, expectedRevision: Long?, fingerprint: String?): Result {
        require(kind in setOf("MOVIE", "SERIES"))
        require(logicalId.length in 1..256 && logicalId.none { it.isISOControl() } &&
            !logicalId.contains("://") && !logicalId.contains('@'))
        require(expectedRevision == null || expectedRevision > 0)
        require(fingerprint == null || ProviderIntersection.validToken(fingerprint))
        return db.withTransaction {
            val dao = db.bundleRevisions()
            val old = dao.find(kind, logicalId)
            if (old?.revision != expectedRevision) return@withTransaction Result.Conflict
            if (old?.retired == true) {
                return@withTransaction if (fingerprint == null) Result.Applied(old, false) else Result.Conflict
            }
            if (old == null && fingerprint == null) return@withTransaction Result.Conflict
            if (old != null && old.fingerprint == fingerprint) return@withTransaction Result.Applied(old, false)
            if (old?.revision == Long.MAX_VALUE) return@withTransaction Result.Conflict
            val row = BundleRevisionRow(kind, logicalId, (old?.revision ?: 0L) + 1L, fingerprint, fingerprint == null)
            dao.put(row)
            Result.Applied(row, true)
        }
    }
}
