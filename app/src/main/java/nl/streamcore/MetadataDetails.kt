package nl.streamcore

import nl.streamcore.ipc.ListsWire
import nl.streamcore.ipc.PeopleWire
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

/** Optional bounded descriptive data, never a URL, component name or executable instruction. */
internal data class MetadataCredit(val name:String,val role:String,
    /** Opaque reference and artwork key of the add-on. Both are missing with an older one. */
    val person:String?=null,val photo:String?=null){
    fun valid()=name.isNotBlank() && name.length<=120 && role.length<=120 && (person==null || PeopleWire.reference.matches(person)) &&
        (photo==null || photo.length<=200 && ListsWire.validRef(photo))
}
internal data class MetadataRelated(val title:String,val kind:String,val year:Int?=null){
    fun valid()=title.isNotBlank() && title.length<=MetadataProtocol.MAX_TITLE &&
        kind in setOf("MOVIE","SERIES") && (year==null || year in 1800..2199)
}
internal data class MetadataTrailer(val title:String,val language:String?=null){
    fun valid()=title.isNotBlank() && title.length<=120 &&
        (language==null || language.matches(Regex("[a-z]{2,3}(-[A-Z]{2})?")))
}
internal data class MetadataOpaqueId(val namespace:String,val value:String){
    fun valid()=namespace.isNotBlank() && namespace.length<=64 &&
        value.isNotBlank() && value.length<=128
}
internal data class MetadataExtended(
    val cast:List<MetadataCredit> = emptyList(),
    val crew:List<MetadataCredit> = emptyList(),
    val companies:List<String> = emptyList(),
    val related:List<MetadataRelated> = emptyList(),
    val trailers:List<MetadataTrailer> = emptyList(),
    val identifiers:List<MetadataOpaqueId> = emptyList()
){
    fun valid()=cast.size<=30 && cast.all{it.valid()} &&
        crew.size<=20 && crew.all{it.valid()} &&
        companies.size<=20 && companies.all{it.isNotBlank() && it.length<=120} &&
        related.size<=20 && related.all{it.valid()} &&
        trailers.size<=10 && trailers.all{it.valid()} &&
        identifiers.size<=10 && identifiers.all{it.valid()} &&
        identifiers.distinctBy{it.namespace}.size==identifiers.size
}
internal object MetadataExtendedCodec{
    const val MAX_JSON=32*1024
    fun parse(raw:String?):MetadataExtended?{
        if(raw==null || raw.length>MAX_JSON)return null
        return runCatching{
            val j=JSONObject(raw)
            fun <T> items(key:String,limit:Int,read:(JSONArray,Int)->T):List<T>{
                if(!j.has(key) || j.isNull(key))return emptyList()
                val a=j.getJSONArray(key)
                require(a.length()<=limit)
                return (0 until a.length()).map{read(a,it)}
            }
            fun credits(key:String,limit:Int)=items(key,limit){a,i->
                val o=a.getJSONObject(i);MetadataCredit(o.getString("name"),o.optString("role",""),
                    // Something else in these two never costs the title its names.
                    o.optString("person").takeIf{PeopleWire.reference.matches(it)},o.optString("photo").takeIf{it.length<=200 && ListsWire.validRef(it)})
            }
            MetadataExtended(credits("cast",30),credits("crew",20),
                items("companies",20){a,i->a.getString(i)},
                items("related",20){a,i->val o=a.getJSONObject(i);MetadataRelated(o.getString("title"),o.getString("kind"),if(o.isNull("year"))null else o.getInt("year"))},
                items("trailers",10){a,i->val o=a.getJSONObject(i);MetadataTrailer(o.getString("title"),if(o.isNull("language"))null else o.getString("language"))},
                items("identifiers",10){a,i->val o=a.getJSONObject(i);MetadataOpaqueId(o.getString("namespace"),o.getString("value"))}
            ).takeIf{it.valid()}
        }.getOrNull()
    }
    fun encode(e:MetadataExtended):String{
        fun credits(c:List<MetadataCredit>)=JSONArray(c.map{JSONObject().put("name",it.name).put("role",it.role).apply{it.person?.let{p->put("person",p)};it.photo?.let{p->put("photo",p)}}})
        return JSONObject().put("cast",credits(e.cast)).put("crew",credits(e.crew))
            .put("companies",JSONArray(e.companies))
            .put("related",JSONArray(e.related.map{JSONObject().put("title",it.title).put("kind",it.kind).put("year",it.year ?: JSONObject.NULL)}))
            .put("trailers",JSONArray(e.trailers.map{JSONObject().put("title",it.title).put("language",it.language ?: JSONObject.NULL)}))
            .put("identifiers",JSONArray(e.identifiers.map{JSONObject().put("namespace",it.namespace).put("value",it.value)})).toString()
    }
}
