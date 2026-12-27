package nl.streamcore

import org.json.JSONArray
import org.json.JSONObject

internal fun ProgrammeDetails.encode():String=JSONObject().apply{
    if(description.isNotEmpty())put("description",description)
    if(subTitle.isNotEmpty())put("subTitle",subTitle)
    if(episodes.isNotEmpty())put("episodes",JSONArray(episodes.map{JSONObject().put("system",it.system).put("value",it.value)}))
    if(icon.isNotEmpty())put("icon",icon)
    if(categories.isNotEmpty())put("categories",JSONArray(categories))
    if(date.isNotEmpty())put("date",date)
}.toString()
internal fun programmeDetails(text:String):ProgrammeDetails{
    val j=JSONObject(text);val numbers=j.optJSONArray("episodes") ?: JSONArray();val names=j.optJSONArray("categories") ?: JSONArray()
    return ProgrammeDetails(j.optString("description"),j.optString("subTitle"),(0 until numbers.length()).map{numbers.getJSONObject(it).let{n->GuideNumber(n.optString("system"),n.optString("value"))}},
        j.optString("icon"),(0 until names.length()).map(names::getString),j.optString("date"))
}
/** "S2 · A4". The notation xmltv_ns counts from zero and may leave a part out: "1.3.0/1", ".3." */
internal fun episodeLabel(numbers:List<GuideNumber>):String{
    numbers.firstOrNull{it.system.equals("xmltv_ns",true)}?.let{n->
        val parts=n.value.split('.').map{it.substringBefore('/').trim().toIntOrNull()?.takeIf{v->v>=0}?.plus(1)}
        val label=listOfNotNull(parts.getOrNull(0)?.let{"S$it"},parts.getOrNull(1)?.let{"A$it"}).joinToString(" · ")
        if(label.isNotEmpty())return label
    }
    return numbers.firstOrNull{it.system.equals("onscreen",true)}?.value?.take(20).orEmpty()
}
/** One line below the title: the episode, its name, the kind and the year. */
internal fun programmeFacts(d:ProgrammeDetails):String=listOf(episodeLabel(d.episodes),d.subTitle,d.categories.take(3).joinToString(", "),Regex("^\\d{4}").find(d.date)?.value.orEmpty()).filter{it.isNotBlank()}.joinToString(" · ")
