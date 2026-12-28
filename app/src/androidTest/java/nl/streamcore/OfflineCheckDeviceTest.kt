package nl.streamcore

import android.media.*
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.RandomAccessFile

/** The departure check with a real player and real decoders: what plays is told apart from what only looks complete. */
@RunWith(AndroidJUnit4::class)
class OfflineCheckDeviceTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val film=File(context.cacheDir,"departure-check.mp4")
    @After fun clean(){film.delete()}
    private fun check(file:File)=runBlocking{playPieces(context,file.length(),OfflineFile(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY),file.length()){})}

    /** Thirty seconds of a changing colour, made on the device itself. */
    private fun make(seconds:Int=30,perSecond:Int=5){
        val format=MediaFormat.createVideoFormat("video/avc",320,240).apply{
            setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE,200_000);setInteger(MediaFormat.KEY_FRAME_RATE,perSecond);setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
        }
        val codec=MediaCodec.createEncoderByType("video/avc");codec.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start()
        val muxer=MediaMuxer(film.path,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);val info=MediaCodec.BufferInfo()
        var frame=0;var track=-1;val frames=seconds*perSecond
        while(true){
            if(frame<=frames){val i=codec.dequeueInputBuffer(10_000)
                if(i>=0){
                    val time=frame*1_000_000L/perSecond
                    if(frame==frames)codec.queueInputBuffer(i,0,0,time,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    else{
                        codec.getInputImage(i)!!.planes.forEachIndexed{n,p->val b=p.buffer;while(b.hasRemaining())b.put(if(n==0)(60+frame).toByte() else 128.toByte())}
                        codec.queueInputBuffer(i,0,320*240*3/2,time,0)
                    }
                    frame++
                }}
            val o=codec.dequeueOutputBuffer(info,10_000)
            if(o==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){track=muxer.addTrack(codec.outputFormat);muxer.start()}
            else if(o>=0){
                if(info.size>0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0)muxer.writeSampleData(track,codec.getOutputBuffer(o)!!,info)
                codec.releaseOutputBuffer(o,false)
                if(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0)break
            }
        }
        codec.stop();codec.release();muxer.stop();muxer.release()
    }
    @Test fun aFilmThatPlaysIsReadyAndTellsItsLength(){
        make();val found=check(film)
        assertTrue(found.plays);assertEquals(30_000.0,found.duration.toDouble(),1_500.0);assertEquals(film.length(),found.size)
    }
    @Test fun somethingThatIsNoFilmDoesNotPass(){
        film.writeBytes(ByteArray(300_000){(it*31).toByte()});assertFalse(check(film).plays)
    }
    @Test fun aFilmThatBreaksOffDoesNotPass(){
        make();val whole=film.length()
        // The add-on still tells the whole size, but half of it is not there.
        RandomAccessFile(film,"rw").use{it.setLength(whole/2)}
        assertFalse(runBlocking{playPieces(context,whole,OfflineFile(ParcelFileDescriptor.open(film,ParcelFileDescriptor.MODE_READ_ONLY),whole){})}.plays)
    }
}
