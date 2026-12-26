package nl.streamcore

/** Exact localized/original title and compatible media kind outrank recency. */
internal data class MatchRanking(val choices:List<HeadlessCandidate>,val automatic:HeadlessCandidate?,val recommended:HeadlessCandidate?)
internal fun rankMetadataMatches(query:MetadataQuery,candidates:List<HeadlessCandidate>):MatchRanking{
    val title=SearchNormalizer.normalize(query.title)
    fun exact(c:HeadlessCandidate)=title.isNotBlank() && listOfNotNull(c.title,c.originalTitle).any{SearchNormalizer.normalize(it)==title}
    val sameKind=candidates.filter{it.kind==query.kind}.distinctBy{it.handle}
    val matches=sameKind.filter{exact(it)}
    val compatible=matches.filter{query.year==null || it.year==query.year}
    val plausible=if(compatible.isNotEmpty())compatible else if(matches.isNotEmpty())matches else sameKind
    val sorted=plausible.sortedWith(compareByDescending<HeadlessCandidate>{query.year!=null && it.year==query.year}
        .thenByDescending{it.year ?: 0}.thenByDescending{it.votes ?: 0}.thenBy{it.handle})
    val automatic=compatible.singleOrNull()?.takeIf{c->
        if(query.year==null)matches.size==1 && c.year!=null else matches.none{it.handle!=c.handle && it.year==null}
    }
    return MatchRanking(sorted,automatic,automatic)
}

internal data class PosterCandidateChoice(val recommended:HeadlessCandidate?,val automatic:HeadlessCandidate?,val reason:String="")
internal fun rankPosterMatches(query:MetadataQuery,candidates:List<HeadlessCandidate>,reference:PosterFingerprint,
    images:Map<String,PosterFingerprint>,prefetchComplete:Boolean=false):PosterCandidateChoice =
    rankPosterMatches(query,candidates,listOf(reference),images,prefetchComplete)

/** References must belong to the same independently validated stream group.
 * No summing of weak unrelated matches or inference from materialized metadata. */
internal fun rankPosterMatches(query:MetadataQuery,candidates:List<HeadlessCandidate>,references:List<PosterFingerprint>,
    images:Map<String,PosterFingerprint>,prefetchComplete:Boolean=false,requireFullPoster:Boolean=false):PosterCandidateChoice{
    val refs=references.distinct().take(8)
    val title=SearchNormalizer.normalize(query.title)
    val plausible=candidates.filter{c->c.kind==query.kind &&
        (query.year==null || c.year==null || query.year==c.year)}.distinctBy{it.handle}
    fun exact(c:HeadlessCandidate)=title.isNotBlank() && listOfNotNull(c.title,c.originalTitle).any{SearchNormalizer.normalize(it)==title}
    fun strong(c:HeadlessCandidate)=images[c.handle]?.let{image->refs.count{PosterMatching.strong(it,image)}} ?: 0
    fun possible(c:HeadlessCandidate)=images[c.handle]?.let{image->refs.count{PosterMatching.possible(it,image)}} ?: 0
    val strongCandidates=plausible.filter{strong(it)>0}
    val possibleCandidates=plausible.filter{possible(it)>0}
    val best=if(strongCandidates.isNotEmpty())strongCandidates.singleOrNull() else possibleCandidates.singleOrNull()
    fun label(c:HeadlessCandidate)=c.title+" ("+(c.year?.toString() ?: tr("jaar onbekend"))+")"
    if(best==null)return PosterCandidateChoice(null,null,if(possibleCandidates.size>1)
        tr("Concurrerende beeldmatches: ")+(strongCandidates.ifEmpty{possibleCandidates}).joinToString{label(it)}
        else tr("Geen bruikbare beeldmatch · ")+images.size+"/"+plausible.size+tr(" kandidaatposters"))
    val competitors=plausible.filter{it!=best}
    val titleSafe=exact(best) || refs.any{ref->PosterMatching.distances(ref,images.getValue(best.handle)).let{it.size==6 && it[0]<=4 && it[1]<=4}}
    val strongBest=strong(best)>0
    // Distinct confirmed source artwork can corroborate a possible exact-title match.
    // Unknown/same-year unseen competitors and actual competing strong evidence still block.
    val corroborated=possible(best)>=2
    val competing=competitors.filter{if(strongBest)strong(it)>0 else possible(it)>0}
    val missing=competitors.filter{c->images[c.handle]==null &&
        !(prefetchComplete && (strongBest || corroborated) && exact(best) && c.year!=null && c.year!=best.year)}
    val reason=when{
        requireFullPoster && (!exact(best) || !refs.any{ref->PosterMatching.distances(ref,images.getValue(best.handle)).let{it.size==6 && it[0]<=4 && it[1]<=4}})->tr("Titelbewerking vereist sterke volledige beeldmatch")
        !titleSafe->tr("Afwijkende titel zonder voldoende sterke volledige poster")
        best.year==null || query.year!=null && best.year!=query.year->tr("Onbekend of tegenstrijdig releasejaar")
        !strongBest && !exact(best)->tr("Mogelijke beeldmatch met afwijkende titel")
        competing.isNotEmpty()->tr("Concurrerende beeldmatch: ")+competing.joinToString{label(it)}
        missing.isNotEmpty()->tr("Posterbewijs ontbreekt: ")+missing.joinToString{label(it)}
        else->""
    }
    val evidence=" · "+label(best)+": "+strong(best)+tr(" sterk, ")+possible(best)+tr(" mogelijk / ")+refs.size+tr(" referentieposters")
    return PosterCandidateChoice(best.takeIf{reason.isEmpty()},best.takeIf{reason.isEmpty()},if(reason.isEmpty())"" else reason+evidence)
}
