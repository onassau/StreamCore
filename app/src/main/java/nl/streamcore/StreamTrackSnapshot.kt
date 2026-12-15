package nl.streamcore

import androidx.media3.common.C
import androidx.media3.common.Tracks
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Observed stream tracks only. No country/group-derived language claims or network probing. */
internal data class StreamTrackSnapshot(val observedAt:Long,val audio:List<String>,val subtitles:List<String>){
    fun fresh(now:Long)=observedAt>0 && now>=observedAt && now-observedAt<7*24*60*60*1000L
    fun json()=JSONObject().put("at",observedAt).put("audio",JSONArray(audio)).put("subs",JSONArray(subtitles))
    companion object{
        fun decode(j:JSONObject):StreamTrackSnapshot?=runCatching{
            fun list(key:String):List<String>{
                val a=j.getJSONArray(key);require(a.length()<=32)
                return (0 until a.length()).map{a.getString(it).also{v->require(v.length in 1..35 && v==normalizeTrackLanguageTag(v))}}.distinct()
            }
            StreamTrackSnapshot(j.getLong("at"),list("audio"),list("subs"))
        }.getOrNull()
    }
}
internal fun normalizeTrackLanguageTag(raw:String?):String{
    val token=raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return token.takeIf{it.matches(Regex("[a-z]{2,3}(?:-[a-z0-9]{2,8}){0,3}")) && it!="und" && it.length<=35} ?: "und"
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
    values==null->"Onbekend"
    values.isEmpty()->"Geen waargenomen"
    else->values.joinToString(" · "){if(it=="und")"Taal onbekend" else it.uppercase(Locale.ROOT)}
}
