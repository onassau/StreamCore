package nl.streamcore

import org.json.JSONArray
import org.json.JSONObject

/** Generic optional fields. Absence is unknown, never a default rating/runtime/availability. */
internal data class MetadataEpisode(val season:Int,val number:Int,val title:String,val overview:String="",val runtime:Int?=null){
    fun valid()=season in 0..999 && number in 1..9999 && title.isNotBlank() && title.length<=200 &&
        overview.length<=500 && (runtime==null || runtime in 1..1440)
}
internal data class MetadataDetails(
    val genres:List<String> = emptyList(), val runtime:Int?=null,
    val originalLanguage:String?=null, val certification:String?=null,
    val certificationRegion:String?=null, val seasons:Int?=null,
    val episodes:List<MetadataEpisode> = emptyList(), val backdropBase64:String?=null
){
    fun valid(kind:String)=genres.size<=20 && genres.all{it.isNotBlank() && it.length<=60} &&
        (runtime==null || runtime in 1..1440) &&
        (originalLanguage==null || originalLanguage.matches(Regex("[a-z]{2,3}(-[A-Z]{2})?"))) &&
        (certification==null || certification.isNotBlank() && certification.length<=24) &&
        (certificationRegion==null || certification!=null && certificationRegion.matches(Regex("[A-Z]{2}"))) &&
        (seasons==null || kind=="SERIES" && seasons in 0..999) &&
        episodes.size<=50 && (episodes.isEmpty() || kind=="SERIES") && episodes.all{it.valid()} &&
        episodes.distinctBy{it.season to it.number}.size==episodes.size &&
        (backdropBase64==null || backdropBase64.length in 1..MetadataProtocol.MAX_POSTER_BASE64)
}

/** The JSON extra is bounded and data-only. No URLs or playback instructions are consumed. */
internal object MetadataDetailCodec {
    const val MAX_JSON=48*1024
    fun parse(raw:String?,kind:String,backdrop:String?=null):MetadataDetails? {
        if(raw==null && backdrop==null)return null
        if(raw!=null && raw.length>MAX_JSON)return null
        return runCatching{
            val j=JSONObject(raw ?: "{}")
            fun string(key:String):String?=if(j.isNull(key))null else j.getString(key)
            fun int(key:String):Int?=if(j.isNull(key))null else j.getInt(key)
            val genres=j.optJSONArray("genres")?.let{a->
                require(a.length()<=20)
                (0 until a.length()).map{a.getString(it)}
            }.orEmpty()
            val episodes=j.optJSONArray("episodes")?.let{a->
                require(a.length()<=50)
                (0 until a.length()).map{i->
                    val e=a.getJSONObject(i)
                    MetadataEpisode(e.getInt("season"),e.getInt("number"),e.getString("title"),
                        e.optString("overview",""),if(e.isNull("runtime"))null else e.getInt("runtime"))
                }
            }.orEmpty()
            MetadataDetails(genres,int("runtime"),string("originalLanguage"),string("certification"),
                string("certificationRegion"),int("seasons"),episodes,backdrop).takeIf{it.valid(kind)}
        }.getOrNull()
    }
    fun encode(d:MetadataDetails):String=JSONObject().put("genres",JSONArray(d.genres))
        .put("runtime",d.runtime ?: JSONObject.NULL).put("originalLanguage",d.originalLanguage ?: JSONObject.NULL)
        .put("certification",d.certification ?: JSONObject.NULL).put("certificationRegion",d.certificationRegion ?: JSONObject.NULL)
        .put("seasons",d.seasons ?: JSONObject.NULL).put("episodes",JSONArray(d.episodes.map{e->
            JSONObject().put("season",e.season).put("number",e.number).put("title",e.title)
                .put("overview",e.overview).put("runtime",e.runtime ?: JSONObject.NULL)
        })).toString()
}
internal fun sameApprovedIdentity(a:MetadataRecord,b:MetadataRecord):Boolean =
    a.valid() && b.valid() && a.kind==b.kind && a.provider==b.provider && a.externalId==b.externalId &&
    (a.year==null || b.year==null || a.year==b.year)
