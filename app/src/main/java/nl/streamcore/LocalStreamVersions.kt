package nl.streamcore

internal enum class LocalVersionConfidence { CURRENT, CONFIRMED, USER_CONFIRMED, POSTER_CONFIRMED, POSSIBLE, REVIEW_REQUIRED, REJECTED }
internal data class LocalStreamVersion(val media:Media,val confidence:LocalVersionConfidence,val reviewAllowed:Boolean=true,val outsideFilters:Boolean=false,val posterHint:String?=null,val canonicalPeer:Boolean=false)
internal fun playableDetailSource(m:Media,source:Source?):Boolean =
    source?.enabled==true && source.id==m.source &&
        (m.kind==MediaKind.SERIES || (m.kind==MediaKind.MOVIE && m.url.isNotBlank() &&
            runCatching{validateUrl(m.url,source.allowHttp)}.isSuccess))

/** Same normalized title is only a discovery key, never permission to merge streams or histories. */
internal fun localVersionConfidence(current:Media,candidate:Media,
    currentRecord:MetadataRecord?,otherRecord:MetadataRecord?):LocalVersionConfidence?{
    if(current.source==candidate.source && current.id==candidate.id)return LocalVersionConfidence.CURRENT
    if(current.kind!=candidate.kind || current.kind !in setOf(MediaKind.MOVIE,MediaKind.SERIES))return null
    val a=current.identity();val b=candidate.identity()
    if(a.key.isBlank() || a.key!=b.key)return null
    if(a.conflict || b.conflict)return null
    val years=listOfNotNull(a.year,b.year,currentRecord?.year,otherRecord?.year).distinct()
    if(years.size>1)return null
    if(currentRecord!=null && otherRecord!=null){
        return if(sameApprovedIdentity(currentRecord,otherRecord))LocalVersionConfidence.CONFIRMED else null
    }
    return LocalVersionConfidence.POSSIBLE
}
internal fun detailVersionKey(m:Media)=stableId("detail-version",m.source,m.id)
