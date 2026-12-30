package nl.streamcore

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.paging.PagingSource
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
class CatalogMigrationTest {
    @Test fun v1CatalogUpgradesWithoutLosingCommittedRowsOrInventingDates():Unit=runBlocking<Unit> {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="migration-${java.util.UUID.randomUUID()}.db"
        val file=context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
        val media=Media("existing","demo","EN │ Existing (2026)",MediaKind.MOVIE,"https://example.test/a","NL │ Films")
        val row=crypto.row(media,"active")
        try {
            SQLiteDatabase.openOrCreateDatabase(file,null).use { sql->
                sql.execSQL("CREATE TABLE catalog (source TEXT NOT NULL,generation TEXT NOT NULL,id TEXT NOT NULL,kind TEXT NOT NULL,title TEXT NOT NULL,category TEXT NOT NULL,epgId TEXT NOT NULL,seriesId TEXT NOT NULL,season INTEGER NOT NULL,episode INTEGER NOT NULL,hls INTEGER NOT NULL,sealed BLOB NOT NULL,PRIMARY KEY(source,generation,id))")
                sql.execSQL("CREATE INDEX index_catalog_source_kind_generation ON catalog(source,kind,generation)")
                sql.execSQL("CREATE INDEX index_catalog_kind_title ON catalog(kind,title)")
                sql.execSQL("CREATE INDEX index_catalog_source_epgId ON catalog(source,epgId)")
                sql.execSQL("CREATE INDEX index_catalog_source_seriesId ON catalog(source,seriesId)")
                sql.execSQL("CREATE TABLE active_catalog (source TEXT NOT NULL,kind TEXT NOT NULL,generation TEXT NOT NULL,PRIMARY KEY(source,kind))")
                sql.execSQL("CREATE TABLE programmes (source TEXT NOT NULL,generation TEXT NOT NULL,id TEXT NOT NULL,channel TEXT NOT NULL,title TEXT NOT NULL,start INTEGER NOT NULL,end INTEGER NOT NULL,sealed BLOB NOT NULL,PRIMARY KEY(source,generation,id))")
                sql.execSQL("CREATE INDEX index_programmes_source_generation_channel_start ON programmes(source,generation,channel,start)")
                sql.execSQL("CREATE INDEX index_programmes_source_generation_end ON programmes(source,generation,end)")
                sql.execSQL("CREATE TABLE active_guide (source TEXT NOT NULL, generation TEXT NOT NULL, PRIMARY KEY(source))")
                sql.execSQL("CREATE TABLE import_progress (source TEXT NOT NULL,kind TEXT NOT NULL,count INTEGER NOT NULL,phase TEXT NOT NULL,message TEXT NOT NULL,updated INTEGER NOT NULL,PRIMARY KEY(source,kind))")
                sql.execSQL("CREATE TABLE migrated_sources (source TEXT NOT NULL,PRIMARY KEY(source))")
                sql.execSQL("CREATE TABLE favorites (id TEXT NOT NULL,PRIMARY KEY(id))")
                sql.execSQL("CREATE VIEW `visible_catalog` AS SELECT c.* FROM catalog c INNER JOIN active_catalog a ON c.source=a.source AND c.kind=a.kind AND c.generation=a.generation")
                sql.execSQL("CREATE VIEW `visible_programmes` AS SELECT p.* FROM programmes p INNER JOIN active_guide a ON p.source=a.source AND p.generation=a.generation")
                sql.execSQL("INSERT INTO catalog VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",arrayOf(row.source,row.generation,row.id,row.kind,row.title,row.category,row.epgId,row.seriesId,row.season,row.episode,0,row.sealed))
                sql.execSQL("INSERT INTO active_catalog VALUES('demo','MOVIE','active')")
                val programme=crypto.guide("demo","legacy-guide",Programme("rtl","Mr. Bean",100L,200L))
                sql.execSQL("INSERT INTO programmes VALUES(?,?,?,?,?,?,?,?)",arrayOf(programme.source,programme.generation,programme.id,programme.channel,programme.title,programme.start,programme.end,programme.sealed))
                sql.execSQL("INSERT INTO active_guide VALUES('demo','legacy-guide')")
                sql.execSQL("INSERT INTO favorites VALUES('existing')")
                sql.execSQL("INSERT INTO migrated_sources VALUES('demo')")
                sql.version=1
            }
            val migrated:CatalogDb=Room.databaseBuilder(context,CatalogDb::class.java,name)
                .addMigrations(CatalogDb.MIGRATION_1_2,CatalogDb.MIGRATION_2_3,CatalogDb.MIGRATION_3_4,CatalogDb.MIGRATION_4_5,CatalogDb.MIGRATION_5_6,CatalogDb.MIGRATION_6_7,CatalogDb.MIGRATION_7_8,CatalogDb.MIGRATION_8_9,CatalogDb.MIGRATION_9_10,CatalogDb.MIGRATION_10_11,CatalogDb.MIGRATION_11_12,CatalogDb.MIGRATION_12_13,CatalogDb.MIGRATION_13_14,CatalogDb.MIGRATION_14_15,CatalogDb.MIGRATION_15_16,CatalogDb.MIGRATION_16_17,CatalogDb.MIGRATION_17_18,CatalogDb.MIGRATION_18_19,CatalogDb.MIGRATION_19_20,CatalogDb.MIGRATION_20_21,CatalogDb.MIGRATION_21_22).build()
            try {
                // An updated catalog has the indexes of a new one, and the two that begin alike stand in the same order: see CatalogRow.
                fun indexes(db:CatalogDb)=buildList{db.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE type='index' AND tbl_name='catalog' AND sql IS NOT NULL ORDER BY rowid").use{while(it.moveToNext())add(it.getString(0))}}
                val fresh=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
                try{
                    assertEquals(indexes(fresh).toSet(),indexes(migrated).toSet())
                    for(db in listOf(fresh,migrated))assertEquals(listOf("index_catalog_source_kind_generation_identityTitle","index_catalog_source_kind_generation"),indexes(db).filter{it.startsWith("index_catalog_source_kind")})
                }finally{fresh.close()}
                val dao=migrated.catalog()
                assertNull(migrated.bundleRevisions().find("MOVIE","existing"))
                assertEquals(emptyList<WatchProgressRow>(),migrated.watchProgress().read(DEFAULT_WATCH_PROFILE))
                assertEquals(0,migrated.identityIndex().bucketCount())
                assertEquals(0,migrated.identityIndex().memberCount())
                val result=dao.page(listOf("demo"),"MOVIE","","",false,"PROVIDER_ORDER").load(PagingSource.LoadParams.Refresh(null,40,false))
                val visible=(result as PagingSource.LoadResult.Page).data.single()
                assertEquals(media,crypto.media(visible))
                assertEquals("enexisting2026",visible.normalizedTitle)
                assertEquals("existing",visible.identityTitle)
                assertEquals(2026,visible.releaseYear)
                val programme=migrated.catalog().programmes("demo","rtl",0L,300L).first().single()
                assertEquals("Mr. Bean",programme.title)
                assertEquals("mrbean",programme.normalizedTitle)
                assertEquals("NL",dao.managedGroups("demo","MOVIE").first().single().country)
                dao.setVisibility(VisibilityRule("demo","MOVIE","COUNTRY","NL",true))
                assertEquals(0,dao.resultCount(listOf("demo"),"MOVIE","","",false).first())
                assertEquals(1,dao.counts().first().single().count)
                dao.clearVisibility("demo","MOVIE","COUNTRY","NL")
                assertNull(visible.firstSeen);assertNull(visible.providerOrder)
                assertEquals(listOf("existing"),dao.observeFavorites().first())
                val library=PersonalLibraryRepository(migrated,ProfileContext.LOCAL)
                dao.insert(listOf(crypto.row(media.copy(id="collision",title="Collision"),"active"),crypto.row(media.copy(id="collision",source="other",title="Collision"),"other-active")))
                dao.activate(ActiveCatalog("other","MOVIE","other-active"))
                library.migrateLegacy { setOf("unresolved","collision") }
                assertEquals(listOf(LibraryMediaRef.from(media)),library.observe(LibraryCollection.FAVORITE).first().map{it.ref()})
                assertEquals(setOf("existing","unresolved","collision"),dao.observeFavorites().first().toSet())
                assertEquals(1,dao.resultCount(listOf("demo"),"MOVIE","","",true).first())
                dao.insert(listOf(crypto.row(media.copy(source="other"),"other-active")))
                assertEquals(0,dao.resultCount(listOf("other"),"MOVIE","","",true).first())
                assertEquals(0,dao.resultCount(listOf("demo"),"MOVIE","","",true,profile="other").first())
                val other=PersonalLibraryRepository(migrated,ProfileContext("other"))
                other.toggle(LibraryCollection.WATCHLIST,LibraryMediaRef.from(media))
                assertEquals(1,other.observe(LibraryCollection.WATCHLIST).first().size)
                assertTrue(library.observe(LibraryCollection.WATCHLIST).first().isEmpty())
                library.toggle(LibraryCollection.FAVORITE,LibraryMediaRef.from(media))
                library.migrateLegacy { error("Legacy import must not replay") }
                assertEquals(0,dao.resultCount(listOf("demo"),"MOVIE","","",true).first())
                assertTrue(dao.migrated("demo"))
                dao.recordSeen("demo","active","MOVIE",12345L)
                val again=dao.page(listOf("demo"),"MOVIE","","Existing",false).load(PagingSource.LoadParams.Refresh(null,40,false))
                assertNull((again as PagingSource.LoadResult.Page).data.single().firstSeen)
            } finally {
                migrated.close()
            }
        }finally{context.deleteDatabase(name)}
    }
}
