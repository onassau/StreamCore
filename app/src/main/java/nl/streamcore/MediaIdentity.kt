package nl.streamcore

import java.text.Normalizer
import java.time.Instant
import java.time.ZoneOffset

/** Raw title and source identity are never mutated. Only derived display/search values. */
internal data class MediaIdentity(val title:String,val year:Int?,val conflict:Boolean=false){
    val key:String get()=SearchNormalizer.normalize(title)
}
private val prefix=Regex("^([A-Za-z]{2,3}(?:[-_][A-Za-z]{2})?|MULTI|DUAL)\\s*[|│┃║¦∣｜❘]\\s*",RegexOption.IGNORE_CASE)
private val spaces=Regex("[\\p{Z}\\s]+")
private val controls=Regex("[\\p{Cf}]")
private val yearSuffix=Regex("\\s*(?:\\(((?:18|19|20|21)\\d{2})\\)|\\[((?:18|19|20|21)\\d{2})\\]|\\s[-–—]\\s*((?:18|19|20|21)\\d{2}))\\s*$")
private val bareYear=Regex("\\s+((?:18|19|20|21)\\d{2})$")
private val quality=Regex("\\s+(?:\\[(?:4K|UHD|FHD|HD|2160P|1080P|720P)\\]|\\((?:4K|UHD|FHD|HD|2160P|1080P|720P)\\)|4K|UHD|FHD|2160P|1080P|720P)$",RegexOption.IGNORE_CASE)
internal fun explicitProviderYear(vararg values:String?):Int? =
    values.mapNotNull{it?.trim()?.takeIf{v->v.matches(Regex("(?:18|19|20|21)\\d{2}"))}?.toIntOrNull()}.distinct().singleOrNull()
internal fun mediaIdentity(kind:String,raw:String,releaseDate:Long?,providerYear:Int?=null):MediaIdentity{
    if(kind!="MOVIE" && kind!="SERIES")return MediaIdentity(raw,null)
    var title=stripMediaTitleTags(raw,normalize=true)
    val dateYear=releaseDate?.let{runCatching{Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).year}.getOrNull()}?.takeIf{it in 1800..2199}
    val explicit=providerYear?.takeIf{it in 1800..2199}
    val evidence=mutableSetOf<Int>()
    dateYear?.let{evidence.add(it)}
    explicit?.let{evidence.add(it)}
    for(step in 1..8){
        val before=title
        val q=quality.find(title)
        if(q!=null && q.range.first>0){title=title.substring(0,q.range.first).trim();continue}
        val m=yearSuffix.find(title)
        if(m!=null && m.range.first>0){
            val y=m.groupValues.drop(1).firstOrNull{it.isNotBlank()}?.toIntOrNull()
            val rest=title.substring(0,m.range.first).trim()
            if(rest.isNotBlank() && y!=null){evidence.add(y);title=rest;continue}
        }
        // Bare terminal numbers may belong to a real title (Blade Runner 2049).
        // Strip a bare year only when independent release evidence corroborates it.
        val bare=bareYear.find(title)
        if(bare!=null && bare.range.first>0 && bare.groupValues[1].toIntOrNull() in listOfNotNull(dateYear,explicit)){
            title=title.substring(0,bare.range.first).trim()
        }
        // Nothing left to take off.
        if(title==before)break
    }
    return MediaIdentity(title.ifBlank{raw},evidence.singleOrNull(),evidence.size>1)
}
internal fun Media.identity()=mediaIdentity(kind.name,title,releaseDate,providerYear)

internal fun tidy(raw:String)=spaces.replace(controls.replace(Normalizer.normalize(raw,Normalizer.Form.NFKC),"")," ").trim()
/** Ordinary printable characters with single spaces: [tidy] would only trim it. */
private fun isTidy(raw:String):Boolean{
    var space=false
    for(c in raw){
        if(c !in ' '..'~' || c==' ' && space)return false
        space=c==' '
    }
    return true
}
/** Only explicitly delimited leading tags, never free-standing country words.
 * Same grammar as the verified VOD identity parser. Raw data is not changed. */
internal fun stripMediaTitleTags(raw:String,normalize:Boolean=false):String{
    var title=if(isTidy(raw))raw.trim() else tidy(raw)
    var removed=false
    fun result()=if(removed || normalize)title.ifBlank{raw} else raw
    repeat(8){
        val m=prefix.find(title) ?: return result()
        if(!RegionClassifier.isTitleTag(m.groupValues[1]))return result()
        val rest=title.substring(m.range.last+1).trim()
        if(rest.isBlank())return result()
        title=rest;removed=true
    }
    return result()
}
/** Display only for TV and episodes: do not infer years, strip quality or change their identity keys. */
internal fun displayMediaTitle(kind:String,raw:String,releaseDate:Long?=null,providerYear:Int?=null):String =
    if(kind=="MOVIE" || kind=="SERIES")mediaIdentity(kind,providerTitle(raw).cleaned,releaseDate,providerYear).title else stripMediaTitleTags(raw)
internal fun Media.displayTitle()=displayMediaTitle(kind.name,title,releaseDate,providerYear)
