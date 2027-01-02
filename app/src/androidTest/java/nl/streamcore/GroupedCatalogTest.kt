package nl.streamcore

import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
class GroupedCatalogTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
    @Test fun groupingIsBeforePagingAndAfterPhysicalFilters()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        val dao=db.catalog();val index=ProgressiveIdentityIndex(db,md,crypto)
        val a=Media("a","one","NL | Bunt (2026)",MediaKind.SERIES,group="NL | Series")
        val b=a.copy(id="b",source="two",title="DE | Bunt (2026)",group="DE | Series")
        val old=a.copy(id="old",title="Bunt (2012)")
        val unknown=a.copy(id="unknown",title="Bunt")
        val ids=listOf("one","two")
        val scope=identitySourceScope(ids)
        val task=PendingIdentity("SERIES","bunt",2,1L)
        try{
            val filler=(1..81).map{a.copy(id="f"+it,title="Title "+it+" (2024)")}
            dao.insert((listOf(a,b,old,unknown)+filler).map{crypto.row(it,"gen")})
            ids.forEach{dao.activate(ActiveCatalog(it,"SERIES","gen"))}
            assertTrue(index.process(task,ids))
            suspend fun count(excluded:List<String> = emptyList(),session:String=IdentityPublication.session.value,
                selected:List<String> = ids,sourceScope:String=scope,onlyFavorites:Boolean=false,keys:KeyList?=null)=
                dao.groupedCount(selected,"SERIES","","",onlyFavorites,excluded,metadataKeys=keys,session=session,sourceScope=sourceScope).first()
            assertEquals(85,dao.resultCount(ids,"SERIES","","",false).first())
            assertEquals(84,count())
            val cards=CardEngine(db){crypto}
            suspend fun discovery(bundled:Boolean=true,excluded:List<String> = emptyList())=
                cards.locators(CatalogBrowseScope(ids,MediaKind.SERIES,BrowseChoice(sort=BrowseSort.TITLE_ASC,excludedRegions=excluded.toSet()),"",null,Long.MAX_VALUE,null),
                    IdentityPublication.session.value,scope,bundled)
            val discoveryRows=discovery()
            assertEquals(85,discoveryRows.size)
            assertEquals(84,discoveryRows.map{it.presentationKey}.distinct().size)
            assertEquals(2,discoveryRows.count{it.variantCount==2})
            assertEquals(85,discovery(false).map{it.presentationKey}.distinct().size)
            assertFalse(discovery(excluded=listOf("DE")).any{it.id=="b"})
            val foregroundScope=CatalogBrowseScope(ids,MediaKind.SERIES,BrowseChoice(sort=BrowseSort.TITLE_ASC),"",null,Long.MAX_VALUE,null)
            // Discovery is an explicit foreground operation, even when the background browse gate is closed.
            val gate=Any()
            IdentityBackground.setBrowseGate(gate,true)
            try{
                val foreground=kotlinx.coroutines.withTimeout(5000L){
                    collapseRailProjection(db.readRailProjection(foregroundScope,IdentityPublication.session.value,scope,true))
                }
                assertEquals(discoveryRows,foreground)
                val unbundled=collapseRailProjection(db.readRailProjection(foregroundScope,IdentityPublication.session.value,scope,false))
                assertEquals(85,unbundled.map{it.presentationKey}.distinct().size)
                assertEquals(85,collapseRailProjection(db.readRailProjection(foregroundScope,"stale",scope,true)).map{it.presentationKey}.distinct().size)
                assertNotNull(db.readRailCard(foreground.first(),MediaKind.SERIES))
            }finally{IdentityBackground.clearBrowseGate(gate)}
            val pager=dao.groupedPage(ids,"SERIES","","",false,session=IdentityPublication.session.value,sourceScope=scope)
            val rows=mutableListOf<GroupedCatalogRow>()
            var next:Int?=null
            do{
                val params:PagingSource.LoadParams<Int> = next?.let{PagingSource.LoadParams.Append(it,20,false)} ?: PagingSource.LoadParams.Refresh<Int>(null,20,false)
                val page=pager.load(params) as PagingSource.LoadResult.Page<Int,GroupedCatalogRow>
                rows+=page.data;next=page.nextKey
            }while(next!=null)
            assertEquals(84,rows.size)
            assertEquals(84,rows.map{it.presentationKey}.distinct().size)
            assertEquals(rows.associate{it.presentationKey to it.variantCount},discoveryRows.associate{it.presentationKey to it.variantCount})
            val bundled=rows.single{it.variantCount==2}
            assertEquals("a",bundled.row.id)
            assertEquals(84,count(listOf("DE"))) // Removing one variant leaves the title visible.
            assertEquals(84,count(selected=listOf("one")))
            assertEquals(85,count(session="wrong"))
            assertEquals(85,count(sourceScope="wrong"))
            PersonalLibraryRepository(db,ProfileContext.LOCAL).toggle(LibraryCollection.FAVORITE,LibraryMediaRef.from(b))
            assertEquals(1,count(onlyFavorites=true))
            assertEquals(0,dao.groupedCount(ids,"SERIES","","",true,session=IdentityPublication.session.value,sourceScope=scope,profile="other").first())
            assertEquals(0,count(excluded=listOf("DE"),onlyFavorites=true))
            assertEquals(1,count(keys=KeyList.of(MetadataFilterIdentity.from(b).token())))
            dao.setVisibility(VisibilityRule("two","SERIES","ITEM","b",true))
            assertEquals(84,count())
            assertNull(dao.playableRow("two","SERIES","b"))
            assertFalse(collapseRailProjection(db.readRailProjection(foregroundScope,IdentityPublication.session.value,scope,true)).any{it.id=="b"})
        }finally{db.close();md.close()}
    }
    @Test fun reviewPersistsRejectsBridgeAndRevalidatesSourceVisibility()=runBlocking{
        val file="grouped-review-"+java.util.UUID.randomUUID()+".db"
        var db=Room.databaseBuilder(context,CatalogDb::class.java,file).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        val a=Media("a","one","NL | Film (2026)",MediaKind.MOVIE,"https://example.test/a",group="NL | Movies")
        val b=a.copy(id="b",title="MULTI | Film (2026)",url="https://example.test/b",group="MULTI | Movies")
        val c=a.copy(id="c",title="DE | Film (2026)",url="https://example.test/c",group="DE | Movies")
        val ids=listOf("one");val task=PendingIdentity("MOVIE","film",2,1L)
        try{
            db.catalog().insert(listOf(a,b,c).map{crypto.row(it,"gen")})
            db.catalog().activate(ActiveCatalog("one","MOVIE","gen"))
            var index=ProgressiveIdentityIndex(db,md,crypto)
            assertTrue(index.process(task,ids))
            suspend fun count()=db.catalog().groupedCount(ids,"MOVIE","","",false,session=IdentityPublication.session.value,sourceScope=identitySourceScope(ids)).first()
            assertEquals(1,count())
            val foregroundScope=CatalogBrowseScope(ids,MediaKind.MOVIE,BrowseChoice(),"",null,Long.MAX_VALUE,null)
            val gate=Any()
            IdentityBackground.setBrowseGate(gate,true)
            try{
                val foreground=kotlinx.coroutines.withTimeout(5000L){
                    collapseRailProjection(db.readRailProjection(foregroundScope,IdentityPublication.session.value,identitySourceScope(ids),true))
                }
                assertEquals(3,foreground.size)
                assertEquals(1,foreground.map{it.presentationKey}.distinct().size)
                assertNotNull(db.readRailCard(foreground.first(),MediaKind.MOVIE))
            }finally{IdentityBackground.clearBrowseGate(gate)}
            suspend fun smartPick():String{
                val versions=listOf(LocalStreamVersion(a,LocalVersionConfidence.CURRENT))+index.candidatesFor(a,ids)
                return rankStreams(versions,listOf(Source("one","Home","https://example.test")),emptyMap(),
                    mapOf("b" to 20000L,"c" to 10000L),PlaybackPreferences(),PlaybackEvidence(),
                    System.currentTimeMillis()).single{it.recommended}.media.id
            }
            // No add-on. A provisional title/year grouping is insufficient for automatic handoff.
            assertEquals("a",smartPick())
            index.review(a,b,ids,"REJECT")
            assertEquals(3,count())
            index.review(a,c,ids,"CONFIRM")
            assertEquals("c",smartPick())
            assertEquals(2,count())
            index.review(b,c,ids,"CONFIRM")
            assertEquals(2,count())
            assertTrue(index.candidatesFor(a,ids).any{it.media.id=="b" && it.confidence==LocalVersionConfidence.REJECTED})
            db.close();db=Room.databaseBuilder(context,CatalogDb::class.java,file).build()
            index=ProgressiveIdentityIndex(db,md,crypto)
            assertTrue(index.process(task,ids))
            assertEquals(2,count())
            assertTrue(index.candidatesFor(a,ids).any{it.media.id=="b" && it.confidence==LocalVersionConfidence.REJECTED})
            val eligible=CatalogBrowseScope(ids,MediaKind.MOVIE,BrowseChoice(excludedRegions=setOf("DE","MULTI")),"",null,Long.MAX_VALUE,null).eligible(db.catalog(),"film")
            assertEquals(setOf(PhysicalCatalogKey("one","a")),eligible)
            db.catalog().setVisibility(VisibilityRule("one","MOVIE","ITEM","c",true))
            assertNull(db.catalog().playableRow("one","MOVIE","c"))
            assertEquals("a",smartPick())
            assertTrue(index.candidatesFor(a,ids).none{it.media.id=="c"})
            index.review(a,b,ids,"RESET")
            assertTrue(index.candidatesFor(a,ids).none{it.media.id=="b" && it.confidence==LocalVersionConfidence.REJECTED})
            // Fresh session and active generation changes cannot consume old SQL publication.
            val oldSession=IdentityPublication.session.value
            assertEquals(2,db.catalog().groupedCount(ids,"MOVIE","","",false,session="another-session",sourceScope=identitySourceScope(ids)).first())
            db.catalog().activate(ActiveCatalog("one","MOVIE","new"))
            assertEquals(0,db.catalog().groupedCount(ids,"MOVIE","","",false,session=oldSession,sourceScope=identitySourceScope(ids)).first())
        }finally{db.close();md.close();context.deleteDatabase(file)}
    }
}
