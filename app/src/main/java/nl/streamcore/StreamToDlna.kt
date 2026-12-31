package nl.streamcore

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element
import java.io.IOException
import java.net.URI
import javax.net.SocketFactory
import javax.xml.parsers.DocumentBuilderFactory

/** UPnP AV (DLNA): the player that is built into most TVs. An open standard without an account or a cloud. */
internal data class DlnaDescription(val id:String,val name:String,val transport:DlnaService,val rendering:DlnaService?,val connection:DlnaService?=null){
    companion object{
        private const val MAX=256*1024
        fun parse(xml:String,location:String):DlnaDescription?=runCatching{
            val root=DlnaXml.parse(xml);val base=URI(location)
            val services=DlnaXml.all(root,"service").mapNotNull{s->
                val control=base.resolve(DlnaXml.text(s,"controlURL") ?: return@mapNotNull null).toString()
                // Commands only ever go to the device that was found.
                if(!StreamToDiscovery.sameHost(control,base.host))null else DlnaService(DlnaXml.text(s,"serviceType").orEmpty(),control)
            }
            fun service(name:String)=services.firstOrNull{it.type.startsWith("urn:schemas-upnp-org:service:$name:")}
            DlnaDescription(DlnaXml.text(root,"UDN").orEmpty().ifBlank{"ip:"+base.host}.take(100),
                DlnaXml.text(root,"friendlyName").orEmpty().filterNot(Char::isISOControl).trim().take(60).ifBlank{"TV "+base.host},service("AVTransport")!!,service("RenderingControl"),service("ConnectionManager"))
        }.getOrNull()
        suspend fun fetch(sockets:SocketFactory,location:String):DlnaDescription?=withContext(Dispatchers.IO){runCatching{
            localHttp(sockets).newCall(Request.Builder().url(location).build()).execute().use{r->
                val source=r.body!!.source();source.request(MAX.toLong());parse(source.buffer.readUtf8(minOf(source.buffer.size,MAX.toLong())),location)
            }
        }.getOrNull()}
    }
}
internal data class DlnaService(val type:String,val control:String)
internal class DlnaFault(val code:Int):IOException("DLNA $code")

/** Said the same way in the description and in the answer to the request; some TVs compare them. */
internal fun dlnaFeatures(live:Boolean)=if(live)"DLNA.ORG_OP=00;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=8D700000000000000000000000000000" else "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"

internal object DlnaXml{
    fun parse(xml:String):Element{
        // No document types: they can pull in other files.
        require(!xml.contains("<!DOCTYPE",true))
        return DocumentBuilderFactory.newInstance().apply{isNamespaceAware=true}.newDocumentBuilder().parse(xml.trim().removePrefix("\uFEFF").byteInputStream()).documentElement
    }
    fun all(root:Element,name:String):List<Element>{val n=root.getElementsByTagNameNS("*",name);return (0 until n.length).map{n.item(it) as Element}}
    fun text(root:Element,name:String)=all(root,name).firstOrNull()?.textContent?.trim()
    fun escape(s:String)=buildString{for(c in s)when(c){'&'->append("&amp;");'<'->append("&lt;");'>'->append("&gt;");'"'->append("&quot;");'\''->append("&apos;");else->if(c>=' ' || c=='\n' || c=='\t')append(c)}}
    fun millis(clock:String?):Long{
        val p=clock?.substringBefore('.')?.split(':')?.map{it.toLongOrNull() ?: return 0} ?: return 0
        return if(p.size==3)((p[0]*60+p[1])*60+p[2])*1000 else 0
    }
    fun clock(ms:Long)=(ms.coerceAtLeast(0)/1000).let{String.format(java.util.Locale.ROOT,"%02d:%02d:%02d",it/3600,it/60%60,it%60)}
    /** Same description that LG's own library sends; without a valid one a webOS TV refuses the title. */
    fun didl(title:String,url:String,type:String,live:Boolean,subtitles:String?,size:Long=0,duration:Long=0):String{
        val u=escape(url);val s=subtitles?.let(::escape)
        return """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:sec="http://www.sec.co.kr/" xmlns:pv="http://www.pv.com/pvns/">"""+
            """<item id="1000" parentID="0" restricted="1"><dc:title>${escape(title)}</dc:title><upnp:class>object.item.videoItem</upnp:class>"""+
            """<res protocolInfo="http-get:*:$type:${dlnaFeatures(live)}"${if(size>0)" size=\"$size\"" else ""}${if(duration>0)" duration=\"${clock(duration)}\"" else ""}${if(s!=null)" pv:subtitleFileUri=\"$s\" pv:subtitleFileType=\"srt\"" else ""}>$u</res>"""+
            (if(s!=null)"""<res protocolInfo="http-get:*:text/srt:*">$s</res><res protocolInfo="http-get:*:smi/caption">$s</res><sec:CaptionInfoEx sec:type="srt">$s</sec:CaptionInfoEx><sec:CaptionInfo sec:type="srt">$s</sec:CaptionInfo>""" else "")+
            "</item></DIDL-Lite>"
    }
}

internal class DlnaLink(sockets:SocketFactory,private val description:DlnaDescription,private val server:StreamToServer,private val relay:Boolean,
    /** Set for a screen that does not play MKV; those titles go out as MPEG-TS, with [language] as the first sound. */
    private val repack:Boolean=false,private val language:String=""):StreamToLink{
    /** The one sound that was chosen, by its number in the MKV; zero leaves all of them in. */
    @Volatile var sound=0L
    private val http=localHttp(sockets)
    /** A TV answers to these only after its player has filled its buffer. */
    private val patient=localHttp(sockets,30)
    private var started=false;private var live=false;private var goal=0L;private var tries=0;private var settle=0L
    private var position=0L;private var duration=0L;private var stopped=0;private var used=false
    /** The screen was working on this title; a stop after that means that it gave up. */
    private var opening=false
    private var accepted:String?=null
    /** The length that this device read itself; a TV only estimates that of MPEG-TS. */
    private var whole=0L

    private suspend fun call(service:DlnaService,action:String,vararg values:Pair<String,String>,slow:Boolean=false,instance:Boolean=true):Element=withContext(Dispatchers.IO){
        val body="""<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:$action xmlns:u="${service.type}">"""+(if(instance)"<InstanceID>0</InstanceID>" else "")+
            values.joinToString(""){(k,v)->"<$k>${DlnaXml.escape(v)}</$k>"}+"</u:$action></s:Body></s:Envelope>"
        val request=Request.Builder().url(service.control).header("SOAPACTION","\"${service.type}#$action\"").post(body.toByteArray().toRequestBody("text/xml; charset=\"utf-8\"".toMediaType())).build()
        (if(slow)patient else http).newCall(request).execute().use{r->
            val text=r.body!!.source().let{it.request(128*1024);it.buffer.readUtf8(minOf(it.buffer.size,128L*1024))}
            if(!r.isSuccessful)throw DlnaFault(runCatching{DlnaXml.text(DlnaXml.parse(text),"errorCode")!!.toInt()}.getOrDefault(r.code))
            DlnaXml.parse(text)
        }
    }
    private suspend fun transport(action:String,vararg values:Pair<String,String>,slow:Boolean=false)=call(description.transport,action,*values,slow=slow)
    private suspend fun quietly(block:suspend ()->Unit){try{block()}catch(e:CancellationException){throw e}catch(_:IOException){}}

    override suspend fun load(item:StreamToItem,at:Long,subtitles:List<SubtitleCue>){
        started=false;live=item.live;goal=if(item.live)0 else at;tries=0;settle=0;position=goal;duration=0;stopped=0;opening=false
        if(used)quietly{transport("Stop")}
        used=true;server.clear()
        val own=if(repack && isMatroska(item))withContext(Dispatchers.IO){
            server.repack(item.kept?.let{it.open() ?: throw KeptTitleGone()} ?: ProviderFile(item.direct,item.allowHttp),language,accepted(),sound) ?: throw KeptTitleGone()
        } else item.kept?.let{server.keep(it,accepted()) ?: throw KeptTitleGone()}
        whole=own?.duration ?: 0;duration=whole
        val type=own?.type ?: mediaType(item.direct,item.live)
        val url=own?.url ?: if(relay)server.relay(item.direct,type,item.allowHttp,item.live) else item.direct
        val text=if(subtitles.isEmpty())null else server.publish("srt","text/srt; charset=utf-8",SubtitleFile.srt(subtitles).toByteArray())
        try{transport("SetAVTransportURI","CurrentURI" to url,"CurrentURIMetaData" to DlnaXml.didl(item.title,url,type,item.live,text,own?.size ?: 0,whole),slow=true)}
        catch(_:DlnaFault){throw NotPlayable()}
        // A slow answer does not mean that it failed; poll shows what happened.
        try{transport("Play","Speed" to "1",slow=true)}catch(_:DlnaFault){throw NotPlayable()}catch(_:java.io.InterruptedIOException){}
    }
    /** The kinds of file that the screen says it takes, asked once. Not every screen answers. */
    suspend fun accepted():String{
        accepted?.let{return it}
        val service=description.connection ?: return ""
        return (try{DlnaXml.text(call(service,"GetProtocolInfo",instance=false),"Sink")}catch(e:CancellationException){throw e}catch(_:Exception){null}).orEmpty().also{accepted=it}
    }
    override suspend fun play(){transport("Play","Speed" to "1",slow=true)}
    override suspend fun pause(){transport("Pause")}
    override suspend fun seek(ms:Long){
        transport("Seek","Unit" to "REL_TIME","Target" to DlnaXml.clock(ms))
        position=ms;settle=System.nanoTime()+4_000_000_000L
    }
    override suspend fun stop()=quietly{transport("Stop")}
    override suspend fun poll():ReceiverState?{
        val info=try{transport("GetTransportInfo")}catch(e:CancellationException){throw e}catch(_:IOException){return null}
        val state=DlnaXml.text(info,"CurrentTransportState").orEmpty();val failed=DlnaXml.text(info,"CurrentTransportStatus")=="ERROR_OCCURRED"
        if(state=="PLAYING" || state=="PAUSED_PLAYBACK"){
            stopped=0
            quietly{
                val p=transport("GetPositionInfo")
                DlnaXml.millis(DlnaXml.text(p,"TrackDuration")).let{if(it>0 && whole==0L)duration=it}
                val now=DlnaXml.millis(DlnaXml.text(p,"RelTime"))
                // Right after a jump a TV can still report the former place.
                if(goal==0L && (System.nanoTime()>settle || kotlin.math.abs(now-position)<5_000))position=now
            }
        }
        if(state=="PLAYING" && goal>0){
            try{val to=goal;seek(to);goal=0}
            catch(e:CancellationException){throw e}
            catch(_:IOException){if(++tries>=6){goal=0;position=0} else return receiverState(ReceiverPhase.LOADING,position,duration)}
        }
        return when(state){
            "PLAYING"->{started=true;receiverState(ReceiverPhase.PLAYING,position,duration)}
            "PAUSED_PLAYBACK"->{started=true;receiverState(ReceiverPhase.PAUSED,position,duration)}
            "STOPPED","NO_MEDIA_PRESENT"->when{
                !started->receiverState(if(failed || opening && ++stopped>=3)ReceiverPhase.ERROR else ReceiverPhase.LOADING,position,duration)
                // One stop in between can belong to a jump.
                ++stopped<2->receiverState(ReceiverPhase.BUFFERING,position,duration)
                !live && duration>0 && position>=duration-maxOf(15_000L,duration/50)->receiverState(ReceiverPhase.ENDED,duration,duration)
                failed || live->receiverState(ReceiverPhase.ERROR,position,duration)
                else->receiverState(ReceiverPhase.IDLE,position,duration)
            }
            else->{opening=true;stopped=0;receiverState(if(started)ReceiverPhase.BUFFERING else ReceiverPhase.LOADING,position,duration)}
        }
    }
    private suspend fun rendering(action:String,vararg values:Pair<String,String>)=call(description.rendering ?: throw IOException("No volume"),action,"Channel" to "Master",*values)
    override suspend fun volume():Pair<Int,Boolean>?{
        if(description.rendering==null)return null
        val level=DlnaXml.text(rendering("GetVolume"),"CurrentVolume")?.toIntOrNull() ?: return null
        return level to (runCatching{DlnaXml.text(rendering("GetMute"),"CurrentMute")}.getOrNull() in setOf("1","true"))
    }
    override suspend fun volumeStep(up:Boolean){volume()?.let{(level,_)->rendering("SetVolume","DesiredVolume" to (level+if(up)2 else -2).coerceIn(0,100).toString())}}
    override suspend fun mute(on:Boolean){rendering("SetMute","DesiredMute" to if(on)"1" else "0")}
    override fun interrupt()=patient.dispatcher.cancelAll()
    override fun close(){interrupt();http.dispatcher.cancelAll()}
}
