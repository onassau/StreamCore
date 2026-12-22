package nl.streamcore

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.*
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

internal data class MkvHeader(val tracks:StreamTrackSnapshot?,val seekTracks:Long?=null)
private data class EbmlElement(val id:Long,val from:Int,val end:Long,val unknown:Boolean)
private fun vint(bytes:ByteArray,at:Int,id:Boolean):Pair<Long,Int>?{
    if(at !in bytes.indices)return null
    val first=bytes[at].toInt() and 255
    if(first==0)return null
    var mask=128;var length=1
    while(first and mask==0){mask=mask shr 1;length++}
    if((id && length>4) || at+length>bytes.size)return null
    var value=(if(id)first else first and (mask-1)).toLong()
    for(i in 1 until length)value=(value shl 8) or (bytes[at+i].toInt() and 255).toLong()
    return value to length
}
private fun element(bytes:ByteArray,at:Int):EbmlElement?{
    val (id,n)=vint(bytes,at,true) ?: return null
    val (size,k)=vint(bytes,at+n,false) ?: return null
    val pos=at+n+k
    return EbmlElement(id,pos,pos.toLong()+size,size==(1L shl (7*k))-1)
}
private fun children(bytes:ByteArray,from:Int,end:Int):List<EbmlElement>?{
    if(from<0 || end>bytes.size || from>end)return null
    val result=mutableListOf<EbmlElement>();var pos=from
    while(pos<end){
        val e=element(bytes,pos) ?: return null
        if(e.unknown || e.end>end || result.size>=4096)return null
        result+=e;pos=e.end.toInt()
    }
    return result
}
private fun unsigned(bytes:ByteArray,e:EbmlElement):Long?{
    if(e.end-e.from !in 1L..8L || e.end>bytes.size)return null
    var value=0L
    for(i in e.from until e.end.toInt()){if(value>Long.MAX_VALUE/256)return null;value=value*256+(bytes[i].toInt() and 255)}
    return value
}
private fun trackElement(bytes:ByteArray,e:EbmlElement,now:Long):StreamTrackSnapshot?{
    if(e.id!=0x1654AE6BL || e.unknown || e.end>bytes.size)return null
    val entries=children(bytes,e.from,e.end.toInt()) ?: return null
    val audio=mutableListOf<String>();val subs=mutableListOf<String>();var valid=0
    for(entry in entries.filter{it.id==0xAEL}){
        val fields=children(bytes,entry.from,entry.end.toInt()) ?: return null
        val type=fields.firstOrNull{it.id==0x83L}?.let{unsigned(bytes,it)} ?: return null
        val lang=fields.firstOrNull{it.id==0x22B59DL} ?: fields.firstOrNull{it.id==0x22B59CL}
        val language=lang?.takeIf{it.end-it.from in 1L..35L}?.let{normalizeTrackLanguageTag(bytes.copyOfRange(it.from,it.end.toInt()).toString(Charsets.UTF_8))} ?: "und"
        if(type==2L)audio+=language
        if(type==17L)subs+=language
        valid++
    }
    if(valid==0)return null
    return StreamTrackSnapshot(now,audio.distinct().take(32),subs.distinct().take(32))
}
internal fun parseMkvHeader(bytes:ByteArray,now:Long=System.currentTimeMillis(),seeked:Boolean=false):MkvHeader{
    val first=element(bytes,0) ?: return MkvHeader(null)
    if(seeked)return MkvHeader(trackElement(bytes,first,now))
    if(first.id!=0x1A45DFA3L || first.unknown || first.end>bytes.size)return MkvHeader(null)
    val segment=element(bytes,first.end.toInt()) ?: return MkvHeader(null)
    if(segment.id!=0x18538067L)return MkvHeader(null)
    val end=if(segment.unknown)bytes.size.toLong() else minOf(segment.end,bytes.size.toLong())
    var pos=segment.from;var seek:Long?=null
    while(pos<end){
        val e=element(bytes,pos) ?: break
        if(e.unknown || e.end>end)break
        if(e.id==0x1654AE6BL)return MkvHeader(trackElement(bytes,e,now))
        if(e.id==0x114D9B74L){
            children(bytes,e.from,e.end.toInt()).orEmpty().filter{it.id==0x4DBBL}.forEach{entry->
                val fields=children(bytes,entry.from,entry.end.toInt()).orEmpty()
                val target=fields.firstOrNull{it.id==0x53ABL}?.let{unsigned(bytes,it)}
                val offset=fields.firstOrNull{it.id==0x53ACL}?.let{unsigned(bytes,it)}
                if(target==0x1654AE6BL && offset!=null && offset in 0L..(Long.MAX_VALUE-segment.from))seek=segment.from+offset
            }
        }
        pos=e.end.toInt()
    }
    return MkvHeader(null,seek)
}

/** Only authorized finite MKV streams, no redirects and no full-file fallback. */
internal object MkvInspection{
    private val gate=Mutex()
    private val http=OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .connectTimeout(4,TimeUnit.SECONDS).readTimeout(5,TimeUnit.SECONDS).callTimeout(8,TimeUnit.SECONDS)
        .retryOnConnectionFailure(false).build()
    suspend fun inspect(media:Media,source:Source):StreamTrackSnapshot?=gate.withLock{
        if(media.kind!=MediaKind.MOVIE || media.hls || !playableDetailSource(media,source) || IdentityBackground.playing)return@withLock null
        val uri=validateUrl(media.url,source.allowHttp)
        if(!uri.path.orEmpty().endsWith(".mkv",true))return@withLock null
        withTimeoutOrNull(12_000){
            val first=range(media.url,0,262144) ?: return@withTimeoutOrNull null
            val header=parseMkvHeader(first)
            header.tracks?.let{return@withTimeoutOrNull it}
            val offset=header.seekTracks
            if(offset!=null && offset>=first.size && offset<=Long.MAX_VALUE-786432){
                val second=range(media.url,offset,786432) ?: return@withTimeoutOrNull null
                parseMkvHeader(second,seeked=true).tracks
            }else if(first.size==262144){
                val second=range(media.url,first.size.toLong(),786432) ?: return@withTimeoutOrNull null
                parseMkvHeader(first+second).tracks
            }else null
        }
    }
    private suspend fun range(url:String,start:Long,count:Int):ByteArray?=suspendCancellableCoroutine{continuation->
        val request=Request.Builder().url(url).header("Range","bytes=$start-${start+count-1}").header("Accept-Encoding","identity").build()
        val call=http.newCall(request)
        continuation.invokeOnCancellation{call.cancel()}
        call.enqueue(object:Callback{
            override fun onFailure(call:Call,e:IOException){if(continuation.isActive)continuation.resume(null)}
            override fun onResponse(call:Call,response:Response){
                val result=runCatching{response.use responseUse@{r->
                    val match=Regex("bytes ([0-9]+)-([0-9]+)/([0-9]+)").matchEntire(r.header("Content-Range").orEmpty()) ?: return@responseUse null
                    val from=match.groupValues[1].toLongOrNull() ?: return@responseUse null
                    val end=match.groupValues[2].toLongOrNull() ?: return@responseUse null
                    val total=match.groupValues[3].toLongOrNull() ?: return@responseUse null
                    if(r.code!=206 || from!=start || end<from || end-from>=count || total<=end || r.header("Content-Encoding")?.equals("identity",true)==false)return@responseUse null
                    val expected=(end-from+1).toInt()
                    val body=r.body ?: return@responseUse null
                    val data=ByteArray(expected)
                    body.byteStream().use{input->
                        var read=0
                        while(read<expected){val n=input.read(data,read,expected-read);if(n<=0)return@responseUse null;read+=n}
                    }
                    data
                }}.getOrNull()
                if(continuation.isActive)continuation.resume(result)
            }
        })
    }
}
