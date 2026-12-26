package nl.streamcore

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import nl.streamcore.ipc.MetadataWire as W
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class MetadataHeadlessTest {
    @Test fun candidatePayloadIsBoundedAndCorrelated(){
        val id=UUID.randomUUID().toString()
        val handle=UUID.randomUUID().toString()
        val raw="""[{"handle":"$handle","title":"Example","kind":"MOVIE","year":2026,"originalTitle":"Original","overview":"Short","rating":8.0,"votes":100}]"""
        val data=Bundle().apply{putString("session",id);putString("candidates",raw)}
        val parsed=parseHeadlessSearch(data,"MOVIE")
        assertEquals(id,parsed.session)
        assertEquals(handle,parsed.candidates.single().handle)
        assertEquals(2026,parsed.candidates.single().year)
        assertTrue(runCatching{parseHeadlessSearch(data,"SERIES")}.isFailure)
        data.putString("candidates","x".repeat(W.MAX_CANDIDATE_JSON+1))
        assertTrue(runCatching{parseHeadlessSearch(data,"MOVIE")}.isFailure)
        data.putString("candidates",raw)
        data.putString("session","invalid")
        assertTrue(runCatching{parseHeadlessSearch(data,"MOVIE")}.isFailure)
        data.putString("session",id)
        data.putString("candidates",raw.dropLast(1)+","+raw.drop(1))
        assertTrue(runCatching{parseHeadlessSearch(data,"MOVIE")}.isFailure)
    }
    @Test fun independentlyInstalledExtensionRejectsUnpairedHostAndWrongPin()=runBlocking{
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val options=discoverMetadataServices(context)
        val required=InstrumentationRegistry.getArguments().getString("requireCompanion")=="true"
        if(required)assertEquals("Expected one separately installed companion",1,options.size)
        else assumeTrue(options.size==1)
        val option=options.single()
        assertTrue(option.trusted(context))
        assertNotNull(extensionSetupIntent(context,option))
        assertFalse(option.copy(fingerprint="invalid").trusted(context))
        withContext(Dispatchers.Main.immediate){
            val client=MetadataServiceClient(context,option)
            try{
                client.connect()
                val status=runCatching{client.status()}.exceptionOrNull()
                assertTrue("Expected unpaired status, got "+status,(status as? MetadataServiceError)?.status==W.UNPAIRED)
                val denied=runCatching{client.search(MetadataQuery("Synthetic","MOVIE",2026,"nl-NL"))}.exceptionOrNull()
                assertEquals(W.UNPAIRED,(denied as? MetadataServiceError)?.status)
                // Lists are behind the same pairing; an extension without them says so.
                val lists=(runCatching{client.listSources("nl-NL")}.exceptionOrNull() as? MetadataServiceError)?.status
                assertTrue("Unexpected list status "+lists,lists in setOf(W.UNPAIRED,W.INCOMPATIBLE))
            }finally{client.close()}
        }
    }
}
