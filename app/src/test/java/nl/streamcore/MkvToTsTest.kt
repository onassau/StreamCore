package nl.streamcore

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import kotlin.random.Random

class MkvToTsTest{
    private class Memory(val bytes:ByteArray):KeptFile{
        var closed=0;override val size get()=bytes.size.toLong()
        override fun read(at:Long,into:ByteArray,length:Int):Int{val n=minOf(length,bytes.size-at.toInt());bytes.copyInto(into,0,at.toInt(),at.toInt()+n);return n}
        override fun close(){closed++}
    }
    private fun id(v:Long)=(3 downTo 0).map{(v shr (8*it)).toByte()}.dropWhile{it==0.toByte()}.toByteArray()
    private fun e(id:Long,body:ByteArray)=id(id)+(0..7).map{if(it==0)1 else (body.size.toLong() shr (8*(7-it))).toByte()}.toByteArray()+body
    private fun n(id:Long,v:Long)=e(id,ByteArray(8){(v shr (8*(7-it))).toByte()})
    private fun s(id:Long,v:String)=e(id,v.toByteArray())
    private fun nal(type:Int,size:Int,r:Random)=ByteArray(size){if(it==0)type.toByte() else (r.nextInt(255)+1).toByte()}
    private fun long(v:Int)=ByteArray(4){(v shr (8*(3-it))).toByte()}

    private class Film(val file:ByteArray,val pictures:List<ByteArray>,val sound:List<ByteArray>)
    /** Pictures of a group are stored as I P B B, so what is stored next is not what is shown next. */
    private fun film(groups:Int,pictureSize:Int,codec:String="A_AC3",cues:Boolean=true,strip:Boolean=false,extra:ByteArray=ByteArray(0)):Film{
        val r=Random(7);val pictures=ArrayList<ByteArray>();val sound=ArrayList<ByteArray>();val sps=nal(0x67,12,r);val pps=nal(0x68,5,r)
        val avc=byteArrayOf(1,100,0,40,0xFF.toByte(),0xE1.toByte(),0,sps.size.toByte())+sps+byteArrayOf(1,0,pps.size.toByte())+pps
        val squeezed=if(strip)e(0x6D80,e(0x6240,e(0x5034,n(0x4254,3)+e(0x4255,byteArrayOf(0x0B,0x77))))) else ByteArray(0)
        val tracks=e(0x1654AE6B,e(0xAE,n(0xD7,1)+n(0x83,1)+s(0x86,"V_MPEG4/ISO/AVC")+e(0x63A2,avc)+n(0x23E383,40_000_000))+
            e(0xAE,n(0xD7,2)+n(0x83,2)+s(0x86,codec)+s(0x22B59C,"eng")+squeezed)+e(0xAE,n(0xD7,3)+n(0x83,2)+s(0x86,"A_AC3")+s(0x22B59C,"dut")+n(0x88,0)))
        val info=e(0x1549A966,n(0x2AD7B1,1_000_000)+e(0x4489,ByteArray(8){(java.lang.Double.doubleToLongBits(groups*160.0) shr (8*(7-it))).toByte()}))
        val clusters=ByteArrayOutputStream();val places=ArrayList<Pair<Int,Int>>();val start=info.size+tracks.size
        for(g in 0 until groups){
            places+=(start+clusters.size()) to g*160
            val body=ByteArrayOutputStream().apply{write(n(0xE7,g*160L))}
            fun block(track:Int,time:Int,key:Boolean,data:ByteArray)=body.write(e(0xA3,byteArrayOf((0x80 or track).toByte(),(time shr 8).toByte(),time.toByte(),if(key)0x80.toByte() else 0)+data))
            listOf(0,120,40,80).forEachIndexed{i,time->
                val piece=nal(if(i==0)0x65 else 0x41,pictureSize+r.nextInt(300),r);pictures+=piece;block(1,time,i==0,long(piece.size)+piece)
                val tone=byteArrayOf(0x0B,0x77)+ByteArray(600){r.nextInt().toByte()};sound+=tone
                block(2,i*32,true,if(strip)tone.copyOfRange(2,tone.size) else tone);block(3,i*32,true,byteArrayOf(0x0B,0x77,g.toByte()))
            }
            clusters.write(e(0x1F43B675,body.toByteArray()))
        }
        val index=if(cues)e(0x1C53BB6B,places.map{(at,time)->e(0xBB,n(0xB3,time.toLong())+e(0xB7,n(0xF7,1)+n(0xF1,at.toLong())))}.fold(ByteArray(0),ByteArray::plus)) else ByteArray(0)
        // The index of a real film stands at the end, where only the first lines say it is.
        fun seek(at:Long)=e(0x114D9B74,e(0x4DBB,e(0x53AB,id(0x1C53BB6B))+n(0x53AC,at)))
        val head=seek(0).size;val moved=if(cues)e(0x1C53BB6B,places.map{(at,time)->e(0xBB,n(0xB3,time.toLong())+e(0xB7,n(0xF7,1)+n(0xF1,at.toLong()+head)))}.fold(ByteArray(0),ByteArray::plus)) else index
        val content=seek((head+start+clusters.size()).toLong())+info+tracks+clusters.toByteArray()+moved+extra
        return Film(e(0x1A45DFA3,s(0x4282,"matroska"))+e(0x18538067,content),pictures,sound)
    }
    private fun all(f:KeptFile):ByteArray{val b=ByteArray(f.size.toInt());val part=ByteArray(77_777);var at=0;while(at<b.size){val n=f.read(at.toLong(),part,part.size);part.copyInto(b,at,0,n);at+=n};assertEquals(-1,f.read(f.size,part,1));return b}
    private class Seen{val pieces=ArrayList<ByteArrayOutputStream>();var count=-1;val clocks=ArrayList<Long>()}
    /** Reads TS as a player does and checks the counters over the whole film. */
    private fun play(ts:ByteArray):Map<Int,Seen>{
        assertEquals(0,ts.size%188);val seen=java.util.TreeMap<Int,Seen>()
        for(at in ts.indices step 188){
            assertEquals(0x47,ts[at].toInt());fun u(i:Int)=ts[at+i].toInt() and 255
            val pid=u(1) and 31 shl 8 or u(2);if(pid==0x1FFF)continue
            val s=seen.getOrPut(pid){Seen()};val count=u(3) and 15
            if(s.count>=0)assertEquals("No packet is missing in $pid",(s.count+1)%16,count);s.count=count
            var from=4;if(u(3) and 0x20!=0){val n=u(4);if(n>0 && u(5) and 0x10!=0)s.clocks+=(u(6).toLong() shl 25)+(u(7) shl 17)+(u(8) shl 9)+(u(9) shl 1)+(u(10) shr 7);from+=1+n}
            if(u(1) and 0x40!=0)s.pieces+=ByteArrayOutputStream()
            s.pieces.last().write(ts,at+from,188-from)
        }
        return seen
    }
    private fun time(p:ByteArray,i:Int)=((p[i].toLong() and 14) shl 29)+((p[i+1].toLong() and 255) shl 22)+((p[i+2].toLong() and 254) shl 14)+((p[i+3].toLong() and 255) shl 7)+((p[i+4].toLong() and 255) shr 1)
    private fun endsWith(b:ByteArray,tail:ByteArray)=b.size>=tail.size && b.copyOfRange(b.size-tail.size,b.size).contentEquals(tail)

    /** Three subtitle tracks between large pictures: plain Dutch, squeezed English and styled Dutch for foreign parts. */
    private fun spoken(index:Int):ByteArray{
        fun squeeze(b:ByteArray)=ByteArrayOutputStream().also{o->java.util.zip.DeflaterOutputStream(o).use{it.write(b)}}.toByteArray()
        fun track(number:Long,codec:String,language:String,more:ByteArray=ByteArray(0))=e(0xAE,n(0xD7,number)+n(0x83,17)+s(0x86,codec)+s(0x22B59C,language)+more)
        val tracks=e(0x1654AE6B,e(0xAE,n(0xD7,1)+n(0x83,1)+s(0x86,"V_MPEG4/ISO/AVC"))+track(2,"S_TEXT/UTF8","dut")+track(3,"S_TEXT/UTF8","eng",e(0x6D80,e(0x6240,e(0x5034,n(0x4254,0)))))+
            track(4,"S_TEXT/ASS","dut",n(0x55AA,1)+s(0x536E,"Borden"))+track(5,"S_HDMV/PGS","dut"))
        val info=e(0x1549A966,n(0x2AD7B1,1_000_000));val start=info.size+tracks.size;val clusters=ByteArrayOutputStream();val cues=ByteArrayOutputStream()
        for(g in 0 until 12){
            val body=ByteArrayOutputStream().apply{write(n(0xE7,g*2_000L))};val at=start+clusters.size()
            body.write(e(0xA3,byteArrayOf(0x81.toByte(),0,0,0x80.toByte())+ByteArray(90_000){1}))
            for((t,text) in listOf(2 to "<i>Regel $g</i>\r\nvervolg".toByteArray(),3 to squeeze("Line $g".toByteArray()),4 to "$g,0,Default,,0,0,0,,{\\an8}Bord, $g\\Nonder".toByteArray())){
                if(index>0)cues.write(e(0xBB,n(0xB3,g*2_000L+500)+e(0xB7,n(0xF7,t.toLong())+n(0xF1,at.toLong())+if(index>1)n(0xF0,body.size().toLong()) else ByteArray(0))))
                body.write(e(0xA0,e(0xA1,byteArrayOf((0x80 or t).toByte(),1,0xF4.toByte(),0)+text)+if(t==3)ByteArray(0) else n(0x9B,1_200)))
            }
            clusters.write(e(0x1F43B675,body.toByteArray()))
        }
        return e(0x1A45DFA3,s(0x4282,"matroska"))+e(0x18538067,info+tracks+clusters.toByteArray().let{c->if(index==0)c else e(0x1C53BB6B,cues.toByteArray()).let{i->
            // The index stands in front here, so every place moves by its size; numbers have a fixed length.
            val moved=ByteArrayOutputStream();var p=0
            while(p<i.size){if(p+9<=i.size && i[p]==0xF1.toByte() && i[p+1]==1.toByte() && i[p+8]==8.toByte()){var v=0L;for(k in 0..7)v=(v shl 8) or (i[p+9+k].toLong() and 255);moved.write(n(0xF1,v+i.size));p+=17}else moved.write(i[p++].toInt())}
            moved.toByteArray()+c
        }})
    }
    @Test fun theSubtitlesInTheFilmAreRead(){
        for(index in 0..2){
            var read=0L;val source=Memory(spoken(index));val film=MkvFile.open(object:KeptFile by source{override fun read(at:Long,into:ByteArray,length:Int)=source.read(at,into,length).also{read+=it}})
            assertEquals("Pictures cannot be sent",listOf(2L,3L,4L),film.texts.map{it.number});assertTrue(film.pictureTexts);read=0
            val dutch=film.subtitles(film.texts[0]);assertEquals((0 until 12).map{SubtitleCue(it*2_000L+500,it*2_000L+1_700,"Regel $it\nvervolg")},dutch)
            if(index==2)assertTrue("Only the lines are read: $read",read<200_000)
            val english=film.subtitles(film.texts[1]);assertEquals("Line 3",english[3].text);assertEquals("Until the next one",8_500L,english[3].end);assertEquals(27_500L,english.last().end)
            assertEquals("Bord, 5\nonder",film.subtitles(film.texts[2])[5].text)
            class Enough:Exception()
            try{film.subtitles(film.texts[0]){throw Enough()};fail()}catch(_:Enough){}
        }
    }
    @Test fun theRightSubtitlesAreChosen(){
        fun t(number:Long,language:String,forced:Boolean=false,hearing:Boolean=false,default:Boolean=false)=MkvTrack(number,17,"S_TEXT/UTF8",ByteArray(0),0,language,default,ByteArray(0),true,0,0,"",forced,hearing)
        val all=listOf(t(1,"eng",default=true),t(2,"dut",forced=true,default=true),t(3,"dut",hearing=true),t(4,"dut"))
        assertEquals(4L,wishedText(all,listOf("nl"),"eng")?.number);assertEquals("Only the foreign parts",2L,wishedText(all,listOf("nl","en"),"dut")?.number)
        assertEquals("Second choice",1L,wishedText(all,listOf("fr","en"),"jpn")?.number);assertNull(wishedText(all,listOf("fr"),"eng"));assertNull(wishedText(all,emptyList(),"eng"))
        assertEquals("Better than nothing",3L,wishedText(all.take(3),listOf("nl"),"und")?.number)
    }
    @Test fun aChosenSoundGoesAlone(){
        val ts=play(all(MkvToTs.open(Memory(film(2,500).file),"en",3)));assertEquals(setOf(0,0x1000,0x100,0x101),ts.keys);assertTrue(ts[0x101]!!.pieces.first().size()<600)
    }
    @Test fun picturesAndSoundStayTheSameInAnotherWrapping(){
        val film=film(60,30_000);val source=Memory(film.file);val ts=MkvToTs.open(source);assertEquals(9_600L,ts.duration)
        val seen=play(all(ts));assertEquals("Two tables, one picture, two sounds",setOf(0,0x1000,0x100,0x101,0x102),seen.keys)
        val pictures=seen[0x100]!!.pieces.map{it.toByteArray()};assertEquals(film.pictures.size,pictures.size)
        film.pictures.zip(pictures).forEachIndexed{i,(a,b)->assertTrue("Picture $i",endsWith(b,byteArrayOf(0,0,0,1)+a))}
        film.sound.zip(seen[0x101]!!.pieces.map{it.toByteArray()}).forEach{(a,b)->assertTrue(endsWith(b,a))}
        var last=-1L
        pictures.forEachIndexed{i,p->
            val shown=time(p,9);val stored=if(p[7].toInt() and 0x40!=0)time(p,14) else shown
            assertEquals(180_000L+(i/4*160+listOf(0,120,40,80)[i%4])*90,shown);assertTrue("In order",stored>last && stored<=shown);last=stored
        }
        val clocks=seen[0x100]!!.clocks;assertEquals(film.pictures.size,clocks.size);assertEquals(clocks.sorted(),clocks)
        ts.close();assertEquals(1,source.closed)
    }
    @Test fun everyPlaceCanBeReadByItself(){
        val file=film(60,30_000).file;val whole=all(MkvToTs.open(Memory(file)));val other=MkvToTs.open(Memory(file));val r=Random(3)
        assertEquals(whole.size.toLong(),other.size)
        repeat(40){val at=r.nextInt(whole.size-5000);val part=ByteArray(5000);var n=0;while(n<5000){val got=ByteArray(5000-n);val k=other.read(at.toLong()+n,got,got.size);got.copyInto(part,n,0,k);n+=k};assertArrayEquals(whole.copyOfRange(at,at+5000),part)}
    }
    @Test fun theWishedSoundComesFirst(){
        fun first(language:String)=play(all(MkvToTs.open(Memory(film(2,500).file),language)))[0x101]!!.pieces.first().size()
        assertTrue(first("")>600);assertTrue("The short Dutch frames",first("nl")<600)
    }
    @Test fun aLeftOutBeginningIsPutBack(){
        val film=film(2,500,strip=true);film.sound.zip(play(all(MkvToTs.open(Memory(film.file))))[0x101]!!.pieces.map{it.toByteArray()}).forEach{(a,b)->assertTrue(endsWith(b,a))}
    }
    @Test fun whatDoesNotFitIsRefused(){
        fun refused(file:ByteArray)=try{MkvToTs.open(Memory(file));false}catch(_:NotRepackable){true}
        assertTrue("No index",refused(film(2,500,cues=false).file));assertTrue("No MKV",refused(ByteArray(5000)))
        val dts=film(2,500,codec="A_DTS").file;assertEquals("Another sound is left",setOf(0,0x1000,0x100,0x101),play(all(MkvToTs.open(Memory(dts)))).keys)
        assertTrue("Junk after the end does no harm",play(all(MkvToTs.open(Memory(film(2,500,extra=e(0xEC,ByteArray(3000))).file)))).isNotEmpty())
    }
    @Test fun theTvBrowserGetsWhatItCanPlay()=runBlocking{
        val film=film(2,500).file;val movie=Media("1","s","Film",MediaKind.MOVIE,"https://iptv.example.test/f.mkv")
        val item=StreamToItem(movie,"Film",listOf(movie.url),0,ProfileContext.LOCAL,kept=KeptTitle("mp4"){Memory(film)})
        StreamToServer(InetAddress.getByName("127.0.0.1")).use{server->
            suspend fun kinds(mkv:Boolean?)=pageItem(server,item,mkv,"").urls.map{it.substringAfterLast('.')}
            assertEquals("Both when nothing is known",listOf("mkv","ts"),kinds(null));assertEquals(listOf("ts"),kinds(false));assertEquals(listOf("mkv"),kinds(true))
            val stream=StreamToItem(movie,"Film",listOf(movie.url),0,ProfileContext.LOCAL);assertSame("One connection",stream,pageItem(server,stream,null,""))
        }
    }
    @Test fun aStreamIsPassedOnThroughOneConnection()=runBlocking{
        val film=film(60,30_000).file;val whole=all(MkvToTs.open(Memory(film)));val lo=InetAddress.getByName("127.0.0.1")
        val provider=MockWebServer().apply{dispatcher=object:Dispatcher(){override fun dispatch(request:RecordedRequest):MockResponse{
            if(request.path=="/plain.mkv")return MockResponse().setBody(Buffer().write(film))
            val at=request.getHeader("Range")!!.removePrefix("bytes=").removeSuffix("-").toInt()
            return MockResponse().setResponseCode(206).setHeader("Content-Range","bytes $at-${film.size-1}/${film.size}").setBody(Buffer().write(film,at,film.size-at))
        }};start(lo,0)}
        StreamToServer(lo).use{server->
            server.start();val offer=server.repack(ProviderFile(provider.url("/f.mkv").toString(),true),"","http-get:*:video/mpeg:*")!!
            assertEquals("video/mpeg",offer.type);assertTrue(offer.url.endsWith(".ts"));assertEquals(whole.size.toLong(),offer.size)
            java.net.URI(offer.url).toURL().openConnection(java.net.Proxy.NO_PROXY).getInputStream().use{assertArrayEquals(whole,it.readBytes())}
            assertTrue("The start, the index and back: ${provider.requestCount}",provider.requestCount<=4)
        }
        try{ProviderFile(provider.url("/plain.mkv").toString(),true);fail()}catch(_:NotRepackable){}
        provider.shutdown()
    }
}
