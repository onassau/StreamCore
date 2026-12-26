package nl.streamcore

import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BundleRevisionDeviceTest {
    @Test fun durableRevisionNoOpConflictRollbackAndRetirement(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "revision-" + java.util.UUID.randomUUID() + ".db"
        val first = "a".repeat(64)
        val second = "b".repeat(64)
        try {
            val db = Room.databaseBuilder(context, CatalogDb::class.java, name).build()
            try {
                val repo = BundleRevisionRepository(db)
                suspend fun update(expected: Long?, digest: String?) = repo.update("MOVIE", "synthetic-bundle", expected, digest)
                val initial = update(null, first) as BundleRevisionRepository.Result.Applied
                assertEquals(1L, initial.row.revision)
                assertFalse((update(1, first) as BundleRevisionRepository.Result.Applied).changed)
                assertEquals(BundleRevisionRepository.Result.Conflict, update(null, second))
                runCatching { db.withTransaction { update(1, second); error("rollback") } }
                assertEquals(1L, db.bundleRevisions().find("MOVIE", "synthetic-bundle")!!.revision)
                assertEquals(2L, (update(1, second) as BundleRevisionRepository.Result.Applied).row.revision)
            } finally { db.close() }
            val reopened = Room.databaseBuilder(context, CatalogDb::class.java, name).build()
            try {
                val db = reopened
                val repo = BundleRevisionRepository(db)
                assertEquals(2L, db.bundleRevisions().find("MOVIE", "synthetic-bundle")!!.revision)
                val retired = repo.update("MOVIE", "synthetic-bundle", 2, null) as BundleRevisionRepository.Result.Applied
                assertTrue(retired.row.retired)
                assertEquals(3L, retired.row.revision)
                assertEquals(BundleRevisionRepository.Result.Conflict, repo.update("MOVIE", "synthetic-bundle", 3, first))
                assertNull(db.bundleRevisions().find("SERIES", "synthetic-bundle"))
            } finally { reopened.close() }
        } finally { context.deleteDatabase(name) }
    }
}
