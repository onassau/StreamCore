package nl.streamcore

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.*
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

internal data class MkvHeader(val tracks:StreamTrackSnapshot?,val seekTracks:Long?=null,val requiredBytes:Int=0)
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
    if(seeked)return MkvHeader(trackElement(bytes,first,now),requiredBytes=first.end.coerceAtMost(bytes.size.toLong()).toInt())
    if(first.id!=0x1A45DFA3L || first.unknown || first.end>bytes.size)return MkvHeader(null)
    val segment=element(bytes,first.end.toInt()) ?: return MkvHeader(null)
    if(segment.id!=0x18538067L)return MkvHeader(null)
    val end=if(segment.unknown)bytes.size.toLong() else minOf(segment.end,bytes.size.toLong())
    var pos=segment.from;var seek:Long?=null
    while(pos<end){
        val e=element(bytes,pos) ?: break
        if(e.unknown || e.end>end)break
        if(e.id==0x1654AE6BL)return MkvHeader(trackElement(bytes,e,now),requiredBytes=e.end.toInt())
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

internal const val MKV_STEP_KIB=64
internal const val MKV_MAX_KIB=4096
internal const val MKV_INITIAL_KIB=1024
internal fun mkvP95(samples:List<Int>):Int{
    val sorted=samples.filter{it in 1..MKV_MAX_KIB*1024}.sorted()
    if(sorted.isEmpty())return MKV_INITIAL_KIB
    val p95=sorted[(sorted.size*95+99)/100-1]
    return (((p95+MKV_STEP_KIB*1024-1)/(MKV_STEP_KIB*1024))*MKV_STEP_KIB).coerceIn(MKV_STEP_KIB,MKV_MAX_KIB)
}
internal fun mkvEligible(media:Media,source:Source?):Boolean{
    if(source?.enabled!=true || source.id!=media.source || media.kind !in setOf(MediaKind.MOVIE,MediaKind.EPISODE) || media.hls)return false
    val uri=runCatching{validateUrl(media.url,source.allowHttp)}.getOrNull() ?: return false
    // IPTV endpoints can be extensionless or redirect to MKV. Reject explicit non-MKV containers.
    val extension=uri.path.orEmpty().substringAfterLast('/').substringAfterLast('.',"").lowercase()
    return extension !in setOf("m3u8","m3u","ts","mp4","avi","webm","mov","mpd","flv")
}
internal data class MkvProbeResult(val tracks:StreamTrackSnapshot?,val reason:String,val requiredBytes:Int=0)
internal data class MkvRead(val data:ByteArray,val header:MkvHeader,val reason:String)
internal fun readMkvPrefix(input:java.io.InputStream,limit:Int,initial:Int,seeked:Boolean=false,allowSeek:Boolean=false,prefix:ByteArray=byteArrayOf()):MkvRead{
    val data=java.io.ByteArrayOutputStream(minOf(limit,initial))
    data.write(prefix)
    val buffer=ByteArray(8192)
    var target=maxOf(prefix.size+1,minOf(initial,MKV_STEP_KIB*1024)).coerceIn(1,limit)
    var parsed=MkvHeader(null)
    var verified=prefix.size>=4
    while(data.size()<limit){
        val n=input.read(buffer,0,minOf(buffer.size,target-data.size()))
        if(n<0)break
        if(n==0)break
        data.write(buffer,0,n)
        if(!verified && data.size()>=4){
            val bytes=data.toByteArray()
            val expected=if(seeked)byteArrayOf(0x16,0x54,0xAE.toByte(),0x6B) else byteArrayOf(0x1A,0x45,0xDF.toByte(),0xA3.toByte())
            if(!bytes.copyOfRange(0,4).contentEquals(expected))return MkvRead(bytes,MkvHeader(null),tr("Geen MKV-container"))
            verified=true
        }
        if(data.size()>=target){
            val bytes=data.toByteArray()
            parsed=parseMkvHeader(bytes,seeked=seeked)
            if(parsed.tracks!=null)return MkvRead(bytes,parsed,tr("Trackmetadata opgeslagen"))
            if(allowSeek && parsed.seekTracks?.let{it>=data.size() && it< Long.MAX_VALUE-limit}==true)
                return MkvRead(bytes,parsed,tr("Trackheader op andere offset"))
        }
        if(data.size()==target)target=minOf(limit,if(target<initial)minOf(initial,maxOf(target+MKV_STEP_KIB*1024,target*2)) else maxOf(target+MKV_STEP_KIB*1024,target*2))
    }
    val bytes=data.toByteArray()
    parsed=parseMkvHeader(bytes,seeked=seeked)
    return MkvRead(bytes,parsed,if(parsed.tracks!=null)tr("Trackmetadata opgeslagen") else tr("Header onvolledig binnen limiet"))
}
internal fun mkvRangeLength(code:Int,contentRange:String?,start:Long,count:Int):Int?{
    if(code==200)return count.takeIf{start==0L}
    if(code!=206)return null
    val match=Regex("bytes ([0-9]+)-([0-9]+)/([*]|[0-9]+)",RegexOption.IGNORE_CASE).matchEntire(contentRange.orEmpty()) ?: return null
    val from=match.groupValues[1].toLongOrNull() ?: return null
    val end=match.groupValues[2].toLongOrNull() ?: return null
    val total=match.groupValues[3].toLongOrNull()
    if(from!=start || end<from || end-from>=count || (total!=null && total<=end))return null
    return (end-from+1).toInt()
}

/** One bounded provider connection at a time; redirects use the configured source policy, not forwarded credentials. */
internal object MkvInspection{
    private val gate=Mutex()
    private val http=OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .connectTimeout(5,TimeUnit.SECONDS).readTimeout(7,TimeUnit.SECONDS).callTimeout(15,TimeUnit.SECONDS)
        .retryOnConnectionFailure(false).withDemoProvider().build()
    suspend fun inspect(media:Media,source:Source,manualKiB:Int,learnedKiB:Int):MkvProbeResult=gate.withLock{
        if(!mkvEligible(media,source) || IdentityBackground.playing || DemoVideo.missing(source))return@withLock MkvProbeResult(null,tr("Stream niet geschikt"))
        val budget=(if(manualKiB>0)manualKiB else MKV_MAX_KIB).coerceIn(MKV_STEP_KIB,MKV_MAX_KIB)*1024
        val initial=(if(manualKiB>0)manualKiB else learnedKiB).coerceIn(MKV_STEP_KIB,MKV_MAX_KIB)*1024
        // The provider counts this as somebody who is watching.
        OwnConnections.used(source.id)
        try{withTimeoutOrNull(20_000L){
            val first=range(media.url,source,0,budget,initial,false)
            val read=first.read ?: return@withTimeoutOrNull MkvProbeResult(null,first.reason)
            read.header.tracks?.let{return@withTimeoutOrNull MkvProbeResult(it,read.reason,read.header.requiredBytes)}
            val offset=read.header.seekTracks
            val remaining=budget-read.data.size
            if(first.partial && offset!=null && offset>=read.data.size && remaining>0 && offset<=Long.MAX_VALUE-remaining){
                val second=range(media.url,source,offset,remaining,minOf(initial,remaining),true)
                val header=second.read?.header
                if(header?.tracks!=null)return@withTimeoutOrNull MkvProbeResult(header.tracks,tr("Trackmetadata opgeslagen"),read.data.size+header.requiredBytes)
                return@withTimeoutOrNull MkvProbeResult(null,second.read?.reason ?: second.reason)
            }
            if(first.partial && remaining>0 && read.data.isNotEmpty() && read.reason!=tr("Geen MKV-container")){
                val second=range(media.url,source,read.data.size.toLong(),remaining,initial,false,read.data)
                val header=second.read?.header
                if(header?.tracks!=null)return@withTimeoutOrNull MkvProbeResult(header.tracks,tr("Trackmetadata opgeslagen"),header.requiredBytes)
                return@withTimeoutOrNull MkvProbeResult(null,second.read?.reason ?: second.reason)
            }
            MkvProbeResult(null,read.reason)
        } ?: MkvProbeResult(null,tr("MKV-header timeout"))}finally{OwnConnections.used(source.id)}
    }
    private data class ResponseRead(val read:MkvRead?,val reason:String,val partial:Boolean=false,val redirect:String?=null)
    private suspend fun range(url:String,source:Source,start:Long,count:Int,initial:Int,seeked:Boolean,prefix:ByteArray=byteArrayOf()):ResponseRead{
        var current=url
        repeat(4){
            val result=request(current,start,count,initial,seeked,prefix)
            val next=result.redirect ?: return result
            current=runCatching{
                val resolved=java.net.URI(current).resolve(next)
                validateUrl(resolved.toString(),source.allowHttp)
                require(!java.net.URI(current).scheme.equals("https",true) || resolved.scheme.equals("https",true))
                resolved.toString()
            }.getOrNull() ?: return ResponseRead(null,tr("Redirect niet toegestaan"))
        }
        return ResponseRead(null,tr("Te veel redirects"))
    }
    private suspend fun request(url:String,start:Long,count:Int,initial:Int,seeked:Boolean,prefix:ByteArray):ResponseRead=suspendCancellableCoroutine{continuation->
        val request=Request.Builder().url(url).header("Range","bytes=$start-${start+count-1}").header("Accept-Encoding","identity").header("Connection","close").build()
        val call=http.newCall(request)
        continuation.invokeOnCancellation{call.cancel()}
        call.enqueue(object:Callback{
            override fun onFailure(call:Call,e:IOException){if(continuation.isActive)continuation.resume(ResponseRead(null,tr("Providerverbinding mislukt")))}
            override fun onResponse(call:Call,response:Response){
                val result=runCatching{response.use responseUse@{r->
                    if(r.code in setOf(301,302,303,307,308))return@responseUse ResponseRead(null,"Redirect",redirect=r.header("Location"))
                    val limit=mkvRangeLength(r.code,r.header("Content-Range"),start,count)
                        ?: return@responseUse ResponseRead(null,if(r.code==206)tr("Ongeldige Content-Range") else tr("Provider HTTP {0}",r.code))
                    if(r.header("Content-Encoding")?.equals("identity",true)==false)return@responseUse ResponseRead(null,tr("Onverwachte compressie"))
                    val body=r.body ?: return@responseUse ResponseRead(null,tr("Leeg providerantwoord"))
                    val read=body.byteStream().use{readMkvPrefix(it,limit+prefix.size,minOf(initial,limit+prefix.size),seeked,r.code==206 && !seeked && prefix.isEmpty(),prefix)}
                    ResponseRead(read,read.reason,r.code==206)
                }}.getOrElse{ResponseRead(null,tr("Header lezen mislukt"))}
                if(continuation.isActive)continuation.resume(result)
            }
        })
    }
}
