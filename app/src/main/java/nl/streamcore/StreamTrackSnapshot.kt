package nl.streamcore

import androidx.media3.common.C
import androidx.media3.common.Tracks
import androidx.media3.common.Format
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Observed stream tracks only. No country/group-derived language claims or network probing. */
internal data class StreamTrackSnapshot(
    val observedAt:Long,val audio:List<String>,val subtitles:List<String>,
    val height:Int=0,val hdr:Boolean=false,val codec:String="",val channels:Int=0,
    val bitrate:Int=0,val supported:Boolean?=null,val videoCodec:String=""
){
    fun fresh(now:Long)=observedAt>0 && now>=observedAt && now-observedAt<7*24*60*60*1000L
    fun json()=JSONObject().put("at",observedAt).put("audio",JSONArray(audio)).put("subs",JSONArray(subtitles))
        .put("height",height).put("hdr",hdr).put("codec",codec).put("channels",channels)
        .put("bitrate",bitrate).put("supported",supported).put("videoCodec",videoCodec)
    companion object{
        fun decode(j:JSONObject):StreamTrackSnapshot?=runCatching{
            fun list(key:String):List<String>{
                val a=j.getJSONArray(key);require(a.length()<=32)
                return (0 until a.length()).map{a.getString(it).also{v->require(v.length in 1..35 && v==normalizeTrackLanguageTag(v))}}.distinct()
            }
            StreamTrackSnapshot(j.getLong("at"),list("audio"),list("subs"),
                j.optInt("height").coerceIn(0,16384),j.optBoolean("hdr"),
                j.optString("codec").takeIf{it in audioCodecs.values}.orEmpty(),
                j.optInt("channels").coerceIn(0,64),j.optInt("bitrate").coerceIn(0,1_000_000_000),
                j.opt("supported") as? Boolean,j.optString("videoCodec").takeIf{it in videoCodecs.values}.orEmpty())
        }.getOrNull()
    }
}
internal fun normalizeTrackLanguageTag(raw:String?):String{
    val token=raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return token.takeIf{it.matches(Regex("[a-z]{2,3}(?:-[a-z0-9]{2,8}){0,3}")) && it!="und" && it.length<=35} ?: "und"
}
private val audioCodecs=mapOf("audio/mp4a-latm" to "AAC","audio/ac3" to "AC-3","audio/eac3" to "E-AC-3",
    "audio/eac3-joc" to "E-AC-3 JOC","audio/opus" to "Opus","audio/mpeg" to "MP3","audio/flac" to "FLAC",
    "audio/vnd.dts" to "DTS","audio/vnd.dts.hd" to "DTS-HD","audio/true-hd" to "TrueHD")

private val videoCodecs=mapOf("video/hevc" to "HEVC","video/avc" to "H.264","video/av01" to "AV1","video/x-vnd.on2.vp9" to "VP9","video/dolby-vision" to "Dolby Vision","video/mp2v" to "MPEG-2")

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun StreamTrackSnapshot.withPlaybackFormats(video:Format?,audioFormat:Format?,tracks:Tracks):StreamTrackSnapshot {
    val av=tracks.groups.filter{it.type==C.TRACK_TYPE_VIDEO || it.type==C.TRACK_TYPE_AUDIO}
    val supported=if(av.isEmpty())null else av.groupBy{it.type}.values.all{groups->
        groups.any{g->(0 until g.length).any{i->g.isTrackSupported(i)}}
    }
    val transfer=video?.colorInfo?.colorTransfer
    return copy(height=video?.height?.coerceIn(0,16384) ?: 0,
        hdr=transfer==C.COLOR_TRANSFER_ST2084 || transfer==C.COLOR_TRANSFER_HLG,
        codec=audioCodecs[audioFormat?.sampleMimeType].orEmpty(),
        channels=audioFormat?.channelCount?.coerceIn(0,64) ?: 0,
        bitrate=video?.bitrate?.coerceIn(0,1_000_000_000) ?: 0,supported=supported,videoCodec=videoCodecs[video?.sampleMimeType].orEmpty())
}

internal fun observedTrackSnapshot(tracks:Tracks,now:Long=System.currentTimeMillis()):StreamTrackSnapshot?{
    if(tracks.groups.none{it.type==C.TRACK_TYPE_VIDEO || it.type==C.TRACK_TYPE_AUDIO || it.type==C.TRACK_TYPE_TEXT})return null
    fun languages(type:Int)=tracks.groups.filter{it.type==type}.flatMap{g->
        (0 until g.length).map{i->normalizeTrackLanguageTag(g.getTrackFormat(i).language)}
    }.distinct().take(32)
    return StreamTrackSnapshot(now,languages(C.TRACK_TYPE_AUDIO),languages(C.TRACK_TYPE_TEXT))
}
internal fun streamTrackKey(m:Media)=stableId("observed-tracks-v1",m.source,m.id,m.url)
internal fun trackSummary(values:List<String>?):String=when{
    values==null->tr("Onbekend")
    values.isEmpty()->tr("Geen waargenomen")
    else->values.joinToString(" · "){if(it=="und")tr("Taal onbekend") else it.uppercase(Locale.ROOT)}
}
