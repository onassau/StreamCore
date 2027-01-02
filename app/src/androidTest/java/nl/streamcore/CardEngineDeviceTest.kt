package nl.streamcore

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CardEngineDeviceTest{
    @Test fun sharedCardReadsOnlyTheCurrentEligiblePublishedVersions()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,CatalogDb::class.java).build()
        try{
            val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){(it+1).toByte()},"AES"))
            val a=Media("a","s","Harbor Lights (2024)",MediaKind.MOVIE,"http://127.0.0.1:9/a",group="Studio")
            val b=Media("b","s","Havenlichten (2024)",MediaKind.MOVIE,"http://127.0.0.1:9/b",group="Other")
            val dao=db.catalog();dao.insert(listOf(crypto.row(a,"g"),crypto.row(b,"g")));dao.activate(ActiveCatalog("s","MOVIE","g"))
            val identities=db.identityIndex()
            for(m in listOf(a,b)){
                val title=m.identity().key
                identities.putMembers(listOf(LogicalMember(m.source,m.id,m.kind.name,title,"canonical:fixture","CONFIRMED","proof")))
                identities.publish(LogicalPublication(m.kind.name,title,"proof","session",identities.activeStamp(),"scope",1L))
            }
            val scope=CatalogBrowseScope(listOf("s"),MediaKind.MOVIE,BrowseChoice(),"Harbor",null,Long.MAX_VALUE,null)
            val engine=CardEngine(db){crypto}
            val candidateKeys=listOf(a.identity().key,b.identity().key,a.identity().key)
            assertEquals(setOf("a","b"),engine.titleCandidates("MOVIE",listOf("s"),candidateKeys).map{it.id}.toSet())
            assertEquals(2,engine.titleCandidates("MOVIE",listOf("s"),candidateKeys).size)
            assertTrue(engine.titleCandidates("MOVIE",emptyList(),candidateKeys).isEmpty())
            assertTrue(engine.titleCandidates("SERIES",listOf("s"),candidateKeys).isEmpty())
            val card=engine.cards(scope,"session","scope",true).single()
            assertEquals(2,card.locator.variantCount)
            assertEquals(card.locator.variantCount,card.versions.size)
            assertEquals(card.locator,engine.locators(scope,"session","scope",true).single())
            assertEquals(2,engine.resolve(card.locator,MediaKind.MOVIE)?.variantCount)
            dao.setVisibility(VisibilityRule("s","MOVIE","GROUP","Other",true))
            assertEquals(1,engine.cards(scope,"session","scope",true).single().locator.variantCount)
            assertEquals(listOf("a"),engine.titleCandidates("MOVIE",listOf("s"),candidateKeys).map{it.id})
            dao.setVisibility(VisibilityRule("s","MOVIE","GROUP","Studio",true))
            assertTrue(engine.cards(scope,"session","scope",true).isEmpty())
            assertNull(engine.resolve(card.locator,MediaKind.MOVIE))
        }finally{db.close()}
    }
}
