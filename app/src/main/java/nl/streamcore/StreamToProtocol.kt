package nl.streamcore

import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** How a screen can be asked to play. Open standards first; the last one is only for a TV without them. */
internal enum class StreamToRoute(private val nl:String){
    DLNA("DLNA"),DLNA_RELAY("DLNA via dit apparaat"),DLNA_TS("DLNA, omgezet door dit apparaat"),FCAST("FCast"),PAGE("Browser van de TV");
    val label get()=tr(nl)
}
/** A screen on the home network that this device used or found. [key] is the TV's own permission. */
internal data class StreamToDevice(val id:String,val name:String,val host:String,val key:String="",val certificate:String="",
    val secure:Boolean?=null,val lastUsed:Long=0L,val streamCore:Boolean=false,
    /** Address of the UPnP description, port of an FCast receiver, and whether it is a webOS TV. */
    val dlna:String="",val fcast:Int=0,val webOs:Boolean=false,val worked:StreamToRoute?=null,
    /** Whether this screen plays MKV files: learned, or chosen by the user. Null: not known yet, so it is tried. */
    val mkv:Boolean?=null){
    override fun toString()="StreamToDevice($id)"
    /** A [kept] title always comes from this device, so the screen never gets another address for it. */
    fun routes(kept:Boolean=false,matroska:Boolean=false):List<StreamToRoute>{
        val all=buildList{
            if(dlna.isNotEmpty()){
                // A screen that is known to refuse MKV is not asked again: it would show its error every time.
                if(!matroska || mkv!=false){if(!kept)add(StreamToRoute.DLNA);add(StreamToRoute.DLNA_RELAY)}
                if(matroska)add(StreamToRoute.DLNA_TS)
            }
            if(fcast>0)add(StreamToRoute.FCAST)
            if(webOs)add(StreamToRoute.PAGE)
        }
        val first=if(kept && worked==StreamToRoute.DLNA)StreamToRoute.DLNA_RELAY else worked
        return listOfNotNull(first?.takeIf{it in all})+all.filter{it!=first}
    }
    /** What was found now replaces what was known; the permission and the history stay. */
    fun seenAs(now:StreamToDevice)=copy(id=if(now.id.startsWith("ip:"))id else now.id,name=now.name,host=now.host,dlna=now.dlna,fcast=now.fcast,webOs=now.webOs)
    fun json():JSONObject=JSONObject().put("id",id).put("name",name).put("host",host).put("key",key).put("certificate",certificate)
        .put("secure",secure ?: JSONObject.NULL).put("used",lastUsed).put("streamcore",streamCore)
        .put("dlna",dlna).put("fcast",fcast).put("webos",webOs).put("worked",worked?.name ?: "").put("mkv",mkv ?: JSONObject.NULL)
    companion object{
        fun from(j:JSONObject)=StreamToDevice(j.getString("id"),j.getString("name"),j.getString("host"),j.optString("key"),j.optString("certificate"),
            if(j.isNull("secure"))null else j.getBoolean("secure"),j.optLong("used"),j.optBoolean("streamcore"),
            j.optString("dlna"),j.optInt("fcast"),j.optBoolean("webos",true),StreamToRoute.entries.firstOrNull{it.name==j.optString("worked")},if(j.isNull("mkv"))null else j.optBoolean("mkv")).also{require(privateIpv4(it.host))}
    }
}
/** Remembered devices first, most recent on top. A new address on the network never makes a second entry. */
internal fun mergeDevices(remembered:List<StreamToDevice>,found:List<StreamToDevice>):List<StreamToDevice>{
    val fresh=found.associateBy{it.id}
    val known=remembered.map{old->
        val now=fresh[old.id] ?: found.firstOrNull{it.host==old.host && (old.id.startsWith("ip:") || it.id.startsWith("ip:"))}
        if(now==null)old else old.seenAs(now)
    }.distinctBy{it.id}.sortedByDescending{it.lastUsed}
    val ids=known.map{it.id}.toSet();val hosts=known.map{it.host}.toSet()
    return known+found.filter{it.id !in ids && !(it.id.startsWith("ip:") && it.host in hosts)}.distinctBy{it.id}.sortedBy{it.name.lowercase()}
}
/** Only addresses inside a home network are ever contacted. */
internal fun privateIpv4(host:String):Boolean{
    val p=host.split('.').map{part->part.takeIf{it.length in 1..3 && it.all(Char::isDigit)}?.toInt()?.takeIf{it<=255} ?: return false}
    return p.size==4 && (p[0]==10 || p[0]==192 && p[1]==168 || p[0]==172 && p[1] in 16..31)
}

internal object StreamToDiscovery{
    const val WEBOS="urn:lge-com:service:webos-second-screen:1"
    const val RENDERER="urn:schemas-upnp-org:device:MediaRenderer:1"
    /** The group stays in HOST when one device is asked directly: common UPnP software ignores any other value. */
    fun question(target:String)=("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: $target\r\n\r\n").toByteArray(Charsets.US_ASCII)
    data class Answer(val target:String,val id:String,val location:String?)
    /** [location][Answer.location] is only used when it points to the device that answered. */
    fun answer(raw:String,sender:String):Answer?{
        val lines=raw.take(8192).split("\r\n","\n")
        if(!lines.first().startsWith("HTTP/1.1 200") || !privateIpv4(sender))return null
        val fields=lines.drop(1).mapNotNull{val i=it.indexOf(':');if(i<1)null else it.substring(0,i).trim().lowercase() to it.substring(i+1).trim()}.toMap()
        val target=when(val st=fields["st"].orEmpty()){WEBOS->WEBOS;else->if(st.startsWith(RENDERER.dropLast(1)))RENDERER else return null}
        val id=fields["usn"]?.substringBefore("::")?.takeIf{it.startsWith("uuid:") && it.length<=100} ?: "ip:$sender"
        return Answer(target,id,fields["location"]?.takeIf{sameHost(it,sender)})
    }
    fun sameHost(url:String,host:String)=runCatching{java.net.URI(url)}.getOrNull()?.let{it.scheme=="http" && it.host==host}==true
    /** Every address next to this device, at most one block of 254. */
    fun neighbours(own:String,prefix:Int):List<String>{
        fun number(host:String)=host.split('.').fold(0L){n,part->n*256+part.toLong()}
        val size=1L shl (32-prefix.coerceIn(24,30));val me=number(own);val first=me/size*size
        return (first+1 until first+size-1).filter{it!=me}.map{n->listOf(n shr 24,n shr 16,n shr 8,n).joinToString("."){(it and 255).toString()}}
    }
    /** The TV's own greeting, given without permission. Null for anything that is not a webOS TV. */
    fun greeting(raw:String,host:String):String?=runCatching{
        val payload=JSONObject(raw).takeIf{it.optString("type")=="hello"}!!.getJSONObject("payload")
        if(!payload.optString("deviceOS").contains("webos",true))null
        else payload.optString("deviceUUID").takeIf{it.length in 8..80}?.let{"uuid:"+it.removePrefix("uuid:")} ?: "ip:$host"
    }.getOrNull()
}

/** A title that stands on this device. It is opened when a screen starts it and closed when nobody reads it any more. */
internal class KeptTitle(val extension:String,val open:suspend ()->KeptFile?){override fun toString()="KeptTitle"}
internal interface KeptFile:java.io.Closeable{
    val size:Long
    /** Reads from any place, also for several readers at the same time. */
    fun read(at:Long,into:ByteArray,length:Int):Int
}
/** First and last byte of what a screen asks. Null: the whole file. Empty: a place outside it. */
internal fun byteRange(asked:String?,size:Long):LongRange?{
    val (from,to)=asked?.let{range.matchEntire(it.trim())}?.destructured ?: return null
    if(from.isEmpty())return to.toLongOrNull()?.let{if(it==0L)LongRange.EMPTY else (size-it).coerceAtLeast(0) until size}
    val first=from.toLongOrNull() ?: return LongRange.EMPTY;val last=to.toLongOrNull() ?: Long.MAX_VALUE
    return if(last<first)null else if(first>=size)LongRange.EMPTY else first..minOf(last,size-1)
}
private val range=Regex("bytes=(\\d{0,19})-(\\d{0,19})")

/** Everything the receiver needs for one title. The addresses can hold account details: never log this. */
internal class StreamToItem(val media:Media,val title:String,val urls:List<String>,val at:Long,val profile:ProfileContext,val allowHttp:Boolean=false,
    /** Set when the title comes from this device and not from a provider; [urls] is not used then. */
    val kept:KeptTitle?=null){
    /** The address of the source itself; [urls] can offer a playlist first. */
    val direct get()=urls.last()
    val live get()=media.kind==MediaKind.TV
    fun from(at:Long)=StreamToItem(media,title,urls,at,profile,allowHttp,kept)
    fun at(addresses:List<String>)=StreamToItem(media,title,addresses,at,profile,allowHttp,kept)
    override fun toString()="StreamToItem(redacted)"
}
private val liveTs=Regex("(/live/[^/?#]+/[^/?#]+/[^/?#]+)\\.ts$")
/** Told to a player that cannot see the file itself. */
internal fun mediaType(url:String,live:Boolean):String=when(url.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.',"").lowercase(java.util.Locale.ROOT)){
    "mkv"->"video/x-matroska";"mp4","m4v"->"video/mp4";"avi"->"video/x-msvideo";"mov"->"video/quicktime";"webm"->"video/webm"
    "mpg","mpeg"->"video/mpeg";"ts"->"video/mp2t";"wmv","asf"->"video/x-ms-wmv";"m3u8"->HLS_TYPE;else->if(live)"video/mp2t" else "video/mp4"
}
internal const val HLS_TYPE="application/vnd.apple.mpegurl"
/** A TV browser plays HLS better than an endless TS file; the original address stays as second choice. */
internal fun receiverUrls(m:Media,formats:List<String>):List<String> =
    if(m.kind==MediaKind.TV && !m.hls && liveTs.containsMatchIn(m.url) && (formats.isEmpty() || formats.any{it.equals("m3u8",true)}))
        listOf(liveTs.replace(m.url,"$1.m3u8"),m.url) else listOf(m.url)

internal data class StreamToTrack(val language:String,val label:String,val active:Boolean)
internal enum class ReceiverPhase{IDLE,LOADING,PLAYING,PAUSED,BUFFERING,ENDED,ERROR}
/** Times in milliseconds; an unknown duration is zero. */
internal data class ReceiverState(val item:Int,val phase:ReceiverPhase,val position:Long,val duration:Long,val audio:List<StreamToTrack>,
    val text:List<StreamToTrack>,val fullscreen:Boolean,val blocked:Boolean,val error:Int)
internal sealed interface ReceiverMessage{
    data class Hello(val app:Boolean,val item:Int):ReceiverMessage
    data class State(val value:ReceiverState):ReceiverMessage
}
internal object ReceiverWire{
    private fun millis(v:Double)=if(v.isFinite() && v>0 && v<1e7)(v*1000).toLong() else 0L
    private fun tracks(a:JSONArray?)=(0 until minOf(a?.length() ?: 0,40)).map{val j=a!!.getJSONObject(it)
        StreamToTrack(j.optString("l").take(20),j.optString("n").filterNot(Char::isISOControl).take(80),j.optBoolean("on"))}
    /** Null for anything that is not a known message. */
    fun decode(raw:String):ReceiverMessage?=runCatching{
        val j=JSONObject(raw)
        when(j.getString("e")){
            "hello"->ReceiverMessage.Hello(j.optBoolean("app"),j.optInt("id"))
            "state"->{
                val duration=millis(j.optDouble("d",0.0))
                ReceiverMessage.State(ReceiverState(j.getInt("id"),ReceiverPhase.valueOf(j.getString("s").uppercase(java.util.Locale.ROOT)),
                    millis(j.optDouble("t",0.0)).let{if(duration>0)it.coerceAtMost(duration) else it},duration,tracks(j.optJSONArray("a")),tracks(j.optJSONArray("x")),j.optBoolean("f"),j.optBoolean("b"),j.optInt("c")))
            }
            else->null
        }
    }.getOrNull()
    private fun command(name:String)=JSONObject().put("c",name)
    fun load(id:Int,item:StreamToItem,at:Long)=command("load").put("id",id).put("urls",JSONArray(item.urls)).put("at",at/1000.0).put("live",item.live).put("title",item.title).toString()
    fun simple(name:String)=command(name).toString()
    fun seek(ms:Long)=command("seek").put("t",ms/1000.0).toString()
    fun audio(index:Int)=command("audio").put("i",index).toString()
    fun text(index:Int)=command("text").put("i",index).toString()
    fun delay(ms:Long)=command("delay").put("t",ms/1000.0).toString()
    fun size(value:Double)=command("size").put("v",value).toString()
    fun cues(list:List<SubtitleCue>)=command("cues").put("list",JSONArray().apply{list.forEach{put(JSONArray().put(it.start/1000.0).put(it.end/1000.0).put(it.text))}}).toString()
}

internal data class SubtitleCue(val start:Long,val end:Long,val text:String)
/** SRT and WebVTT files. Styling is dropped; the TV shows plain text. */
internal object SubtitleFile{
    const val MAX_BYTES=2*1024*1024
    const val MAX_CUES=20_000
    private val timing=Regex("^\\s*(?:(\\d{1,3}):)?(\\d{1,2}):(\\d{2})[,.](\\d{1,3})\\s*-->\\s*(?:(\\d{1,3}):)?(\\d{1,2}):(\\d{2})[,.](\\d{1,3})")
    private val markup=Regex("<[^>]{0,200}>|\\{\\\\[^}]{0,200}\\}")
    /** Many older files are not UTF-8. */
    fun text(bytes:ByteArray):String{
        require(bytes.size in 1..MAX_BYTES)
        if(bytes.size>=2 && (bytes[0].toInt() and 255)==0xFF && (bytes[1].toInt() and 255)==0xFE)return String(bytes,2,bytes.size-2,Charsets.UTF_16LE)
        if(bytes.size>=2 && (bytes[0].toInt() and 255)==0xFE && (bytes[1].toInt() and 255)==0xFF)return String(bytes,2,bytes.size-2,Charsets.UTF_16BE)
        return try{Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")}
        catch(_:CharacterCodingException){String(bytes,Charset.forName("windows-1252"))}
    }
    /** Plain text, without the marks for italics, colour or place. */
    fun clean(text:String)=text.lines().joinToString("\n"){it.replace(markup,"").replace("&nbsp;"," ").replace("&lt;","<").replace("&gt;",">").replace("&amp;","&").trimEnd('\r')}.trim().take(1000)
    fun parse(text:String):List<SubtitleCue>{
        val cues=ArrayList<SubtitleCue>();val lines=text.lineSequence().toList();var i=0
        while(i<lines.size && cues.size<MAX_CUES){
            val g=timing.find(lines[i++])?.groupValues ?: continue
            fun at(o:Int)=((g[o].toLongOrNull() ?: 0)*3600+g[o+1].toLong()*60+g[o+2].toLong())*1000+g[o+3].padEnd(3,'0').toLong()
            val body=ArrayList<String>()
            while(i<lines.size && lines[i].isNotBlank())body+=lines[i++]
            val clean=clean(body.joinToString("\n"))
            if(clean.isNotEmpty() && at(5)>at(1))cues+=SubtitleCue(at(1),at(5),clean)
        }
        return cues.sortedBy{it.start}
    }
    private fun clock(ms:Long,mark:Char)=String.format(java.util.Locale.ROOT,"%02d:%02d:%02d%c%03d",ms/3_600_000,ms/60_000%60,ms/1000%60,mark,ms%1000)
    fun shifted(cues:List<SubtitleCue>,by:Long)=cues.mapNotNull{c->if(c.end+by<=0)null else SubtitleCue((c.start+by).coerceAtLeast(0),c.end+by,c.text)}
    fun srt(cues:List<SubtitleCue>)=cues.withIndex().joinToString(""){(i,c)->"${i+1}\r\n${clock(c.start,',')} --> ${clock(c.end,',')}\r\n${c.text.replace("\n","\r\n")}\r\n\r\n"}
}
