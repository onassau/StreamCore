package nl.streamcore

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import nl.streamcore.ipc.MetadataWire as W
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmartPlaybackDeviceTest{
    @get:Rule val compose=createComposeRule()
    private val movie=Media("example","A","Film (2024)",MediaKind.MOVIE,"https://example.test/a",variantCount=3)

    @Test fun testInstallHasItsOwnSandboxAndVisibleLabel(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("nl.streamcore.uat",context.packageName)
        assertEquals("StreamCore Test",context.applicationInfo.loadLabel(context.packageManager).toString())
    }

    @Test fun tapUsesAvailabilityAndHoldSkipsService(){
        var status=true
        var checks=0
        var details=0
        var plays=0
        compose.setContent{
            MaterialTheme{
                Text("Film",Modifier.catalogEntryAction(movie,null,null,{details++},{plays++}){checks++;status})
            }
        }
        compose.onNodeWithText("Film").performClick()
        compose.runOnIdle{assertEquals(1,details);assertEquals(0,plays)}
        compose.onNodeWithText("Film").performTouchInput{longClick()}
        compose.runOnIdle{assertEquals(1,checks);assertEquals(1,plays);status=false}
        compose.onNodeWithText("Film").performClick()
        compose.runOnIdle{assertEquals(1,details);assertEquals(2,plays);assertEquals(2,checks)}
    }

    @Test fun laterHoldCancelsPendingTap(){
        val response=CompletableDeferred<Boolean>()
        var details=0
        var plays=0
        compose.setContent{
            MaterialTheme{
                Text("Film",Modifier.catalogEntryAction(movie,null,null,{details++},{plays++}){response.await()})
            }
        }
        compose.onNodeWithText("Film").performClick()
        compose.onNodeWithText("Film").performTouchInput{longClick()}
        response.complete(true)
        compose.runOnIdle{assertEquals(0,details);assertEquals(1,plays)}
    }

    @Test fun unavailableServiceIsOptionalAndExternalCancellationIsRespected()=runBlocking{
        assertTrue(checkedServiceStatus{true})
        assertTrue(checkedServiceStatus{throw MetadataServiceError(W.BUSY)})
        for(code in listOf(W.UNPAIRED,W.SETUP_REQUIRED,W.FAILED,W.INCOMPATIBLE)){
            assertFalse(checkedServiceStatus{throw MetadataServiceError(code)})
        }
        assertFalse(checkedServiceStatus{throw SecurityException()})
        assertFalse(checkedServiceStatus{awaitCancellation()})
        assertTrue(runCatching{checkedServiceStatus{throw CancellationException()}}.exceptionOrNull() is CancellationException)
    }

    @Test fun evidenceIsPrivateBoundedAndCompatibleWithPreviousTracks(){
        val old=JSONObject("""{"at":100,"audio":["nl"],"subs":[]}""")
        assertEquals(StreamTrackSnapshot(100,listOf("nl"),emptyList()),StreamTrackSnapshot.decode(old))
        val now=System.currentTimeMillis()
        val store=Store(InstrumentationRegistry.getInstrumentation().targetContext)
        val track=StreamTrackSnapshot(now,listOf("en"),listOf("nl"),1080,true,"AAC",2,3_000_000,true)
        val sample=PlaybackSample(streamTrackKey(movie),providerSampleKey(movie.source),now,PlaybackOutcome.SMOOTH,9_000_000L)
        store.saveStreamTracks(movie,track)
        store.recordExperience(now,sample)
        store.recordExperience(now,sample.copy(outcome=PlaybackOutcome.STALLED))
        val result=store.playbackEvidence(listOf(movie),now)
        assertEquals(track,result.tracks[streamTrackKey(movie)])
        assertEquals(PlaybackOutcome.STALLED,result.samples.single{it.key==sample.key && it.time==now}.outcome)
        assertFalse(track.json().toString().contains(movie.url))
        assertTrue(store.readStreamTracks(listOf(movie.copy(url="https://example.test/b")),now).isEmpty())
        val expired=store.playbackEvidence(listOf(movie),now+7*86_400_000L)
        assertTrue(expired.tracks.isEmpty())
        assertFalse(expired.samples.any{it.key==sample.key})
    }
}
