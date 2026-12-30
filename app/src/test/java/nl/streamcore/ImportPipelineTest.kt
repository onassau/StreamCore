package nl.streamcore

import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ImportPipelineTest{
    @Test fun batchesAreWrittenInTheOrderOfArrival()=runBlocking{
        val written=mutableListOf<List<Int>>()
        (1..1003).asFlow().inBatches(10,4,prepare={rows->Thread.sleep(((rows.first()*7)%5).toLong());rows.map{it*2}}){written+=it}
        assertEquals((1..1003).map{it*2},written.flatten())
        assertEquals(101,written.size);assertEquals(3,written.last().size)
        (1..0).asFlow().inBatches(10,4,prepare={it}){fail("Nothing to write")}
    }
    @Test fun aSlowDatabaseHoldsTheDownloadBack()=runBlocking{
        val arrived=AtomicInteger();val gate=CompletableDeferred<Unit>()
        val import=launch(Dispatchers.Default){(1..10_000).asFlow().onEach{arrived.incrementAndGet()}.inBatches(10,3,prepare={it}){gate.await()}}
        delay(300);assertTrue("${arrived.get()}",arrived.get()<=70)
        gate.complete(Unit);import.join();assertEquals(10_000,arrived.get())
    }
    @Test fun aFailureComesOutAsItWasThrownAndStopsTheWriting()=runBlocking{
        val broken=flow{repeat(25){emit(it)};throw IOException("connection")}
        assertEquals("connection",assertThrows(IOException::class.java){runBlocking{broken.inBatches(10,2,prepare={it}){}}}.message)
        assertEquals("seal",assertThrows(IllegalStateException::class.java){runBlocking{(1..100).asFlow().inBatches(10,2,prepare={if(50 in it)error("seal") else it}){}}}.message)
        assertEquals("disk",assertThrows(IOException::class.java){runBlocking{(1..100).asFlow().inBatches(10,2,prepare={it}){throw IOException("disk")}}}.message)
        var writes=0
        val import=launch(Dispatchers.Default){(1..100_000).asFlow().onEach{delay(1)}.inBatches(10,2,prepare={it}){writes++}}
        delay(150);import.cancelAndJoin();val stopped=writes;delay(50);assertEquals(stopped,writes)
    }
    @Test fun oneCryptoServesManyThreads()=runBlocking{
        val crypto=CatalogCrypto(SecretKeySpec(ByteArray(16){it.toByte()},"AES"))
        val token=crypto.identityToken("a","b")
        val sealed=(1..400).map{i->async(Dispatchers.Default){
            assertEquals(token,crypto.identityToken("a","b"));assertNotEquals(token,crypto.identityToken("ab",""))
            val bytes=crypto.seal("place$i","text $i");assertEquals("text $i",crypto.open("place$i",bytes))
            assertThrows(Exception::class.java){crypto.open("other",bytes)};bytes.copyOf(12).toList()
        }}.map{it.await()}
        assertEquals("Every text has its own nonce",400,sealed.distinct().size)
    }
    @Test fun theShortWayThroughATitleGivesTheSameKey(){
        val parts=listOf("Zee","&","  "," ","(2019)","[4K]","HD"," - 2011","É","ß","NL | ","EN|","\t","İ","東京","!","2049","|","_","ﬁ","\u200e","K9")
        val random=java.util.Random(7)
        repeat(20_000){
            val text=(0..random.nextInt(6)).joinToString(if(random.nextBoolean())" " else ""){parts[random.nextInt(parts.size)]}
            assertEquals(text,SearchNormalizer.normalizeAny(text),SearchNormalizer.normalize(text))
            assertEquals(text,tidy(text).ifBlank{text},stripTagless(text))
        }
    }
    /** [stripMediaTitleTags] for a text without tags is only the tidying. */
    private fun stripTagless(text:String)=if('|' in text)tidy(text).ifBlank{text} else stripMediaTitleTags(text,normalize=true)
}
