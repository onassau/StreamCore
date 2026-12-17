package nl.streamcore

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.paging.LoadState
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

@RunWith(AndroidJUnit4::class)
class SeamlessCatalogDeviceTest{
    @get:Rule val compose=createComposeRule()
    @Test fun refreshPreservesExistingCardsButDoesNotInventEmptyResults(){
        val refresh=mutableStateOf<LoadState>(LoadState.NotLoading(false))
        val count=mutableStateOf(1)
        var retries=0
        compose.setContent{MaterialTheme{CatalogRefreshFrame(count.value,refresh.value,true,{retries++},{Text("Geen resultaten")}){
            Text("Filmkaart")
        }}}
        compose.onNodeWithText("Filmkaart").assertExists()
        compose.runOnIdle{refresh.value=LoadState.Loading}
        compose.onNodeWithText("Filmkaart").assertExists()
        compose.runOnIdle{refresh.value=LoadState.Error(IllegalStateException("synthetic"))}
        compose.onNodeWithText("Filmkaart").assertExists()
        compose.onNodeWithText("Vernieuwen mislukt · opnieuw proberen").performClick()
        compose.runOnIdle{assertEquals(1,retries);count.value=0;refresh.value=LoadState.Loading}
        compose.onNodeWithText("Filmkaart").assertDoesNotExist()
        compose.onNodeWithText("Geen resultaten").assertDoesNotExist()
        compose.runOnIdle{refresh.value=LoadState.NotLoading(false)}
        compose.onNodeWithText("Geen resultaten").assertExists()
    }
    @Test fun fullEligibleCountForLoadedTitleRespectsFiltersVisibilityAndRejection()=runBlocking{
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(context,CatalogDb::class.java).build()
        val md=Room.inMemoryDatabaseBuilder(context,MetadataCacheDb::class.java).build()
        val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
        val a=Media("a","one","NL | Film (2026)",MediaKind.MOVIE,group="NL | Movies")
        val b=a.copy(id="b",source="two",title="DE | Film (2026)",group="DE | Movies")
        val ids=listOf("one","two")
        val scope=identitySourceScope(ids)
        val index=ProgressiveIdentityIndex(db,md,crypto)
        try{
            db.catalog().insert(listOf(a,b).map{crypto.row(it,"gen")})
            ids.forEach{db.catalog().activate(ActiveCatalog(it,"MOVIE","gen"))}
            assertTrue(index.process(PendingIdentity("MOVIE","film",2,1L),ids))
            suspend fun links(excluded:List<String> = emptyList(),session:String=IdentityPublication.session.value)=
                db.catalog().seamlessMembers(ids,"MOVIE","","",false,excluded,session=session,sourceScope=scope,titles=listOf("film"),loadedIds=listOf("a")).first()
            assertEquals(2,links().single().variantCount)
            assertEquals(2,projectSeamless(listOf(a),links()).single().media.variantCount)
            assertTrue(links(listOf("DE")).isEmpty())
            assertTrue(links(session="invalid").isEmpty())
            db.catalog().setVisibility(VisibilityRule("two","MOVIE","ITEM","b",true))
            assertTrue(links().isEmpty())
            db.catalog().setVisibility(VisibilityRule("two","MOVIE","ITEM","b",false))
            index.review(a,b,ids,"REJECT")
            assertTrue(links().isEmpty())
        }finally{db.close();md.close()}
    }
}
