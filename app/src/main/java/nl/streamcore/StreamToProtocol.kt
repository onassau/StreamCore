package nl.streamcore

import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** A screen on the home network that this device used or found. [key] is the TV's own permission. */
internal data class StreamToDevice(val id:String,val name:String,val host:String,val key:String="",val certificate:String="",
    val secure:Boolean?=null,val lastUsed:Long=0L,val streamCore:Boolean=false){
    override fun toString()="StreamToDevice($id)"
    fun json():JSONObject=JSONObject().put("id",id).put("name",name).put("host",host).put("key",key).put("certificate",certificate)
        .put("secure",secure ?: JSONObject.NULL).put("used",lastUsed).put("streamcore",streamCore)
    companion object{
        fun from(j:JSONObject)=StreamToDevice(j.getString("id"),j.getString("name"),j.getString("host"),j.optString("key"),j.optString("certificate"),
            if(j.isNull("secure"))null else j.getBoolean("secure"),j.optLong("used"),j.optBoolean("streamcore")).also{require(privateIpv4(it.host))}
    }
}
/** Remembered devices first, most recent on top. A new address on the network never makes a second entry. */
internal fun mergeDevices(remembered:List<StreamToDevice>,found:List<StreamToDevice>):List<StreamToDevice>{
    val fresh=found.associateBy{it.id}
    val known=remembered.map{old->
        val now=fresh[old.id] ?: found.firstOrNull{it.host==old.host && (old.id.startsWith("ip:") || it.id.startsWith("ip:"))}
        if(now==null)old else old.copy(id=if(now.id.startsWith("ip:"))old.id else now.id,name=now.name,host=now.host)
    }.distinctBy{it.id}.sortedByDescending{it.lastUsed}
    val ids=known.map{it.id}.toSet()
    val hosts=known.map{it.host}.toSet()
    return known+found.filter{it.id !in ids && !(it.id.startsWith("ip:") && it.host in hosts)}.distinctBy{it.id}.sortedBy{it.name.lowercase()}
}
/** Only addresses inside a home network are ever contacted. */
internal fun privateIpv4(host:String):Boolean{
    val p=host.split('.').map{part->part.takeIf{it.length in 1..3 && it.all(Char::isDigit)}?.toInt()?.takeIf{it<=255} ?: return false}
    return p.size==4 && (p[0]==10 || p[0]==192 && p[1]==168 || p[0]==172 && p[1] in 16..31)
}

internal object StreamToDiscovery{
    const val TARGET="urn:lge-com:service:webos-second-screen:1"
    const val ANY="upnp:rootdevice"
    fun question(target:String)=("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: $target\r\n\r\n").toByteArray(Charsets.US_ASCII)
    /** [exact] answers name the remote-control service; the others only show that it is a webOS device. */
    data class Answer(val id:String,val location:String?,val exact:Boolean=true)
    /** [location] is only used when it points to the device that answered. */
    fun answer(raw:String,sender:String):Answer?{
        val lines=raw.take(8192).split("\r\n","\n")
        if(!lines.first().startsWith("HTTP/1.1 200"))return null
        val fields=lines.drop(1).mapNotNull{val i=it.indexOf(':');if(i<1)null else it.substring(0,i).trim().lowercase() to it.substring(i+1).trim()}.toMap()
        val exact=fields["st"]==TARGET
        if(!exact && fields["server"]?.contains("webos",true)!=true || !privateIpv4(sender))return null
        val id=fields["usn"]?.takeIf{exact}?.substringBefore("::")?.takeIf{it.startsWith("uuid:") && it.length<=100} ?: "ip:$sender"
        val location=fields["location"]?.takeIf{runCatching{java.net.URI(it)}.getOrNull()?.let{u->u.scheme=="http" && u.host==sender}==true}
        return Answer(id,location,exact)
    }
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
    private val nameField=Regex("<friendlyName>([^<]{1,200})</friendlyName>")
    fun name(xml:String)=nameField.find(xml)?.groupValues?.get(1)?.let{it.replace("&lt;","<").replace("&gt;",">").replace("&quot;","\"").replace("&apos;","'").replace("&amp;","&")}
        ?.filterNot(Char::isISOControl)?.trim()?.take(60)?.ifBlank{null}
}

/** Everything the receiver needs for one title. The addresses can hold account details: never log this. */
internal class StreamToItem(val media:Media,val title:String,val urls:List<String>,val at:Long,val profile:ProfileContext){
    val live get()=media.kind==MediaKind.TV
    override fun toString()="StreamToItem(redacted)"
}
private val liveTs=Regex("(/live/[^/?#]+/[^/?#]+/[^/?#]+)\\.ts$")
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
    private const val MAX_CUES=20_000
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
    fun parse(text:String):List<SubtitleCue>{
        val cues=ArrayList<SubtitleCue>();val lines=text.lineSequence().toList();var i=0
        while(i<lines.size && cues.size<MAX_CUES){
            val g=timing.find(lines[i++])?.groupValues ?: continue
            fun at(o:Int)=((g[o].toLongOrNull() ?: 0)*3600+g[o+1].toLong()*60+g[o+2].toLong())*1000+g[o+3].padEnd(3,'0').toLong()
            val body=ArrayList<String>()
            while(i<lines.size && lines[i].isNotBlank())body+=lines[i++]
            val clean=body.joinToString("\n"){it.replace(markup,"").replace("&nbsp;"," ").replace("&lt;","<").replace("&gt;",">").replace("&amp;","&").trimEnd('\r')}.trim().take(1000)
            if(clean.isNotEmpty() && at(5)>at(1))cues+=SubtitleCue(at(1),at(5),clean)
        }
        return cues.sortedBy{it.start}
    }
}
