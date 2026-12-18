package nl.streamcore

import java.util.Locale

/** All selected predicates use known, explicitly approved values. Unknown never matches. */
data class MetadataFilterChoice(
    val genre:String="",val minRating:Double?=null,val minVotes:Int?=null,
    val minRuntime:Int?=null,val maxRuntime:Int?=null,val language:String="",
    val certification:String="",val region:String=""
){
    fun active()=genre.isNotBlank() || minRating!=null || minVotes!=null || minRuntime!=null ||
        maxRuntime!=null || language.isNotBlank() || certification.isNotBlank()
    fun valid()=genre.length<=60 && (minRating==null || minRating.isFinite() && minRating in 0.0..10.0) &&
        (minVotes==null || minVotes>=0) && (minRuntime==null || minRuntime in 1..1440) &&
        (maxRuntime==null || maxRuntime in 1..1440) && (minRuntime==null || maxRuntime==null || minRuntime<=maxRuntime) &&
        (language.isEmpty() || language.matches(Regex("[a-z]{2,3}(-[A-Z]{2})?"))) &&
        certification.length<=24 && ((certification.isBlank() && region.isBlank()) ||
            (certification.isNotBlank() && region.matches(Regex("[A-Z]{2}"))))
}
internal fun MetadataFilterChoice.matches(record:MetadataRecord):Boolean{
    if(!valid() || !record.valid())return false
    val d=record.details
    return (genre.isBlank() || d?.genres?.any{it.trim().equals(genre.trim(),ignoreCase=true)}==true) &&
        (minRating==null || record.rating?.let{it>=minRating && record.votes!=0}==true) &&
        (minVotes==null || record.votes?.let{it>=minVotes}==true) &&
        (minRuntime==null || d?.runtime?.let{it>=minRuntime}==true) &&
        (maxRuntime==null || d?.runtime?.let{it<=maxRuntime}==true) &&
        (language.isBlank() || d?.originalLanguage?.equals(language,ignoreCase=true)==true) &&
        (certification.isBlank() || (d?.certification?.trim()?.equals(certification.trim(),ignoreCase=true)==true &&
            d.certificationRegion==region))
}

/** Only non-secret catalog identity fields; matches exactly the existing cache key. */
data class MetadataFilterIdentity(val source:String,val id:String,val title:String,val kind:String,val releaseDate:Long?){
    fun key(language:String)=stableId("metadata-v1",source,kind,id,title,releaseDate.toString(),language)
    private fun hex(s:String)=buildString{
        val digits="0123456789ABCDEF"
        for(b in s.toByteArray(Charsets.UTF_8)){val n=b.toInt() and 255;append(digits[n ushr 4]);append(digits[n and 15])}
    }
    fun token()=hex(source)+":"+hex(id)+":"+hex(title)+":"+releaseDate.toString()
    companion object{
        fun from(m:Media)=MetadataFilterIdentity(m.source,m.id,m.title,m.kind.name,m.releaseDate)
    }
}
