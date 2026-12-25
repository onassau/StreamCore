package nl.streamcore

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The embedded player reads a trailer from another package, including duration and seeking. */
@RunWith(AndroidJUnit4::class)
class TrailerPlaybackDeviceTest {
    private val base="content://nl.streamcore.test.trailers/token/"
    private fun play(stream:TrailerStream,seek:Long):Pair<PlaybackException?,Long>{
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val done=CountDownLatch(1)
        var error:PlaybackException?=null;var duration=C.TIME_UNSET;var player:ExoPlayer?=null
        instrumentation.runOnMainSync{
            player=ExoPlayer.Builder(instrumentation.targetContext).build().apply{
                addListener(object:Player.Listener{
                    override fun onPlayerError(e:PlaybackException){error=e;done.countDown()}
                    override fun onPlaybackStateChanged(state:Int){
                        if(state==Player.STATE_READY)duration=getDuration()
                        if(state==Player.STATE_ENDED)done.countDown()
                    }
                })
                setMediaSource(trailerMediaSource(instrumentation.targetContext,stream));volume=0f
                seekTo(seek);prepare();playWhenReady=true
            }
        }
        val finished=done.await(60,TimeUnit.SECONDS)
        instrumentation.runOnMainSync{player?.release()}
        assertTrue("Playback did not finish",finished)
        return error to duration
    }
    @Test fun segmentedStreamHasFullDurationAndSeeks(){
        val resolver=InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
        assertTrue(resolver.openInputStream(Uri.parse(base+"index.m3u8"))!!.use{it.readBytes()}.decodeToString().startsWith("#EXTM3U"))
        val (error,duration)=play(TrailerStream(Uri.parse(base+"index.m3u8"),true),9_000)
        assertNull(generateSequence<Throwable>(error){it.cause}.joinToString(" <- "){it.toString()+" at "+it.stackTrace.firstOrNull()},error)
        assertEquals(12_000.0,duration.toDouble(),500.0)
    }
    /** Playlists made by the extension for a source that keeps picture and sound apart. */
    @Test fun separatePictureAndSoundPlayTogetherAndSeek(){
        val (error,duration)=play(TrailerStream(Uri.parse("content://nl.streamcore.test.trailers/separate/index.m3u8"),true),7_000)
        assertNull(generateSequence<Throwable>(error){it.cause}.joinToString(" <- "){it.toString()+" at "+it.stackTrace.firstOrNull()},error)
        assertEquals(10_000.0,duration.toDouble(),500.0)
    }
    @Test fun unavailableStreamReportsAnErrorInsteadOfHanging(){
        assertNotNull(play(TrailerStream(Uri.parse(base+"missing.mp4")),0).first)
        assertTrue(runCatching{trailerMediaSource(InstrumentationRegistry.getInstrumentation().targetContext,TrailerStream(Uri.parse("https://example.test/v.mp4")))}.isFailure)
    }
}
