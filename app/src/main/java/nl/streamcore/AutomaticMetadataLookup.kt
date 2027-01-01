package nl.streamcore

import kotlinx.coroutines.*
import nl.streamcore.ipc.MetadataWire as W

internal data class RankedMetadataSearch(val search:HeadlessSearch,val ranking:MatchRanking)

/** A relaxed retrieval never relaxes the original year/title acceptance rule. */
internal suspend fun searchRankedMetadata(query:MetadataQuery,search:suspend (MetadataQuery)->HeadlessSearch):RankedMetadataSearch{
    var result=search(query)
    var ranked=rankMetadataMatches(query,result.candidates)
    if(needsUnfilteredMetadataSearch(query,ranked)){
        result=search(query.copy(year=null))
        ranked=rankMetadataMatches(query,result.candidates)
    }
    return RankedMetadataSearch(result,ranked)
}

internal fun needsUnfilteredMetadataSearch(query:MetadataQuery,ranked:MatchRanking):Boolean =
    query.year!=null && ranked.automatic==null &&
        ranked.choices.none{it.year==query.year && listOfNotNull(it.title,it.originalTitle).any{t->sameTitleName(t,query.title)}}

/** The same title in the answer to a repeated search: references are new each time, what they describe is not. Two that look alike are left to the user. */
internal fun HeadlessSearch.again(c:HeadlessCandidate):HeadlessCandidate?{
    fun HeadlessCandidate.described()=listOf(title,originalTitle,kind,year,overview)
    return candidates.singleOrNull{it.described()==c.described()}
}
/**
 * An extension may forget the results of a search before somebody has chosen from them, for instance because another title was looked up.
 * The choice itself is still good: the question is asked again and the same title is taken from the new answer.
 */
internal class RepeatableSearches(private val search:suspend (MetadataQuery)->HeadlessSearch){
    private val asked=mutableMapOf<String,MetadataQuery>()
    private val renewed=mutableMapOf<String,HeadlessSearch>()
    fun remember(q:MetadataQuery,s:HeadlessSearch){asked[s.session]=q}
    suspend fun <T> withCandidate(s:HeadlessSearch,c:HeadlessCandidate,use:suspend (HeadlessSearch,HeadlessCandidate)->T):T{
        var from=renewed[s.session] ?: s
        var left=ATTEMPTS
        while(true){
            val expired=try{return use(from,if(from===s)c else from.again(c) ?: throw MetadataServiceError(W.EXPIRED))}
            catch(e:MetadataServiceError){if(e.status!=W.EXPIRED || left--==0)throw e;e}
            from=search(asked[s.session] ?: throw expired)
            if(from.again(c)==null)throw expired
            renewed[s.session]=from
        }
    }
    private companion object{const val ATTEMPTS=2}
}

internal data class CandidatePosters(val images:Map<String,PosterFingerprint>,val complete:Boolean)

/** A timeout/failed IPC is not an explicit missing artwork response. */
internal suspend fun collectCandidatePosters(connection:MetadataServiceClient,result:HeadlessSearch,
    choices:List<HeadlessCandidate>,onPoster:(String,String)->Unit={_,_->}):CandidatePosters{
    val images=mutableMapOf<String,PosterFingerprint>()
    var complete=choices.size<=W.MAX_PREFETCH
    val finished=connection.withWorkBudget(60_000L){
        for(candidate in choices.take(W.MAX_PREFETCH)){
            if(connection.workRemaining()<=0L){complete=false;break}
            val bytes=try{connection.artwork(result,candidate)}
            catch(e:TimeoutCancellationException){complete=false;continue}
            catch(e:CancellationException){throw e}
            catch(e:MetadataServiceError){if(e.status==W.RATE_LIMIT)throw e;complete=false;continue}
            catch(_:Exception){complete=false;continue}
            val encoded=withContext(Dispatchers.Default){safePosterBase64(bytes)}
            if(encoded!=null){
                onPoster(candidate.handle,encoded)
                val image=withContext(Dispatchers.Default){
                    val bitmap=decodeMetadataPoster(encoded) ?: return@withContext null
                    try{bitmapFingerprint(bitmap)}finally{bitmap.recycle()}
                }
                if(image!=null)images[candidate.handle]=image else complete=false
            }else if(bytes!=null)complete=false
        }
        true
    }
    return CandidatePosters(images,complete && finished==true)
}

/** The provider's known display cleanup may be used with strong independent image evidence.
 * User-learned/unclassified tokens and conflicting years still require an explicit choice. */
internal fun allowsAutomaticVisualMetadata(m:Media,learned:Set<String>):Boolean{
    val raw=m.identity()
    val clean=m.presentationIdentity(learned)
    return !raw.conflict && !clean.conflict && clean==m.presentationIdentity() &&
        (raw.year==null || raw.year==clean.year)
}

/** A rule that the user made can lead to a title too, when the year of the stream itself is known and stays the same. */
internal fun allowsAutomaticTextMetadata(m:Media,learned:Set<String>):Boolean{
    if(allowsAutomaticVisualMetadata(m,learned))return true
    val raw=m.identity();val clean=m.presentationIdentity(learned)
    return !raw.conflict && !clean.conflict && clean.year!=null && (raw.year==null || raw.year==clean.year)
}

/** Allow a unique exact title + known year after built-in cleanup or a rule of the user, never a conflict. */
internal fun automaticTextMetadataMatch(m:Media,learned:Set<String>,query:MetadataQuery,ranking:MatchRanking):HeadlessCandidate?{
    if(m.identity().conflict || m.presentationIdentity(learned).conflict)return null
    val candidate=ranking.automatic ?: return null
    if(!requiresTitleReview(m,learned))return candidate
    return candidate.takeIf{allowsAutomaticTextMetadata(m,learned) && (query.year==null || candidate.year==query.year) && candidate.year!=null && candidate.kind==query.kind &&
        listOfNotNull(candidate.title,candidate.originalTitle).any{sameTitleName(it,query.title)}}
}
