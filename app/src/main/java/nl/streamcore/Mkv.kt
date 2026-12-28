package nl.streamcore

import java.io.IOException
import java.util.zip.Inflater

/** One picture, sound or text in an MKV. */
internal class MkvTrack(val number:Long,val type:Int,val codec:String,val private:ByteArray,val frame:Long,val language:String,val default:Boolean,val prefix:ByteArray,val readable:Boolean,val rate:Int,val channels:Int,
    val name:String="",val forced:Boolean=false,val hearing:Boolean=false,
    /** The frames are squeezed with zlib; only text is unpacked. */
    val squeezed:Boolean=false){
    var pid=0;var stream=0;var head=ByteArray(0);var nal=0
}

/** Reads [length] bytes, or fails. */
internal fun KeptFile.exactly(at:Long,length:Int):ByteArray{
    val b=ByteArray(length);val part=ByteArray(minOf(length,256*1024));var n=0
    while(n<length){val k=read(at+n,part,minOf(part.size,length-n));if(k<=0)throw IOException("Title ended early");part.copyInto(b,n,0,k);n+=k}
    return b
}

/** The parts of the MKV format (EBML) that are needed to find tracks, places and frames. */
internal object Mkv{
    const val CLUSTER=0x1F43B675L;const val INFO=0x1549A966L;const val TRACKS=0x1654AE6BL;const val CUES=0x1C53BB6BL;const val SEEK=0x114D9B74L
    class Element(val id:Long,val from:Int,val to:Long){fun end(b:ByteArray)=minOf(to,b.size.toLong()).toInt()}
    fun vint(b:ByteArray,at:Int,id:Boolean):Pair<Long,Int>?{
        if(at !in b.indices)return null
        val first=b[at].toInt() and 255;if(first==0)return null
        val n=Integer.numberOfLeadingZeros(first)-23;if(at+n>b.size || id && n>4)return null
        var v=(if(id)first else first and (0xFF shr n)).toLong();for(i in 1 until n)v=(v shl 8) or (b[at+i].toLong() and 255)
        return v to n
    }
    /** An unknown length, as live recorders write it, runs to the end of what is there. */
    fun element(b:ByteArray,at:Int):Element?{
        val (id,n)=vint(b,at,true) ?: return null;val (size,k)=vint(b,at+n,false) ?: return null
        return Element(id,at+n+k,if(size==(1L shl 7*k)-1)Long.MAX_VALUE else at+n+k+size)
    }
    fun children(b:ByteArray,from:Int,to:Int):List<Element>{val r=ArrayList<Element>();var i=from;while(i<to && r.size<200_000){val e=element(b,i) ?: break;if(e.to>to)break;r+=e;i=e.to.toInt()};return r}
    fun number(b:ByteArray,e:Element):Long{var v=0L;for(i in e.from until e.end(b))v=(v shl 8) or (b[i].toLong() and 255);return v}
    fun decimal(b:ByteArray,e:Element)=when(e.to-e.from){4L->Float.fromBits(number(b,e).toInt()).toDouble();8L->Double.fromBits(number(b,e));else->0.0}
    fun bytes(b:ByteArray,e:Element)=b.copyOfRange(e.from,e.end(b))
    fun text(b:ByteArray,e:Element)=String(bytes(b,e),Charsets.UTF_8).trimEnd('\u0000')
    fun track(b:ByteArray,e:Element):MkvTrack?{
        val f=children(b,e.from,e.end(b))
        fun find(id:Long)=f.firstOrNull{it.id==id}
        fun value(id:Long,other:Long)=find(id)?.let{number(b,it)} ?: other
        var prefix=ByteArray(0);var readable=value(0xB9,1)!=0L;var squeezed=false
        find(0x6D80)?.let{c->children(b,c.from,c.end(b)).filter{it.id==0x6240L}.forEach{one->
            val press=children(b,one.from,one.end(b)).firstOrNull{it.id==0x5034L}?.let{children(b,it.from,it.end(b))}
            // Only the kind that leaves out a fixed beginning; anything else is locked or squeezed.
            val way=press?.firstOrNull{it.id==0x4254L}?.let{number(b,it)} ?: 0
            if(press!=null && way==0L)squeezed=true
            if(press!=null && press.firstOrNull{it.id==0x4254L}?.let{number(b,it)}==3L)press.firstOrNull{it.id==0x4255L}?.let{prefix=bytes(b,it)} else readable=false
        }}
        val sound=find(0xE1)?.let{children(b,it.from,it.end(b))}.orEmpty()
        val language=(find(0x22B59DL) ?: find(0x22B59CL))?.let{text(b,it)} ?: "eng"
        return MkvTrack(value(0xD7,0),value(0x83,0).toInt(),find(0x86)?.let{String(bytes(b,it),Charsets.ISO_8859_1).trimEnd('\u0000')} ?: return null,find(0x63A2)?.let{bytes(b,it)} ?: ByteArray(0),
            value(0x23E383,0),threeLetters(language),value(0x88,1)!=0L,prefix,readable,sound.firstOrNull{it.id==0xB5L}?.let{decimal(b,it).toInt()} ?: 8000,sound.firstOrNull{it.id==0x9FL}?.let{number(b,it).toInt()} ?: 1,
            find(0x536E)?.let{text(b,it)}.orEmpty().filterNot(Char::isISOControl).take(60),value(0x55AA,0)!=0L,value(0x55AB,0)!=0L,squeezed)
            .let{t->if(t.codec.startsWith("A_AAC"))MkvTrack(t.number,t.type,"A_AAC",t.private,t.frame,t.language,t.default,t.prefix,t.readable,t.rate,t.channels,t.name,t.forced,t.hearing,t.squeezed) else t}
    }
    private fun threeLetters(tag:String)=if(tag.length==3)tag.lowercase(java.util.Locale.ROOT) else runCatching{java.util.Locale.forLanguageTag(tag).isO3Language}.getOrNull()?.takeIf{it.length==3} ?: "und"
}

/** What an MKV says about itself. The file stays the caller's. */
internal class MkvFile private constructor(private val source:KeptFile,val tracks:List<MkvTrack>,val index:ByteArray,val base:Long,val cluster:Long,val end:Long,val scale:Long,val duration:Long){
    val sounds get()=tracks.filter{it.type==2}
    /** Text only: subtitles that are stored as pictures cannot be sent as text. */
    val texts get()=tracks.filter{it.type==17 && it.codec in TEXT && (it.readable || it.squeezed)}
    val pictureTexts get()=tracks.any{it.type==17 && it.codec !in TEXT}

    /**
     * All lines of one subtitle track. Most files say in their index where each line stands, so little is read.
     * Without that the whole film goes by. [progress] may stop it by throwing.
     */
    fun subtitles(track:MkvTrack,progress:(Float)->Unit={}):List<SubtitleCue>{
        val lines=ArrayList<Line>();val places=places(track)
        if(places.isEmpty())walk(cluster,end,track,lines){progress(((it-cluster).toDouble()/(end-cluster)).toFloat())}
        else{
            var n=0
            // Some indexes only name the part of the film; that part is then searched.
            for((from,inside) in places.groupBy({it.first},{it.second})){
                progress(n.toFloat()/places.size);n+=inside.size
                val head=Mkv.element(source.exactly(from,minOf(16L,end-from).toInt()),0)?.takeIf{it.id==Mkv.CLUSTER} ?: throw IOException("Index")
                if(inside.any{it<0})walk(from,if(head.to==Long.MAX_VALUE)end else minOf(end,from+head.to),track,lines,true){}
                else{
                    val time=time(from+head.from)
                    for(at in inside.distinct())walk(from+head.from+at,end,track,lines,true,time,1){}
                }
            }
        }
        val sorted=lines.distinctBy{it.start to it.text}.sortedBy{it.start}
        return sorted.mapIndexedNotNull{i,l->
            // A line without an end stays until the next one, but never long.
            val stop=if(l.length>0)l.start+l.length else minOf(l.start+5_000,sorted.getOrNull(i+1)?.start ?: Long.MAX_VALUE)
            SubtitleFile.clean(if(track.codec in ASS)ass(l.text) else l.text).takeIf{it.isNotEmpty() && stop>l.start}?.let{SubtitleCue(l.start,stop,it)}
        }.take(SubtitleFile.MAX_CUES)
    }
    private class Line(val start:Long,val length:Long,val text:String)
    /** Cluster and place inside it; -1 when the index does not tell. */
    private fun places(track:MkvTrack)=Mkv.children(index,0,index.size).filter{it.id==0xBBL}.flatMap{p->
        Mkv.children(index,p.from,p.end(index)).filter{it.id==0xB7L}.map{Mkv.children(index,it.from,it.end(index))}.filter{c->c.any{it.id==0xF7L && Mkv.number(index,it)==track.number}}.mapNotNull{c->
            fun value(id:Long)=c.firstOrNull{it.id==id}?.let{Mkv.number(index,it)}
            value(0xF1)?.let{base+it}?.takeIf{it in cluster until end-16}?.let{it to (value(0xF0) ?: -1)}
        }
    }
    private fun time(at:Long):Long{
        var place=at
        repeat(4){val h=source.exactly(place,minOf(32L,end-place).toInt());val e=Mkv.element(h,0) ?: return 0;if(e.id==0xE7L)return Mkv.number(h,e);place+=e.to}
        return 0
    }
    /** Goes from block to block and only keeps those of [track]; pictures are stepped over. */
    private fun walk(from:Long,to:Long,track:MkvTrack,lines:MutableList<Line>,small:Boolean=false,start:Long=0,most:Int=Int.MAX_VALUE,progress:(Long)->Unit){
        var time=start;var at=from;var seen=0;var window=ByteArray(0);var place=0L
        fun need(length:Int):Int?{
            if(at>=place && at+length<=place+window.size)return (at-place).toInt()
            if(at+2>to)return null
            window=source.exactly(at,minOf(maxOf(length,if(small)4_096 else 256*1024).toLong(),end-at).toInt());place=at;progress(at);return 0
        }
        while(at<to && seen<most){
            val i=need(minOf(16L,end-at).toInt()) ?: return;val e=Mkv.element(window,i) ?: return
            val head=e.from-i
            if(e.id==Mkv.CLUSTER){at+=head;continue}
            val length=if(e.to==Long.MAX_VALUE)return else e.to-e.from
            if((e.id==0xE7L || e.id==0xA0L || e.id==0xA3L) && length<=MOST && at+head+length<=end){
                val j=need(head+length.toInt()) ?: return;val body=window.copyOfRange(j+head,j+head+length.toInt())
                if(e.id==0xE7L)time=body.fold(0L){n,b->(n shl 8) or (b.toLong() and 255)} else line(body,e.id==0xA0L,track,time)?.let(lines::add)
            }
            if(e.id==0xA0L || e.id==0xA3L)seen++
            at+=head+length
        }
    }
    private fun line(b:ByteArray,group:Boolean,track:MkvTrack,time:Long):Line?{
        val parts=if(group)Mkv.children(b,0,b.size) else emptyList()
        val (from,to)=if(group)parts.firstOrNull{it.id==0xA1L}?.let{it.from to it.end(b)} ?: return null else 0 to b.size
        val (number,n)=Mkv.vint(b,from,false) ?: return null
        if(number!=track.number || from+n+3>to || b[from+n+2].toInt() and 6!=0)return null
        val start=time+((b[from+n].toInt() shl 8) or (b[from+n+1].toInt() and 255))
        val raw=b.copyOfRange(from+n+3,to);val data=if(track.squeezed)unpack(raw) ?: return null else track.prefix+raw
        return Line((start*scale/1_000_000).coerceAtLeast(0),(parts.firstOrNull{it.id==0x9BL}?.let{Mkv.number(b,it)} ?: 0)*scale/1_000_000,String(data,Charsets.UTF_8).trimEnd('\u0000'))
    }
    private fun unpack(b:ByteArray):ByteArray?{
        val out=ByteArray(MOST);val z=Inflater()
        return try{z.setInput(b);val n=z.inflate(out);out.copyOf(n)}catch(_:java.util.zip.DataFormatException){null}finally{z.end()}
    }
    /** Order, layer, style, name, three margins and effect come before the text itself. */
    private fun ass(line:String)=line.split(',',limit=9).getOrNull(8).orEmpty().let{if(drawing.containsMatchIn(it))"" else it.replace("\\N","\n").replace("\\n","\n").replace("\\h"," ")}

    companion object{
        private const val MOST=64*1024
        private val ASS=setOf("S_TEXT/ASS","S_TEXT/SSA","S_ASS","S_SSA");private val TEXT=ASS+setOf("S_TEXT/UTF8","S_TEXT/ASCII","S_TEXT/WEBVTT")
        private val drawing=Regex("\\{[^}]*\\\\p[1-9]")
        fun open(source:KeptFile):MkvFile=Mkv.run{
            val head=source.exactly(0,minOf(source.size,512L*1024).toInt())
            val first=element(head,0)?.takeIf{it.id==0x1A45DFA3L && it.to<head.size} ?: throw NotRepackable("no MKV")
            val segment=element(head,first.to.toInt())?.takeIf{it.id==0x18538067L} ?: throw NotRepackable("no segment")
            val base=segment.from.toLong();val end=minOf(segment.to,source.size)
            val found=HashMap<Long,ByteArray>();val places=HashMap<Long,Long>();var at=base;var cluster=-1L
            fun header(at:Long)=if(at+16<=head.size)head.copyOfRange(at.toInt(),at.toInt()+16) else source.exactly(at,minOf(16L,end-at).toInt())
            fun load(at:Long,id:Long):Boolean{
                val h=header(at);val e=element(h,0)?.takeIf{it.id==id && it.to<=64L*1024*1024 && at+it.to<=end} ?: return false
                found[id]=if(at+e.to<=head.size)head.copyOfRange((at+e.from).toInt(),(at+e.to).toInt()) else source.exactly(at+e.from,(e.to-e.from).toInt());return true
            }
            while(at+2<end){
                val e=element(header(at),0) ?: break
                if(e.id==CLUSTER){cluster=at;break}
                if(e.id==INFO || e.id==TRACKS || e.id==CUES)load(at,e.id)
                if(e.id==SEEK && load(at,SEEK))found.remove(SEEK)!!.let{s->children(s,0,s.size).filter{it.id==0x4DBBL}.forEach{x->
                    val f=children(s,x.from,x.end(s));val id=f.firstOrNull{it.id==0x53ABL};val place=f.firstOrNull{it.id==0x53ACL}
                    if(id!=null && place!=null)places[number(s,id)]=base+number(s,place)
                }}
                if(e.to==Long.MAX_VALUE)break
                at+=e.to
            }
            for(id in listOf(INFO,TRACKS,CUES))if(id !in found)places[id]?.takeIf{it in base until end-16}?.let{load(it,id)}
            val info=found[INFO] ?: throw NotRepackable("no info");val table=found[TRACKS] ?: throw NotRepackable("no tracks");val index=found[CUES] ?: ByteArray(0)
            if(cluster<0)throw NotRepackable("no content")
            val about=children(info,0,info.size);val scale=about.firstOrNull{it.id==0x2AD7B1L}?.let{number(info,it)}?.takeIf{it>0} ?: 1_000_000
            val duration=about.firstOrNull{it.id==0x4489L}?.let{(decimal(info,it)*scale/1e6).toLong()}?.takeIf{it>0} ?: 0
            val tracks=children(table,0,table.size).filter{it.id==0xAEL}.mapNotNull{track(table,it)}
            MkvFile(source,tracks,index,base,cluster,end,scale,duration)
        }
    }
}
/** The subtitles for someone who wants [languages], best first. Sound in one of those needs none, except for foreign parts. */
internal fun wishedText(texts:List<MkvTrack>,languages:List<String>,sound:String):MkvTrack?{
    val wanted=languages.filter{it.isNotEmpty()}.map(::baseLanguage)
    fun of(language:String)=texts.filter{baseLanguage(it.language)==language}
    if(baseLanguage(sound) in wanted)return of(baseLanguage(sound)).firstOrNull{it.forced}
    return wanted.firstNotNullOfOrNull{l->of(l).filter{!it.forced}.minWithOrNull(compareBy({it.hearing},{!it.default}))}
}
