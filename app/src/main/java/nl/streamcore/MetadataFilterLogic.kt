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
    if(!valid())return false
    return KnownTitle.of("",MetadataFilterEntry(record,null,null))?.let{matches(it,it.rating,it.votes)}==true
}
/** [rating] and [votes] of the source that the user chose; see [RatingState.score]. The caller checked that the choice is valid. */
internal fun MetadataFilterChoice.matches(t:KnownTitle,rating:Double?,votes:Int?):Boolean =
    (genre.isBlank() || t.genres.any{it.trim().equals(genre.trim(),ignoreCase=true)}) &&
        (minRating==null || rating!=null && rating>=minRating && votes!=0) &&
        (minVotes==null || votes!=null && votes>=minVotes) &&
        (minRuntime==null || t.runtime!=null && t.runtime>=minRuntime) &&
        (maxRuntime==null || t.runtime!=null && t.runtime<=maxRuntime) &&
        (language.isBlank() || t.originalLanguage?.equals(language,ignoreCase=true)==true) &&
        (certification.isBlank() || t.certification?.trim()?.equals(certification.trim(),ignoreCase=true)==true && t.certificationRegion==region)

/** Only non-secret catalog identity fields; matches exactly the existing cache key. */
data class MetadataFilterIdentity(val source:String,val id:String,val title:String,val kind:String,val releaseDate:Long?){
    fun key(language:String)=stableId("metadata-v1",source,kind,id,title,releaseDate.toString(),language)
    /** The name of this title in a [KeyList], as [APPROVED_NAME] makes it in a query. */
    fun token()=source+SPLIT+id+SPLIT+title+SPLIT+releaseDate
    /** The same with the year that the provider gives, which was part of the evidence for a match; see [ALIAS_NAME]. */
    fun searchAliasToken(releaseYear:Int?)=kind+SPLIT+token()+SPLIT+releaseYear
    companion object{
        private const val SPLIT='\u001F'
        fun from(m:Media)=MetadataFilterIdentity(m.source,m.id,m.title,m.kind.name,m.releaseDate)
    }
}
