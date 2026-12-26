package nl.streamcore

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.MessageDigest

class DemoVideoTest{
    @get:Rule val temporary=TemporaryFolder()
    private val root=listOf(File("../Demo-data"),File("Demo-data")).first{it.isDirectory}
    private fun sha(b:ByteArray)=MessageDigest.getInstance("SHA-256").digest(b).joinToString(""){"%02x".format(it)}
    private val one=ByteArray(200_000){it.toByte()};private val two=ByteArray(70_000){(it*7).toByte()}
    private val files=listOf(DemoVideoFile("video/one.mp4",one.size.toLong(),sha(one)),DemoVideoFile("video/two.ts",two.size.toLong(),sha(two)))
    private fun answer(b:ByteArray)=MockResponse().setBody(Buffer().write(b))
    private fun store(server:MockWebServer,folder:File=File(temporary.root,"v"))=DemoVideoStore(folder,server.url("/").toString(),files)

    /** The published files are the ones in the repository, and every stream of the catalogue is among them. */
    @Test fun thePinnedFilesAreThoseOfTheCatalogue(){
        for(f in DemoVideoStore.FILES)File(root,f.path).readBytes().let{assertEquals(f.path,f.bytes,it.size.toLong());assertEquals(f.path,f.sha256,sha(it))}
        assertEquals(DemoCatalog(File(root,"catalog.json").readText()).videos.values.map{it.getString("file")}.toSet(),DemoVideoStore.FILES.map{it.path}.toSet())
        assertTrue(DemoVideoStore.BASE.matches(Regex("https://raw\\.githubusercontent\\.com/onassau/StreamCore/v[0-9.]+/Demo-data/")))
    }
    @Test fun aFetchedVideoStaysAndIsNotFetchedAgain()=MockWebServer().use{server->
        val s=store(server);assertEquals(DemoVideoState.Missing,s.state.value);assertThrows(IOException::class.java){s.file("video/one.mp4")}
        server.enqueue(answer(one));server.enqueue(answer(two));s.fetch()
        assertEquals(DemoVideoState.Ready,s.state.value);assertArrayEquals(one,s.file("video/one.mp4").readBytes())
        assertEquals("/video/one.mp4",server.takeRequest().path)
        s.fetch();assertEquals(DemoVideoState.Ready,store(server).state.value);assertEquals(2,server.requestCount)
        assertThrows(IOException::class.java){s.file("video/other.mp4")}
        s.clear();assertEquals(DemoVideoState.Missing,s.state.value);assertEquals(0,File(temporary.root,"v").list()!!.size)
    }
    @Test fun otherContentIsRefusedAndASecondAttemptFetchesTheRest()=MockWebServer().use{server->
        val s=store(server)
        server.enqueue(answer(one));server.enqueue(answer(two.copyOf().also{it[5]=1}));s.fetch()
        assertEquals(DemoVideoState.Failed,s.state.value);assertArrayEquals(one,s.file("video/one.mp4").readBytes());assertThrows(IOException::class.java){s.file("video/two.ts")}
        for(bad in listOf(answer(two+1),answer(two.copyOf(10)),MockResponse().setResponseCode(404),MockResponse().setResponseCode(302).setHeader("Location",server.url("/x")))){
            server.enqueue(bad);s.fetch();assertEquals(DemoVideoState.Failed,s.state.value)
        }
        server.enqueue(answer(two));s.fetch();assertEquals(DemoVideoState.Ready,s.state.value);assertEquals(7,server.requestCount)
        assertEquals(setOf("one.mp4","two.ts"),File(temporary.root,"v").list()!!.toSet())
    }
    @Test fun aCancelledDownloadLeavesNothingHalf()=MockWebServer().use{server->
        val s=store(server);server.enqueue(answer(one).throttleBody(20_000,100,java.util.concurrent.TimeUnit.MILLISECONDS))
        val t=kotlin.concurrent.thread{s.fetch()}
        while((s.state.value as? DemoVideoState.Loading)?.fraction?.let{it>0f}!=true)Thread.sleep(5)
        s.cancel();t.join(5_000);assertFalse(t.isAlive)
        assertEquals(DemoVideoState.Missing,s.state.value);assertEquals(0,File(temporary.root,"v").list()!!.size)
    }
}
