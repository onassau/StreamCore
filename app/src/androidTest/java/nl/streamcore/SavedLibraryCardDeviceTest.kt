package nl.streamcore

import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SavedLibraryCardDeviceTest{
    @Test fun savedCardsUseOnlyCurrentConfirmedEligibleProfileMembers()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,CatalogDb::class.java).build()
        try{
            val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
            val a=Media("a","s","Harbor Lights (2024)",MediaKind.MOVIE,"http://127.0.0.1:9/a",group="Studio")
            val b=Media("b","s","Havenlichten (2024)",MediaKind.MOVIE,"http://127.0.0.1:9/b",group="Other")
            val c=Media("c","s","Harbor Lights (2024)",MediaKind.MOVIE,"http://127.0.0.1:9/c",group="Unconfirmed")
            val catalog=db.catalog()
            catalog.insert(listOf(a,b,c).map{crypto.row(it,"g")})
            catalog.activate(ActiveCatalog("s","MOVIE","g"))
            val identity=db.identityIndex()
            for(m in listOf(a,b)){
                val title=m.identity().key
                identity.putMembers(listOf(LogicalMember(m.source,m.id,m.kind.name,title,"canonical:fixture","CONFIRMED","proof")))
                identity.publish(LogicalPublication(m.kind.name,title,"proof","session",identity.activeStamp(),"scope",1L))
            }
            val saved=db.personalLibrary()
            for(m in listOf(a,b,c))saved.put(LibraryEntryRow("local-default","FAVORITE",m.source,m.kind.name,m.id))
            saved.put(LibraryEntryRow("other","FAVORITE",a.source,a.kind.name,a.id))
            saved.put(LibraryEntryRow("local-default","WATCHLIST",b.source,b.kind.name,b.id))
            suspend fun load(profile:String="local-default",collection:String="FAVORITE",search:String="",session:String="session",sources:List<String> = listOf("s")):List<GroupedCatalogRow>{
                val page=catalog.groupedLibraryPage(profile,collection,sources,"MOVIE",search,session,"scope")
                return (page.load(PagingSource.LoadParams.Refresh(null,40,false)) as PagingSource.LoadResult.Page<Int,GroupedCatalogRow>).data
            }
            val watchA=watchCheckpoint(a,50,100,10)!!.copy(seen=true)
            val watchSeed=watchFilterToken(catalog.shownRow("s","MOVIE","a")!!)
            val watchScope=LibraryBundleScope(listOf("s"),"session","scope")
            val watchCards=CardEngine(db){crypto}
            val inherited=watchCards.movieWatchDisplay(mapOf(watchSeed to watchA),watchScope)
            assertEquals(setOf("a","b"),inherited.map{it.peer.id}.toSet())
            assertTrue(inherited.all{it.seen && it.fraction==0.5f})
            assertTrue(watchCards.movieWatchDisplay(mapOf(watchSeed to watchA),watchScope.copy(session="expired")).isEmpty())
            val initial=load()
            val grouped=initial.single{it.presentationKey=="g:canonical:fixture"}
            assertEquals(2,initial.size)
            assertEquals(2,grouped.variantCount)
            assertEquals(2,load(search="Harbor").single{it.presentationKey==grouped.presentationKey}.variantCount)
            assertEquals(1,load(profile="other").single().variantCount)
            assertEquals(1,load(collection="WATCHLIST").single().variantCount)
            assertEquals(3,load(session="expired").size)
            assertTrue(load(sources=listOf("different")).isEmpty())
            catalog.setVisibility(VisibilityRule("s","MOVIE","GROUP","Studio",true))
            assertTrue(watchCards.movieWatchDisplay(mapOf(watchSeed to watchA),watchScope).isEmpty())
            val after=load().single{it.presentationKey==grouped.presentationKey}
            assertEquals("b",after.row.id)
            assertEquals(1,after.variantCount)
            assertEquals(3,saved.observe("local-default","FAVORITE").first().size)
            val scope=LibraryBundleScope(listOf("s"),"session","scope")
            val library=PersonalLibraryRepository(db,ProfileContext.LOCAL)
            val aRef=LibraryMediaRef.from(a);val bRef=LibraryMediaRef.from(b);val cRef=LibraryMediaRef.from(c)
            // Only the visible confirmed member appears as a bundle mark while A is hidden.
            assertEquals(setOf(bRef),library.observeBundleMarks(LibraryCollection.FAVORITE,scope).first().toSet())
            library.toggle(LibraryCollection.FAVORITE,bRef,scope)
            assertEquals(setOf(aRef,cRef),saved.observe("local-default","FAVORITE").first().map{it.ref()}.toSet())
            assertEquals(setOf(bRef),library.observeBundleMarks(LibraryCollection.WATCHLIST,scope).first().toSet())
            catalog.setVisibility(VisibilityRule("s","MOVIE","GROUP","Studio",false))
            // A saved, B not saved: B inherits confirmed mark, but no new record is created.
            assertEquals(setOf(aRef,bRef),library.observeBundleMarks(LibraryCollection.FAVORITE,scope).first().toSet())
            assertTrue(library.observeBundleMarks(LibraryCollection.FAVORITE,scope.copy(session="expired")).first().isEmpty())
            library.toggle(LibraryCollection.FAVORITE,bRef,scope)
            assertEquals(setOf(cRef),saved.observe("local-default","FAVORITE").first().map{it.ref()}.toSet())
            assertEquals(setOf(aRef),saved.observe("other","FAVORITE").first().map{it.ref()}.toSet())
            library.toggle(LibraryCollection.FAVORITE,bRef,scope)
            assertEquals(setOf(cRef,bRef),saved.observe("local-default","FAVORITE").first().map{it.ref()}.toSet())
            assertEquals(setOf(aRef,bRef),library.observeBundleMarks(LibraryCollection.FAVORITE,scope).first().toSet())
            // Legacy recovery / grouping off keeps physical toggle semantics even for a confirmed peer.
            library.toggle(LibraryCollection.FAVORITE,aRef)
            assertEquals(setOf(aRef,bRef,cRef),saved.observe("local-default","FAVORITE").first().map{it.ref()}.toSet())
        }finally{db.close()}
    }
}
