package nl.streamcore

import org.json.JSONObject

/** Encrypted identity only; independent of expiring descriptive payloads. */
internal data class RememberedMetadataMatch(val component:String,val fingerprint:String,val provider:String,
    val externalId:String,val title:String,val kind:String,val year:Int?,val sourceYear:Int?,val origin:String="LEGACY"){
    val isProtected get()=origin in setOf("LEGACY","MANUAL")
    val derived get()=origin=="DERIVED"
    fun valid()=origin in setOf("LEGACY","MANUAL","AUTO_TITLE","AUTO_VISUAL","DERIVED") && component.length in 1..512 && fingerprint.length in 1..1024 &&
        provider.length in 1..100 && externalId.length in 1..128 && title.length in 1..200 &&
        kind in setOf("MOVIE","SERIES") && (year==null || year in 1800..2199) &&
        (sourceYear==null || sourceYear in 1800..2199)
    fun trusted(choice:ExtensionChoice)=component==choice.component.flattenToString() && fingerprint==choice.fingerprint
    fun json()=JSONObject().put("component",component).put("fingerprint",fingerprint).put("provider",provider)
        .put("externalId",externalId).put("title",title).put("kind",kind).put("year",year ?: JSONObject.NULL)
        .put("origin",origin).put("sourceYear",sourceYear ?: JSONObject.NULL).toString()
    companion object{
        fun from(choice:ExtensionChoice,record:MetadataRecord,sourceYear:Int?,origin:String="MANUAL")=RememberedMetadataMatch(
            choice.component.flattenToString(),choice.fingerprint,record.provider,record.externalId,record.title,record.kind,record.year,sourceYear,origin)
        fun decode(raw:String):RememberedMetadataMatch?=runCatching{
            val j=JSONObject(raw)
            RememberedMetadataMatch(j.getString("component"),j.getString("fingerprint"),j.getString("provider"),
                j.getString("externalId"),j.getString("title"),j.getString("kind"),
                if(j.isNull("year"))null else j.getInt("year"),if(j.isNull("sourceYear"))null else j.getInt("sourceYear"),j.optString("origin","LEGACY")).takeIf{it.valid()}
        }.getOrNull()
    }
}
