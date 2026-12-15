package nl.streamcore

/** Pure, conservative equivalence policy. All opaque evidence tokens are keyed before this layer. */
internal data class IdentityEvidence(val key:String,val year:Int?,val approved:String?=null,
    val verified:String?=null,val approvedYear:Int?=null,val uncertain:Boolean=false){
    val compatible:Boolean get()=!uncertain && (year==null || approvedYear==null || year==approvedYear)
    val effectiveYear:Int? get()=year ?: approvedYear
}
internal data class IdentityGroup(val keys:List<String>,val confidence:String,val discriminator:String)
internal fun identityGroups(rows:List<IdentityEvidence>):List<IdentityGroup>{
    val eligible=rows.filter{it.compatible}
    val result=mutableListOf<IdentityGroup>()
    val assigned=mutableSetOf<String>()
    // Conflicting verified identities at the same title/year block provisional equivalence.
    for((year,items) in eligible.filter{it.year!=null}.groupBy{it.year}){
        val tokens=items.mapNotNull{it.approved}.distinct()
        val namespaces=items.mapNotNull{it.verified}.distinct()
        val blocked=rows.any{!it.compatible && (it.year==null || it.year==year)}
        if(!blocked && tokens.size<=1 && namespaces.size<=1 && items.size>1 &&
            items.any{it.verified==null}){
            val keys=items.map{it.key}.sorted()
            result+=IdentityGroup(keys,"PROVISIONAL","year:"+year);assigned.addAll(keys)
        }
    }
    // Unknown-year members can only join by a verified opaque ID and compatible effective year.
    for((id,items) in eligible.filter{it.key !in assigned && it.verified!=null}
        .groupBy{it.verified!! to it.effectiveYear}){
        if(items.size>1){
            val keys=items.map{it.key}.sorted()
            result+=IdentityGroup(keys,"CONFIRMED","verified:"+id.first+":"+id.second)
        }
    }
    return result
}
