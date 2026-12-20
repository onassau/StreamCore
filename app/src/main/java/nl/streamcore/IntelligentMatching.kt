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
    return MatchRanking(sorted,automatic,sorted.firstOrNull()?.takeIf{exact(it)})
}

internal data class PosterCandidateChoice(val recommended:HeadlessCandidate?,val automatic:HeadlessCandidate?,val reason:String="")
internal fun rankPosterMatches(query:MetadataQuery,candidates:List<HeadlessCandidate>,reference:PosterFingerprint,
    images:Map<String,PosterFingerprint>,prefetchComplete:Boolean=false):PosterCandidateChoice{
    val title=SearchNormalizer.normalize(query.title)
    val plausible=candidates.filter{c->c.kind==query.kind &&
        (query.year==null || c.year==null || query.year==c.year)}.distinctBy{it.handle}
    fun exact(c:HeadlessCandidate)=title.isNotBlank() && listOfNotNull(c.title,c.originalTitle).any{SearchNormalizer.normalize(it)==title}
    val strong=plausible.filter{c->images[c.handle]?.let{PosterMatching.strong(reference,it)}==true}
    val possible=plausible.filter{c->images[c.handle]?.let{PosterMatching.possible(reference,it)}==true}
    val best=if(strong.isNotEmpty())strong.singleOrNull() else possible.singleOrNull()
    if(best==null)return PosterCandidateChoice(null,null,if(possible.size>1)"Meerdere concurrerende beeldmatches" else "Geen bruikbare beeldmatch")
    val competitors=plausible.filter{it!=best}
    // An alternate title requires both full-image hashes to agree closely as well.
    val d=PosterMatching.distances(reference,images.getValue(best.handle))
    val titleSafe=exact(best) || (d.size==6 && d[0]<=4 && d[1]<=4)
    val strongBest=best in strong
    // Do not wait indefinitely for an unavailable competing image after prefetch. Only exact-title,
    // known-year strong evidence may take this route; possible-only matches still need complete evidence.
    val competitorsClear=competitors.all{c->
        val image=images[c.handle]
        if(image==null)prefetchComplete && strongBest && exact(best) && c.year!=null && c.year!=best.year
        else if(strongBest)!PosterMatching.strong(reference,image) else !PosterMatching.possible(reference,image)
    }
    val reason=when{
        !titleSafe->"Afwijkende titel zonder voldoende sterke volledige poster"
        best.year==null || query.year!=null && best.year!=query.year->"Onbekend of tegenstrijdig releasejaar"
        !strongBest && !exact(best)->"Mogelijke beeldmatch met afwijkende titel"
        !competitorsClear->"Concurrerende beeldmatch of ontbrekend posterbewijs"
        else->""
    }
    return PosterCandidateChoice(best,best.takeIf{reason.isEmpty()},reason)
}
