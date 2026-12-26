package nl.streamcore

import java.text.Normalizer
import java.util.Locale

/** Provider labels are unverified claims; they must never become observed media tracks. */
internal enum class ProviderLanguageKind { LABEL, AUDIO, SUBTITLE, BURNED_IN, MULTI }
internal data class ProviderLanguageClaim(val language:String,val kind:ProviderLanguageKind){
    fun label():String=when(kind){
        ProviderLanguageKind.LABEL->language+tr(" (bronlabel)")
        ProviderLanguageKind.AUDIO->language+tr(" audio (provider)")
        ProviderLanguageKind.SUBTITLE->language+tr(" ondertiteling (provider, techniek onbekend)")
        ProviderLanguageKind.BURNED_IN->language+tr(" (ingebrand volgens provider)")
        ProviderLanguageKind.MULTI->tr("Multi (bronlabel)")
    }
}
internal data class ProviderTitle(val raw:String,val cleaned:String,val technical:List<String>,val claims:List<ProviderLanguageClaim>,val alternatives:List<String> = emptyList(),val years:Set<Int> = emptySet())

private val languages=mapOf("NL" to "NL","NLD" to "NL","DUT" to "NL","EN" to "EN","ENG" to "EN",
    "DE" to "DE","DEU" to "DE","GER" to "DE","FR" to "FR","FRA" to "FR","FRE" to "FR",
    "ES" to "ES","SPA" to "ES","IT" to "IT","ITA" to "IT","PT" to "PT","POR" to "PT",
    "TR" to "TR","TUR" to "TR","PL" to "PL","POL" to "PL","AR" to "AR","ARA" to "AR",
    "RU" to "RU","RUS" to "RU")
private val technicalTokens=setOf("HEVC","HVEC","H265","H.265","X265","H264","H.264","X264","AV1",
    "4K","UHD","FHD","HD","2160P","1080P","720P","HDR","HDR10","HDR10+","DV","DOLBY VISION",
    "WEB-DL","WEBRIP","BLURAY","REMUX")
private fun upper(value:String)=Normalizer.normalize(value,Normalizer.Form.NFKC).trim().uppercase(Locale.ROOT)
private val claimPattern=Regex("^([A-Z]{2,3})[\\s_-]+(SUBS?|ONDERTITELS|GESPROKEN|AUDIO|DUBBED|DUB|INGEBRAND|HARDSUBS?)$")
private val delimiter=Regex("[|│┃║¦∣｜❘]") // explicit provider-field separator
private val suffixBracket=Regex("\\s*(?:\\[([^\\[\\]]+)\\]|\\(([^()]*)\\))$")
private val prefixBracket=Regex("^(?:\\[([^\\[\\]]+)\\]|\\(([^()]*)\\))\\s*")
private val suffixPlain=Regex("(?i)\\s+((?:[A-Z]{2,3}[\\s_-]+(?:SUBS?|ONDERTITELS|GESPROKEN|AUDIO|DUBBED|DUB|INGEBRAND|HARDSUBS?))|DOLBY VISION|[A-Z0-9.+-]+)$")
private val safeSuggestedRule=Regex("^[A-Z][A-Z0-9_.+ -]{1,23}$")

private fun claim(segment:String):ProviderLanguageClaim?{
    val token=upper(segment)
    if(token in setOf("MULTI","DUAL","MULTI AUDIO","MULTI-AUDIO"))return ProviderLanguageClaim("Multi",ProviderLanguageKind.MULTI)
    languages[token]?.let{return ProviderLanguageClaim(it,ProviderLanguageKind.LABEL)}
    val match=claimPattern.matchEntire(token) ?: return null
    val code=languages[match.groupValues[1]] ?: return null
    val kind=when(match.groupValues[2]){
        "INGEBRAND","HARDSUB","HARDSUBS"->ProviderLanguageKind.BURNED_IN
        "SUB","SUBS","ONDERTITELS"->ProviderLanguageKind.SUBTITLE
        else->ProviderLanguageKind.AUDIO
    }
    return ProviderLanguageClaim(code,kind)
}
private fun technical(segment:String):List<String>{
    val token=upper(segment)
    if(token in technicalTokens)return listOf(token)
    val chunks=token.split(Regex("\\s+")).filter{it.isNotBlank()}
    return if(chunks.isNotEmpty() && chunks.all{it in technicalTokens})chunks else emptyList()
}

/** Literal, bracketed edge markers only; never regex, numbers alone, URLs or identity changes. */
internal fun validTitleRule(raw:String):Boolean{
    val token=upper(raw)
    return safeSuggestedRule.matches(token) && token==raw && claim(token)==null && technical(token).isEmpty()
}
internal fun knownBracketMarker(value:String)=claim(value)!=null || technical(value).isNotEmpty() || value.matches(Regex("(?:18|19|20|21)[0-9]{2}"))
private fun bracketValue(m:MatchResult)=m.groupValues.drop(1).firstOrNull{it.isNotBlank()}.orEmpty().trim()

internal fun providerTitle(raw:String,group:String="",learned:Set<String> = emptySet()):ProviderTitle{
    if(raw.length>1024)return ProviderTitle(raw,raw,emptyList(),emptyList())
    val tech=linkedSetOf<String>()
    val claims=linkedSetOf<ProviderLanguageClaim>()
    fun classify(segment:String,allowLabel:Boolean,allowLearned:Boolean):Boolean{
        val language=claim(segment)
        if(language!=null && (allowLabel || language.kind!=ProviderLanguageKind.LABEL)){
            claims.add(language);return true
        }
        val technical=technical(segment)
        if(technical.isNotEmpty()){tech.addAll(technical);return true}
        return allowLearned && segment in learned && validTitleRule(segment)
    }
    // A group label is evidence only; never rewrite it or imply audio language.
    if(group.length<=1024)delimiter.split(group).take(16).forEach{
        val token=it.trim().removeSurrounding("[" , "]").removeSurrounding("(",")")
        claim(token)?.let(claims::add)
        // Explicit suffixes in category names are claims, not measured tracks.
        val explicit=Regex("(?i)(?:^|\\s|\\()([A-Z]{2,3}[\\s_-]+(?:SUBS?|ONDERTITELS|GESPROKEN|AUDIO|DUBBED|DUB|INGEBRAND|HARDSUBS?))\\)?$").find(token)
        explicit?.groupValues?.get(1)?.let(::claim)?.let(claims::add)
        tech.addAll(technical(token))
    }
    val custom=applyTitlePatterns(raw,learned)
    claims.addAll(custom.claims)
    var title=custom.cleaned.trim()
    repeat(16){
        val left=delimiter.find(title)
        if(left!=null){
            val part=title.substring(0,left.range.first).trim()
            val rest=title.substring(left.range.last+1).trim()
            if(rest.isNotBlank() && classify(part,true,false)){title=rest;return@repeat}
        }
        val right=delimiter.findAll(title).lastOrNull()
        if(right!=null){
            val part=title.substring(right.range.last+1).trim()
            val rest=title.substring(0,right.range.first).trim()
            if(rest.isNotBlank() && classify(part,true,false)){title=rest;return@repeat}
        }
        val prefix=prefixBracket.find(title)
        if(prefix!=null){
            val rest=title.substring(prefix.range.last+1).trim()
            if(rest.isNotBlank() && classify(bracketValue(prefix),true,true)){title=rest;return@repeat}
        }
        val suffix=suffixBracket.find(title)
        if(suffix!=null){
            val rest=title.substring(0,suffix.range.first).trim()
            if(rest.isNotBlank() && classify(bracketValue(suffix),true,true)){title=rest;return@repeat}
        }
        val plain=suffixPlain.find(title)
        if(plain!=null){
            val rest=title.substring(0,plain.range.first).trim()
            if(rest.isNotBlank() && classify(plain.groupValues[1],false,false)){title=rest;return@repeat}
        }
        return ProviderTitle(raw,title.ifBlank{raw},tech.toList(),claims.toList(),custom.alternatives,custom.years)
    }
    return ProviderTitle(raw,title.ifBlank{raw},tech.toList(),claims.toList(),custom.alternatives,custom.years)
}

/** Only explicitly delimited recognised language claims are safe query prefixes.
 * No learned rule, technical suffix, free-form text or raw identity is changed. */
internal fun knownLanguagePrefixTitle(raw:String):String{
    var title=raw.trim()
    repeat(8){
        val separator=delimiter.find(title) ?: return title
        val head=title.substring(0,separator.range.first).trim()
        val rest=title.substring(separator.range.last+1).trim()
        if(claim(head)==null || rest.isBlank())return title
        title=rest
    }
    return title
}
internal fun Media.presentationIdentity(learned:Set<String> = emptySet()):MediaIdentity{
    if(kind!=MediaKind.MOVIE && kind!=MediaKind.SERIES)return identity()
    val parsed=providerTitle(title,group,learned)
    val base=mediaIdentity(kind.name,parsed.cleaned,releaseDate,providerYear)
    val years=parsed.years+listOfNotNull(base.year)
    return base.copy(year=years.singleOrNull(),conflict=base.conflict || years.size>1)
}

/** The visible label is a provider classification; observed audio/subtitle tracks remain a separate channel. */
internal fun providerVariantLabels(title:String,group:String):List<String>{
    val claims=providerTitle(title,group).claims
    if(claims.any{it.kind==ProviderLanguageKind.MULTI})return listOf("Multi")
    val audio=claims.filter{it.kind==ProviderLanguageKind.AUDIO}.map{it.language}.distinct()
    if(audio.isNotEmpty())return audio
    val subs=claims.filter{it.kind==ProviderLanguageKind.SUBTITLE || it.kind==ProviderLanguageKind.BURNED_IN}
        .map{it.language+" sub"}.distinct()
    if(subs.isNotEmpty())return subs
    return claims.filter{it.kind==ProviderLanguageKind.LABEL}.map{it.language}.distinct().ifEmpty{listOf(tr("Onbekend"))}
}

internal data class TitleRuleSuggestion(val marker:String,val titles:Int)
internal fun suggestTitleRules(samples:List<String>,active:Set<String>):List<TitleRuleSuggestion>{
    val counts=linkedMapOf<String,MutableSet<String>>()
    for(raw in samples.take(512)){
        if(raw.length>1024)continue
        val title=providerTitle(raw,learned=active).cleaned
        for(edge in listOfNotNull(prefixBracket.find(title),suffixBracket.find(title))){
            val marker=bracketValue(edge)
            if(!validTitleRule(marker) || marker in active)continue
            val remainder=title.removeRange(edge.range).trim()
            if(remainder.isNotBlank())counts.getOrPut(marker){linkedSetOf()}.add(SearchNormalizer.normalize(remainder))
        }
    }
    return counts.filterValues{it.size>=3}.map{TitleRuleSuggestion(it.key,it.value.size)}
        .sortedWith(compareByDescending<TitleRuleSuggestion>{it.titles}.thenBy{it.marker}).take(24)
}
