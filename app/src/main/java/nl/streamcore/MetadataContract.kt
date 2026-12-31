package nl.streamcore

/** Provider-neutral, user-initiated IPC. No source identity, credentials or URLs cross this boundary. */
internal object MetadataProtocol {
    const val ACTION="nl.streamcore.action.METADATA_LOOKUP"
    const val TRAILER_ACTION="nl.streamcore.action.METADATA_TRAILER"
    const val VERSION=1
    const val MAX_TITLE=200
    const val MAX_OVERVIEW=2000
    const val MAX_POSTER_BYTES=96*1024
    const val MAX_POSTER_BASE64=128*1024
    const val TTL=7*86_400_000L
}
internal data class MetadataQuery(val title:String,val kind:String,val year:Int?,val language:String) {
    fun valid()=title.isNotBlank() && title.length<=MetadataProtocol.MAX_TITLE &&
        kind in setOf("MOVIE","SERIES") && (year==null || year in 1800..2199) &&
        language.matches(Regex("[a-z]{2}(-[A-Z]{2})?"))
}
internal data class MetadataRecord(val provider:String,val externalId:String,val title:String,val kind:String,
    val year:Int?,val overview:String,val rating:Double?,val votes:Int?,val posterBase64:String?=null,val details:MetadataDetails?=null,val extended:MetadataExtended?=null,
    /** Whose score this is, for the screen. Never stored or shared: see [RatingState.apply]. */
    val scoreSource:String?=null,
    /** The source that the user prefers has not answered yet, so there is no score to show. For the screen only. */
    val scorePending:Boolean=false) {
    fun valid()=provider.isNotBlank() && provider.length<=100 && externalId.isNotBlank() &&
        externalId.length<=128 && title.isNotBlank() && title.length<=MetadataProtocol.MAX_TITLE &&
        kind in setOf("MOVIE","SERIES") && (year==null || year in 1800..2199) &&
        overview.length<=MetadataProtocol.MAX_OVERVIEW &&
        (rating==null || rating.isFinite() && rating in 0.0..10.0) && (votes==null || votes>=0) &&
        (posterBase64==null || posterBase64.length in 1..MetadataProtocol.MAX_POSTER_BASE64) &&
        (details==null || details.valid(kind)) && (extended==null || extended.valid())
}
/** Conservative suggestions only; the user approves every returned record. */
internal fun metadataMatches(query:MetadataQuery,record:MetadataRecord):Boolean =
    query.valid() && record.valid() && query.kind==record.kind &&
        SearchNormalizer.normalize(query.title)==SearchNormalizer.normalize(record.title) &&
        (query.year==null || record.year==query.year)

internal val metadataLanguages=linkedMapOf("nl-NL" to "Nederlands","en-US" to "English","de-DE" to "Deutsch","fr-FR" to "Français","es-ES" to "Español")
internal fun metadataLanguage(value:String?)=value?.takeIf{it in metadataLanguages} ?: "nl-NL"

internal fun metadataQuery(m:Media,language:String="nl-NL"):MetadataQuery {
    val identity=m.identity()
    return MetadataQuery(identity.title.take(MetadataProtocol.MAX_TITLE),m.kind.name,identity.year,language)
}
internal fun presentationMetadataQuery(m:Media,language:String="nl-NL",learned:Set<String> = emptySet()):MetadataQuery {
    val identity=m.presentationIdentity(learned)
    return MetadataQuery(identity.title.take(MetadataProtocol.MAX_TITLE),m.kind.name,identity.year,language)
}
internal fun metadataCacheKey(m:Media,language:String)=MetadataFilterIdentity.from(m).key(language)

internal fun requiresTitleReview(m:Media,learned:Set<String> = emptySet()):Boolean{
    val original=m.identity();val cleaned=m.presentationIdentity(learned)
    if(original.key==cleaned.key && original.year==cleaned.year && original.conflict==cleaned.conflict)return false
    val known=mediaIdentity(m.kind.name,knownLanguagePrefixTitle(m.title),m.releaseDate,m.providerYear)
    return known.key!=cleaned.key || original.year!=cleaned.year || original.conflict!=cleaned.conflict
}
