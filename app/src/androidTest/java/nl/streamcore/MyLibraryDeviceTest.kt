package nl.streamcore

import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
class MyLibraryDeviceTest{
    @Test fun pagingHonorsProfileCollectionVisibilityAndExplicitRecovery()=runBlocking{
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
        val a=Media("same","one","Example Film",MediaKind.MOVIE,"https://example.test/a")
        val b=a.copy(source="two",title="Other Film")
        val dao=db.catalog()
        try{
            dao.insert(listOf(a,b).map{crypto.row(it,"active")})
            for(source in listOf("one","two"))dao.activate(ActiveCatalog(source,"MOVIE","active"))
            val local=PersonalLibraryRepository(db,ProfileContext.LOCAL)
            val other=PersonalLibraryRepository(db,ProfileContext("other"))
            local.toggle(LibraryCollection.FAVORITE,LibraryMediaRef.from(a))
            other.toggle(LibraryCollection.FAVORITE,LibraryMediaRef.from(b))
            local.toggle(LibraryCollection.WATCHLIST,LibraryMediaRef.from(b))
            dao.favorite(FavoriteRow("same"))
            suspend fun rows(profile:String=ProfileContext.LOCAL.id,collection:String="FAVORITE",sources:List<String> = listOf("one","two"),recover:Boolean=false,search:String="",aliases:KeyList=KeyList.NONE):List<String>{
                val page=dao.libraryPage(profile,collection,sources,"",search,recover,searchAliasKeys=aliases).load(PagingSource.LoadParams.Refresh(null,40,false))
                return (page as PagingSource.LoadResult.Page).data.map{it.source}
            }
            assertEquals(listOf("one"),rows())
            assertEquals(listOf("two"),rows(profile="other"))
            assertEquals(listOf("two"),rows(collection="WATCHLIST"))
            assertEquals(emptyList<String>(),rows(sources=listOf("two")))
            assertEquals(listOf("two"),rows(recover=true))
            assertEquals(emptyList<String>(),rows(profile="other",recover=true))
            assertEquals(emptyList<String>(),rows(search="missing"))
            assertEquals(listOf("one"),rows(search="film example"))
            val alias=KeyList.of(MetadataFilterIdentity.from(a).searchAliasToken(a.identity().year))
            assertEquals(listOf("one"),rows(search="translated",aliases=alias))
            assertEquals(emptyList<String>(),rows(profile="other",search="translated",aliases=alias))
            assertEquals(emptyList<String>(),rows(sources=listOf("two"),search="translated",aliases=alias))
            dao.setVisibility(VisibilityRule("two","MOVIE","ITEM","same",true))
            assertEquals(emptyList<String>(),rows(collection="WATCHLIST"))
            assertEquals(emptyList<String>(),rows(recover=true))
            assertEquals(emptyList<String>(),rows(profile="other"))
            dao.clearVisibility("two","MOVIE","ITEM","same")
            assertEquals(listOf("two"),rows(collection="WATCHLIST"))
        }finally{db.close()}
    }
}
