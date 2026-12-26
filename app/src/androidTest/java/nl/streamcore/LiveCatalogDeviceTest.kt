package nl.streamcore

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.spec.SecretKeySpec

/** Two devices with their own database, key and source ids. */
@RunWith(AndroidJUnit4::class)
class LiveCatalogDeviceTest{
    private val open=mutableListOf<CatalogDb>()
    @After fun close()=open.forEach{it.close()}
    private inner class Device(key:Int,val source:String,url:String,titles:List<Pair<String,String>>){
        val crypto=CatalogCrypto(SecretKeySpec(ByteArray(32){key.toByte()},"AES"))
        val db=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,CatalogDb::class.java).build().also{open+=it}
        var age:Int?=null
        val catalog=LiveCatalog(db.catalog(),crypto,{listOf(Source(source,"Bron",url,SourceKind.M3U))}){age}
        init{runBlocking{db.catalog().insert(titles.map{(id,title)->crypto.row(Media(id,source,title,MediaKind.MOVIE,url="https://stream.invalid/$id"),"g")});db.catalog().activate(ActiveCatalog(source,"MOVIE","g"))}}
        fun key(id:String)=PhysicalCatalogKey(source,id)
    }
    @Test fun onlyCommonTitlesOfTheSameProviderAreFound()=runBlocking{
        val a=Device(1,"a","https://tv.example.invalid/x",listOf("1" to "NL | Voorbeeld (2014)","2" to "NL | Zonder jaar","3" to "NL | Alleen hier (2020)","4" to "EN | Voorbeeld (2014)"))
        val b=Device(2,"b","https://tv.example.invalid:8080/other",listOf("81" to "EN | Voorbeeld (2014)","82" to "NL | Zonder jaar","83" to "NL | Alleen daar (2020)"))
        val offer=a.catalog.offer("MOVIE",listOf(listOf(a.key("1"),a.key("4")),listOf(a.key("2")),listOf(a.key("3")),emptyList()))
        assertEquals(4,offer.size);assertEquals(4,offer.codes.size);assertEquals(1,offer.providers.size)
        // Another stream of the same bundle is enough.
        val found=b.catalog.compare(LiveSwipeWire.decode(LiveSwipeWire.encode(offer)) as LiveMessage.Offer)
        assertEquals(listOf("81","82",null,null),found.map{it?.row?.id});assertEquals("Voorbeeld",found[0]!!.title.substringBefore(" ("))
        // The same names at another address share nothing, not even a code.
        val c=Device(3,"c","https://other.example.invalid",listOf("1" to "NL | Voorbeeld (2014)"));assertTrue(c.catalog.compare(offer).all{it==null})
        assertTrue(a.catalog.offer("MOVIE",listOf(listOf(a.key("1")))).codes[0].item!=offer.codes[0].item)
    }
    @Test fun ageLimitOfTheGuestApplies()=runBlocking{
        val a=Device(1,"a","https://tv.example.invalid",listOf("1" to "Voorbeeld (2014)"));val b=Device(2,"b","https://tv.example.invalid",listOf("1" to "Voorbeeld (2014)"))
        val offer=a.catalog.offer("MOVIE",listOf(listOf(a.key("1"))))
        assertNull(b.catalog.compare(offer,12)[0]);b.age=16;assertNull(b.catalog.compare(offer,12)[0]);b.age=12;assertNotNull(b.catalog.compare(offer,12)[0])
    }
}
