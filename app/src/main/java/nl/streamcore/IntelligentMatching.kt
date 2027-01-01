package nl.streamcore

/** Exact localized/original title and compatible media kind outrank recency. */
internal data class MatchRanking(val choices:List<HeadlessCandidate>,val automatic:HeadlessCandidate?,val recommended:HeadlessCandidate?)
internal fun rankMetadataMatches(query:MetadataQuery,candidates:List<HeadlessCandidate>):MatchRanking{
    val title=SearchNormalizer.normalize(query.title)
    fun exact(c:HeadlessCandidate)=title.isNotBlank() && listOfNotNull(c.title,c.originalTitle).any{SearchNormalizer.normalize(it)==title}
    fun spelled(c:HeadlessCandidate)=title.isNotBlank() && listOfNotNull(c.title,c.originalTitle).any{sameTitleName(it,query.title)}
    val sameKind=candidates.filter{it.kind==query.kind}.distinctBy{it.handle}
    // "Gone in 60 Seconds" and "Gone in Sixty Seconds" are two films with one name. Without a year either can be meant.
    val matches=sameKind.filter{spelled(it)}
    val compatible=if(query.year==null)matches else matches.filter{it.year==query.year}.let{same->same.filter{exact(it)}.ifEmpty{same}}
    val plausible=if(compatible.isNotEmpty())compatible else if(matches.isNotEmpty())matches else sameKind
    val sorted=plausible.sortedWith(compareByDescending<HeadlessCandidate>{query.year!=null && it.year==query.year}
        .thenByDescending{it.year ?: 0}.thenByDescending{it.votes ?: 0}.thenBy{it.handle})
    val automatic=compatible.singleOrNull()?.takeIf{c->
        // A namesake without a release year only counts when people know it at least as well.
        if(query.year==null)matches.size==1 && c.year!=null else matches.none{it.handle!=c.handle && it.year==null && (it.votes ?: 0).let{n->n>0 && n>=(c.votes ?: 0)}}
    } ?: if(matches.isEmpty())onlyLongerTitle(query,sameKind) else null
    return MatchRanking(sorted,automatic,automatic)
}

/**
 * The one title of the same year that is the same but for a subtitle: "Harbor Light" and "Harbor Light: The Return". A number
 * in the difference can mean another part, so that stays a choice.
 */
private fun onlyLongerTitle(query:MetadataQuery,sameKind:List<HeadlessCandidate>):HeadlessCandidate?{
    if(query.year==null)return null
    val wanted=words(query.title)
    fun extends(other:List<String>):Boolean{
        val (short,long)=if(wanted.size<other.size)wanted to other else other to wanted
        return short.size>=2 && short.size<long.size && long.take(short.size)==short && long.drop(short.size).none{it in partNames || it.any(Char::isDigit)}
    }
    // Another title of that year, or one without a year, could be the right one as well.
    return sameKind.filter{it.year==null || it.year==query.year}.singleOrNull()?.takeIf{c->
        c.year==query.year && listOfNotNull(c.title,c.originalTitle).any{extends(words(it))}
    }
}
private val partNames=setOf("i","ii","iii","iv","v","vi","vii","viii","ix","x","part","deel","chapter","hoofdstuk","volume","vol","season","seizoen")
private fun words(title:String)=title.split(wordBreak).map(SearchNormalizer::normalize).filter{it.isNotBlank()}
/** The same name, also when one of them writes a number as a word. */
internal fun sameTitleName(a:String,b:String):Boolean{
    val x=SearchNormalizer.normalize(a)
    return x.isNotBlank() && (x==SearchNormalizer.normalize(b) || spelledName(a)==spelledName(b))
}
private val units=listOf("","one","two","three","four","five","six","seven","eight","nine","ten","eleven","twelve","thirteen","fourteen","fifteen","sixteen","seventeen","eighteen","nineteen")
private val tens=listOf("","","twenty","thirty","forty","fifty","sixty","seventy","eighty","ninety")
private fun spelledName(title:String)=words(title).joinToString(""){w->
    w.takeIf{it.length<=2 && it.all{c->c in '0'..'9'} && it[0]!='0'}?.toInt()?.let{if(it<20)units[it] else tens[it/10]+units[it%10]} ?: w}
private val wordBreak=Regex("[^\\p{L}\\p{M}\\p{N}'’]+")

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
    fun exact(c:HeadlessCandidate)=title.isNotBlank() && listOfNotNull(c.title,c.originalTitle).any{sameTitleName(it,query.title)}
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
    val strongBest=strong(best)>0
    // The artwork of the stream itself on a title of the same year is enough, also with a language banner over it.
    val titleSafe=exact(best) || strongBest && query.year!=null && best.year==query.year || refs.any{ref->PosterMatching.distances(ref,images.getValue(best.handle)).let{it.size==6 && it[0]<=4 && it[1]<=4}}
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
