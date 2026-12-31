package nl.streamcore

import okhttp3.Call
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

/** The title cannot be put into another container. */
internal class NotRepackable(why:String):IOException(why)

/**
 * Offers an MKV file as MPEG-TS, for a TV that knows the picture and the sound but not the container.
 * Nothing is decoded: the same pictures and sound get other packaging, at the moment that the TV reads them.
 *
 * The index of the MKV cuts the film into parts. Every part gets a fixed place, a little larger than it can need,
 * and what is left over is filled with empty packets. So the length is known at once, any place can be read
 * without the parts before it, and reading the same place twice gives the same bytes.
 */
internal class MkvToTs private constructor(private val source:KeptFile,private val video:MkvTrack,private val audio:List<MkvTrack>,private val scale:Long,val duration:Long,private val parts:List<Part>):KeptFile{
    private class Part(val from:Long,val to:Long,val time:Long,val at:Long,val size:Int)
    private class Frame(val track:MkvTrack,val pts:Long,val from:Int,val to:Int,val key:Boolean){var dts=0L}

    override val size=parts.last().let{it.at+it.size}
    private val ready=object:LinkedHashMap<Int,ByteArray>(4,.75f,true){override fun removeEldestEntry(eldest:MutableMap.MutableEntry<Int,ByteArray>?)=this.size>2 || this.size>1 && values.sumOf{it.size}>24_000_000}
    /** How long a picture waits for one that is stored later but shown first; the same for the whole film. */
    private var wait=-1L

    @Synchronized override fun read(at:Long,into:ByteArray,length:Int):Int{
        if(at>=size)return -1
        val i=parts.binarySearch{when{at<it.at->1;at>=it.at+it.size->-1;else->0}}
        val bytes=ready.getOrPut(i){build(parts[i])}
        val from=(at-parts[i].at).toInt();val n=minOf(length,bytes.size-from)
        System.arraycopy(bytes,from,into,0,n);return n
    }
    override fun close()=source.close()

    private fun build(part:Part):ByteArray{
        val raw=source.exactly(part.from,(part.to-part.from).toInt());val frames=frames(raw)
        val shown=frames.filter{it.track===video};val order=shown.map{it.pts}.sorted()
        if(wait<0)wait=shown.indices.maxOfOrNull{order[it]-shown[it].pts}?.coerceIn(0,90_000) ?: 0
        shown.forEachIndexed{n,f->f.dts=minOf(order[n]-wait,f.pts)}
        val last=HashMap<MkvTrack,Int>();frames.forEachIndexed{n,f->last[f.track]=n}
        val out=Packets(part.size)
        var tables=0
        fun tables(){out.section(0,PAT,tables);out.section(TABLE,map,tables);tables++}
        tables();var next=TABLE_EVERY
        frames.forEachIndexed{n,f->
            if(out.at>=next){tables();next=out.at+TABLE_EVERY}
            // Counters start at zero in every part, so each one ends where the next may begin: a multiple of sixteen.
            out.stream(f.track.pid,pes(raw,f),if(f.track===video)f.dts+START-LEAD else -1,f.key && f.track===video,last[f.track]==n)
        }
        while(tables%16!=0)tables()
        return out.finish()
    }
    private val scratch=ByteArrayOutputStream(1 shl 18)
    private fun pes(raw:ByteArray,f:Frame):ByteArray{
        val body=scratch.apply{reset()};val t=f.track
        if(t.nal>0)pictures(raw,f,body) else{
            if(t.codec==AAC)adts(t,f.to-f.from+t.prefix.size,body)
            body.write(t.prefix);body.write(raw,f.from,f.to-f.from)
        }
        val both=t===video && f.dts!=f.pts;val head=ByteArray(if(both)19 else 14);val length=body.size()+head.size-6
        head[2]=1;head[3]=t.stream.toByte();if(t!==video && length<65536){head[4]=(length shr 8).toByte();head[5]=length.toByte()}
        head[6]=0x84.toByte();head[7]=if(both)0xC0.toByte() else 0x80.toByte();head[8]=(head.size-9).toByte()
        clock(head,9,if(both)3 else 2,f.pts+START);if(both)clock(head,14,1,f.dts+START)
        return ByteArray(head.size+body.size()).also{head.copyInto(it);body.toByteArray().copyInto(it,head.size)}
    }
    private fun clock(b:ByteArray,i:Int,mark:Int,v:Long){
        b[i]=((mark shl 4) or ((v shr 29).toInt() and 14) or 1).toByte();b[i+1]=(v shr 22).toByte();b[i+2]=((v shr 14).toInt() or 1).toByte();b[i+3]=(v shr 7).toByte();b[i+4]=((v shl 1).toInt() or 1).toByte()
    }
    /** MKV writes a length before each piece of a picture, TS a start code. */
    private fun pictures(raw:ByteArray,f:Frame,out:ByteArrayOutputStream){
        val t=f.track;val data=if(t.prefix.isEmpty())raw else t.prefix+raw.copyOfRange(f.from,f.to)
        var i=if(t.prefix.isEmpty())f.from else 0;val end=if(t.prefix.isEmpty())f.to else data.size
        val hevc=t.codec==HEVC;var first=true
        while(i+t.nal<=end){
            var n=0L;repeat(t.nal){n=(n shl 8) or (data[i++].toLong() and 255)}
            if(n<=0 || i+n>end)break
            val delimiter=if(hevc)(data[i].toInt() shr 1 and 63)==35 else (data[i].toInt() and 31)==9
            if(first){
                if(!delimiter)out.write(if(hevc)HEVC_DELIMITER else AVC_DELIMITER)
                else{out.write(CODE);out.write(data,i,n.toInt())}
                if(f.key)out.write(t.head)
                first=false;if(delimiter){i+=n.toInt();continue}
            }
            out.write(CODE);out.write(data,i,n.toInt());i+=n.toInt()
        }
    }
    private fun adts(t:MkvTrack,length:Int,out:ByteArrayOutputStream){
        val n=length+7;val (profile,rate,channels)=t.head.map(Byte::toInt)
        out.write(byteArrayOf(0xFF.toByte(),0xF1.toByte(),(profile shl 6 or (rate shl 2) or (channels shr 2)).toByte(),((channels and 3 shl 6) or (n shr 11)).toByte(),(n shr 3).toByte(),((n and 7 shl 5) or 31).toByte(),0xFC.toByte()))
    }

    private fun frames(b:ByteArray):List<Frame>{
        val tracks=(audio+video).associateBy{it.number};val found=ArrayList<Frame>();var i=0;var clusterTime=0L
        fun block(from:Int,to:Int,group:Boolean,key:Boolean){
            val (number,n)=Mkv.vint(b,from,false) ?: return;val t=tracks[number] ?: return
            var p=from+n+3;if(p>to)return
            val time=clusterTime+((b[p-3].toInt() shl 8) or (b[p-2].toInt() and 255));val flags=b[p-1].toInt() and 255
            val sizes=ArrayList<Int>();val lacing=flags shr 1 and 3
            if(lacing!=0){
                if(p>=to)return
                val count=(b[p++].toInt() and 255)+1
                when(lacing){
                    1->repeat(count-1){var s=0;do{if(p>=to)return;val v=b[p++].toInt() and 255;s+=v}while(v==255);sizes+=s}
                    3->{var s=0L;repeat(count-1){k->val (v,w)=Mkv.vint(b,p,false) ?: return;p+=w;s=if(k==0)v else s+v-((1L shl (7*w-1))-1);if(s !in 0..(to-from))return;sizes+=s.toInt()}}
                    else->repeat(count-1){sizes+=(to-p)/count}
                }
            }
            sizes+=to-p-sizes.sum();if(sizes.any{it<0})return
            sizes.forEachIndexed{k,s->if(s>0)found+=Frame(t,(time*scale+k*t.frame)*9/100_000,p,p+s,if(group)key else flags and 128!=0);p+=s}
        }
        while(i<b.size){
            val e=Mkv.element(b,i) ?: break
            when(e.id){
                Mkv.CLUSTER->i=e.from
                0xE7L->{clusterTime=Mkv.number(b,e);i=e.end(b)}
                0xA3L->{if(e.to<=b.size)block(e.from,e.end(b),false,false);i=e.end(b)}
                0xA0L->{
                    if(e.to<=b.size){
                        val c=Mkv.children(b,e.from,e.end(b));c.firstOrNull{it.id==0xA1L}?.let{block(it.from,it.end(b),true,c.none{x->x.id==0xFBL})}
                    };i=e.end(b)
                }
                else->i=e.end(b)
            }
        }
        return found
    }

    private val map:ByteArray=ByteArrayOutputStream().apply{
        write(byteArrayOf(0,1,0xC1.toByte(),0,0,(0xE0 or (video.pid shr 8)).toByte(),video.pid.toByte(),0xF0.toByte(),0))
        for(t in listOf(video)+audio){
            val kind=when(t.codec){AVC->0x1B;HEVC->0x24;MPEG2->2;AAC->0x0F;AC3->0x81;EAC3->0x87;else->3}
            val name=when(t.codec){HEVC->"HEVC";AC3->"AC-3";EAC3->"EAC3";else->""}
            val more=(if(name.isEmpty())ByteArray(0) else byteArrayOf(5,4)+name.toByteArray())+(if(t===video || t.language.length!=3)ByteArray(0) else byteArrayOf(10,4)+t.language.toByteArray()+0)
            write(byteArrayOf(kind.toByte(),(0xE0 or (t.pid shr 8)).toByte(),t.pid.toByte(),0xF0.toByte(),more.size.toByte())+more)
        }
    }.toByteArray().let{section(2,it)}

    /** Fixed-size output of 188-byte packets. */
    private class Packets(size:Int){
        private val b=ByteArray(size);var at=0;private val counts=HashMap<Int,Int>()
        private fun head(pid:Int,start:Boolean,extra:Boolean,count:Int){
            b[at]=0x47;b[at+1]=((if(start)0x40 else 0) or (pid shr 8)).toByte();b[at+2]=pid.toByte();b[at+3]=((if(extra)0x30 else 0x10) or (count and 15)).toByte()
        }
        fun section(pid:Int,body:ByteArray,count:Int){
            if(at+PACKET>b.size)return
            head(pid,true,false,count);b[at+4]=0;body.copyInto(b,at+5);b.fill(-1,at+5+body.size,at+PACKET);at+=PACKET
        }
        fun stream(pid:Int,body:ByteArray,clock:Long,random:Boolean,last:Boolean){
            val least=if(clock>=0)8 else 0;var count=counts[pid] ?: 0
            var packets=(body.size+least+183)/184;if(last)packets+=(16-(count+packets)%16)%16
            // Cannot happen with the room that a part gets; a missing picture is better than a broken file.
            if(at+(packets+RESERVE)*PACKET>b.size && !last || at+packets*PACKET>b.size)return
            var from=0
            for(k in 0 until packets){
                val first=k==0;val n=minOf(184-if(first)least else 0,body.size-from-(packets-1-k));val extra=184-n
                head(pid,first,extra>0,count++)
                var p=at+4
                if(extra>0){
                    b[p++]=(extra-1).toByte()
                    if(extra>1){
                        b[p++]=((if(first && random)0x40 else 0) or (if(first && clock>=0)0x10 else 0)).toByte()
                        if(first && clock>=0){b[p++]=(clock shr 25).toByte();b[p++]=(clock shr 17).toByte();b[p++]=(clock shr 9).toByte();b[p++]=(clock shr 1).toByte();b[p++]=((clock and 1 shl 7).toInt() or 0x7E).toByte();b[p++]=0}
                        b.fill(-1,p,at+4+extra);p=at+4+extra
                    }
                }
                System.arraycopy(body,from,b,p,n);from+=n;at+=PACKET
            }
            counts[pid]=count
        }
        fun finish():ByteArray{while(at+PACKET<=b.size){head(0x1FFF,false,false,0);b.fill(-1,at+4,at+PACKET);at+=PACKET};return b}
    }

    internal companion object{
        private const val AVC="V_MPEG4/ISO/AVC";private const val HEVC="V_MPEGH/ISO/HEVC";private const val MPEG2="V_MPEG2"
        private const val AAC="A_AAC";private const val AC3="A_AC3";private const val EAC3="A_EAC3"
        private const val PACKET=188;private const val TABLE=0x1000;private const val TABLE_EVERY=1_000_000
        /** Room kept free for the last packets of every track and the tables. */
        private const val RESERVE=400
        private const val START=180_000L;private const val LEAD=63_000L
        private const val LEAST=1_500_000L;private const val MOST=64_000_000L
        private val CODE=byteArrayOf(0,0,0,1);private val AVC_DELIMITER=byteArrayOf(0,0,0,1,9,0xF0.toByte());private val HEVC_DELIMITER=byteArrayOf(0,0,0,1,0x46,1,0x50)
        private val PAT=section(0,byteArrayOf(0,1,0xC1.toByte(),0,0,0,1,(0xE0 or (TABLE shr 8)).toByte(),TABLE.toByte()))
        private val RATES=listOf(96000,88200,64000,48000,44100,32000,24000,22050,16000,12000,11025,8000,7350)

        private fun section(table:Int,body:ByteArray):ByteArray{
            val n=body.size+4;val b=byteArrayOf(table.toByte(),(0xB0 or (n shr 8)).toByte(),n.toByte())+body
            var crc=-1;for(v in b){crc=crc xor (v.toInt() shl 24);repeat(8){crc=if(crc<0)(crc shl 1) xor 0x04C11DB7 else crc shl 1}}
            return b+byteArrayOf((crc shr 24).toByte(),(crc shr 16).toByte(),(crc shr 8).toByte(),crc.toByte())
        }

        /** Reads the description and the index of the film. [language] comes first, because a TV often starts with the first sound; a chosen [sound] goes alone. */
        fun open(source:KeptFile,language:String="",sound:Long=0):MkvToTs{
            val film=MkvFile.open(source);val tracks=film.tracks
            if(film.index.isEmpty())throw NotRepackable("no index")
            val video=tracks.firstOrNull{it.type==1 && it.default && it.readable} ?: tracks.firstOrNull{it.type==1} ?: throw NotRepackable("no picture")
            if(!prepare(video))throw NotRepackable("picture ${video.codec}")
            val audio=tracks.filter{it.type==2}.let{all->
                val usable=all.filter(::prepare);if(all.isNotEmpty() && usable.isEmpty())throw NotRepackable("sound ${all.first().codec}")
                usable.filter{it.number==sound}.ifEmpty{usable}.sortedWith(compareBy({language.isEmpty() || baseLanguage(it.language)!=baseLanguage(language)},{!it.default})).take(8)
            }
            video.pid=0x100;video.stream=0xE0;audio.forEachIndexed{i,t->t.pid=0x101+i;t.stream=if(t.codec==AC3 || t.codec==EAC3)0xBD else 0xC0+i}
            return MkvToTs(source,video,audio,film.scale,film.duration,film.run{parts(index,video,audio,base,cluster,end,scale,duration)}).also{it.read(0,ByteArray(1),1)}
        }
        private fun parts(index:ByteArray,video:MkvTrack,audio:List<MkvTrack>,base:Long,cluster:Long,end:Long,scale:Long,duration:Long):List<Part>{
            val cues=Mkv.children(index,0,index.size).filter{it.id==0xBBL}.mapNotNull{p->
                val f=Mkv.children(index,p.from,p.end(index));val time=f.firstOrNull{it.id==0xB3L}?.let{Mkv.number(index,it)*scale/1_000_000} ?: return@mapNotNull null
                f.filter{it.id==0xB7L}.map{Mkv.children(index,it.from,it.end(index))}.firstOrNull{c->c.any{it.id==0xF7L && Mkv.number(index,it)==video.number}}?.firstOrNull{it.id==0xF1L}?.let{base+Mkv.number(index,it) to time}
            }.filter{it.first in cluster until end}.sortedBy{it.first}.distinctBy{it.first}
            val starts=ArrayList<Pair<Long,Long>>().apply{add(cluster to 0L);cues.forEach{if(it.first-last().first>=LEAST)add(it)}}
            val pictures=(if(video.frame>0)1e9/video.frame else 60.0).coerceIn(30.0,120.0)*1.1;var at=0L
            return starts.mapIndexed{i,(from,time)->
                val to=starts.getOrNull(i+1)?.first ?: end;if(to-from>MOST)throw NotRepackable("index too coarse")
                val seconds=((starts.getOrNull(i+1)?.second ?: maxOf(duration,time+20_000))-time).coerceAtLeast(0)/1000.0+1
                val room=((to-from)*1.03+seconds*(pictures*420+audio.size*24_000)+(RESERVE+40)*PACKET).toLong()/PACKET*PACKET
                Part(from,to,time,at,room.toInt()).also{at+=room}
            }
        }
        fun fits(t:MkvTrack)=prepare(t)
        /** What TS needs besides the frames themselves. False: this kind of track has no usual place in TS on a TV. */
        private fun prepare(t:MkvTrack):Boolean{
            if(!t.readable)return false
            val p=t.private;val head=ByteArrayOutputStream()
            fun u(i:Int)=p[i].toInt() and 255
            fun take(at:Int):Int{val n=(u(at) shl 8) or u(at+1);head.write(CODE);head.write(p,at+2,n);return at+2+n}
            return try{when(t.codec){
                AVC->{t.nal=(u(4) and 3)+1;var i=6;repeat(u(5) and 31){i=take(i)};val n=u(i++);repeat(n){i=take(i)};t.head=head.toByteArray();true}
                HEVC->{t.nal=(u(21) and 3)+1;var i=23;repeat(u(22)){val n=(u(i+1) shl 8) or u(i+2);i+=3;repeat(n){i=take(i)}};t.head=head.toByteArray();true}
                AAC->aac(t);AC3,EAC3,MPEG2,"A_MPEG/L3","A_MPEG/L2"->true;else->false
            }}catch(_:IndexOutOfBoundsException){false}
        }
        private fun aac(t:MkvTrack):Boolean{
            var bit=0;fun take(n:Int):Int{var v=0;repeat(n){v=(v shl 1) or (t.private[bit shr 3].toInt() shr (7-(bit and 7)) and 1);bit++};return v}
            fun rate()=take(4).let{if(it==15)RATES.indexOf(take(24)) else it}
            var kind=2;val rate:Int;var channels=t.channels
            if(t.private.isEmpty()){rate=RATES.indexOf(t.rate)}else{
                kind=take(5);rate=rate();channels=take(4)
                // The extra high tones of HE-AAC stay inside the frames; a decoder finds them by itself.
                if(kind==5 || kind==29){rate();kind=take(5)}
            }
            if(kind !in 1..4 || rate !in RATES.indices || channels !in 1..7)return false
            t.head=byteArrayOf((kind-1).toByte(),rate.toByte(),channels.toByte());return true
        }
    }
}

/** A stream of the provider, read like a file. One connection: another place in the film ends the former one. */
internal class ProviderFile(private val url:String,allowHttp:Boolean):KeptFile{
    private val http=playbackHttpClient(allowHttp){connectTimeout(15,TimeUnit.SECONDS);readTimeout(30,TimeUnit.SECONDS)}
    @Volatile private var call:Call?=null;@Volatile private var closed=false
    private var response:Response?=null;private var input:InputStream?=null;private var place=0L
    override val size:Long
    init{size=try{go(0)}catch(e:IOException){close();throw e}}
    /** Starts reading at [at] and tells how long the whole film is. */
    private fun go(at:Long):Long{
        call?.cancel();response?.close();input=null
        if(closed)throw IOException("Closed")
        val next=http.newCall(Request.Builder().url(url).header("User-Agent",PROVIDER_USER_AGENT).header("Accept-Encoding","identity").header("Range","bytes=$at-").build());call=next
        if(closed)next.cancel()
        val r=next.execute();response=r
        val total=r.header("Content-Range")?.let(range::matchEntire)?.destructured?.let{(from,all)->all.toLong().takeIf{from.toLong()==at}}
        // Without parts a TV cannot jump, and the index at the end stays out of reach.
        if(r.code!=206 || total==null){r.close();throw if(r.isSuccessful)NotRepackable("no parts") else IOException("Provider ${r.code}")}
        input=r.body!!.byteStream();place=at;return total
    }
    @Synchronized override fun read(at:Long,into:ByteArray,length:Int):Int{
        if(at>=size)return -1
        repeat(3){turn->
            try{
                if(input==null || at<place || at-place>NEAR)go(at)
                val from=input!!
                while(place<at){val n=from.read(into,0,minOf(into.size.toLong(),at-place).toInt());if(n<0)throw IOException("Ended early");place+=n}
                val n=from.read(into,0,minOf(length.toLong(),size-at).toInt());if(n<0)throw IOException("Ended early")
                place+=n;return n
            }catch(e:IOException){input=null;if(closed || turn==2 || e is NotRepackable)throw e;Thread.sleep(1_000L*(turn+1))}
        }
        return -1
    }
    override fun close(){closed=true;call?.cancel()}
    private companion object{const val NEAR=512*1024L;val range=Regex("bytes (\\d{1,18})-\\d{1,18}/(\\d{1,18})")}
}
