package nl.streamcore

import java.util.Locale

/** Bounded literal subtext rules. Only the documented capture patterns are special;
 * no arbitrary regex, no user-supplied executable expression. */
internal enum class TitleRuleAction { NONE, AUDIO, SUBTITLE, ALTERNATIVE, YEAR }
internal data class TitlePatternRule(val pattern:String,val action:TitleRuleAction,val language:String="",val strip:Boolean=true){
    fun valid():Boolean = pattern.length in 2..96 && pattern.none{it.isISOControl()} &&
        (pattern in setOf("*[*]*","*(*)*","* 19##*","* 20##*") || pattern.none{it=='*'||it=='#'}) &&
        (action!=TitleRuleAction.YEAR || pattern in setOf("* 19##*","* 20##*")) &&
        (action!=TitleRuleAction.ALTERNATIVE || pattern in setOf("*[*]*","*(*)*")) &&
        (action !in setOf(TitleRuleAction.AUDIO,TitleRuleAction.SUBTITLE) || language.matches(Regex("[A-Z]{2,3}"))) &&
        (strip || action!=TitleRuleAction.NONE)
    fun encode()=listOf("v2",pattern,action.name,language,if(strip)"1" else "0").joinToString("\u001f")
    companion object{
        fun decode(raw:String):TitlePatternRule?{
            val p=raw.split('\u001f')
            if(p.size!=5 || p[0]!="v2" || p[4] !in setOf("0","1"))return null
            return runCatching{TitlePatternRule(p[1],TitleRuleAction.valueOf(p[2]),p[3],p[4]=="1")}.getOrNull()?.takeIf{it.valid()}
        }
    }
}
internal data class TitlePatternResult(val cleaned:String,val claims:List<ProviderLanguageClaim>,val alternatives:List<String>,val years:Set<Int>,val removed:List<IntRange>)
private val bracketSquare=Regex("\\[([^\\[\\]]{1,160})\\]")
private val bracketRound=Regex("\\(([^()]{1,160})\\)")
private val year19=Regex("(?<!\\S)19[0-9]{2}(?![\\p{L}\\p{N}])")
private val year20=Regex("(?<!\\S)20[0-9]{2}(?![\\p{L}\\p{N}])")
private val compiledRules=object:LinkedHashMap<Set<String>,List<TitlePatternRule>>(4,0.75f,true){
    override fun removeEldestEntry(eldest:MutableMap.MutableEntry<Set<String>,List<TitlePatternRule>>?)=size>4
}
private fun compiled(encoded:Set<String>):List<TitlePatternRule> = synchronized(compiledRules){
    compiledRules.getOrPut(encoded.toSet()){
        encoded.asSequence().mapNotNull(TitlePatternRule::decode).take(32)
            .sortedWith(compareBy<TitlePatternRule>{if(it.pattern.startsWith("*"))1 else 0}.thenByDescending{it.pattern.length}.thenBy{it.encode()}).toList()
    }
}
internal fun applyTitlePatterns(raw:String,encoded:Set<String>):TitlePatternResult{
    val rules=compiled(encoded)
    if(raw.length>1024 || rules.isEmpty())return TitlePatternResult(raw,emptyList(),emptyList(),emptySet(),emptyList())
    val occupied=BooleanArray(raw.length)
    val removed=BooleanArray(raw.length)
    val claims=linkedSetOf<ProviderLanguageClaim>();val aliases=linkedSetOf<String>();val years=linkedSetOf<Int>()
    for(rule in rules){
        val regex=when(rule.pattern){"*[*]*"->bracketSquare;"*(*)*"->bracketRound;"* 19##*"->year19;"* 20##*"->year20;else->null}
        val matches=if(regex!=null)regex.findAll(raw).map{it.range to (it.groupValues.getOrNull(1) ?: it.value)}
            else sequence{
                var from=0
                while(from<raw.length){
                    val i=raw.indexOf(rule.pattern,from,ignoreCase=true)
                    if(i<0)break
                    yield((i until i+rule.pattern.length) to raw.substring(i,i+rule.pattern.length))
                    from=i+rule.pattern.length
                }
            }
        for((range,capture) in matches.take(32)){
            if(range.any{occupied[it]})continue
            val value=capture.trim()
            if(rule.action==TitleRuleAction.ALTERNATIVE && knownBracketMarker(value))continue
            when(rule.action){
                TitleRuleAction.AUDIO->claims.add(ProviderLanguageClaim(rule.language.uppercase(Locale.ROOT),ProviderLanguageKind.AUDIO))
                TitleRuleAction.SUBTITLE->claims.add(ProviderLanguageClaim(rule.language.uppercase(Locale.ROOT),ProviderLanguageKind.SUBTITLE))
                TitleRuleAction.ALTERNATIVE->if(value.isNotBlank())aliases.add(value)
                TitleRuleAction.YEAR->value.toIntOrNull()?.let(years::add)
                TitleRuleAction.NONE->Unit
            }
            range.forEach{occupied[it]=true;if(rule.strip)removed[it]=true}
        }
    }
    if(!removed.any{it})return TitlePatternResult(raw,claims.toList(),aliases.toList(),years,emptyList())
    val cleaned=raw.filterIndexed{i,_->!removed[i]}.replace(Regex("\\s+")," ").trim().trimEnd('-', '–', '—').trim()
    if(cleaned.isBlank())return TitlePatternResult(raw,emptyList(),emptyList(),emptySet(),emptyList())
    val spans=mutableListOf<IntRange>()
    var i=0
    while(i<removed.size){if(!removed[i]){i++;continue};val start=i;while(i<removed.size && removed[i])i++;spans.add(start until i)}
    return TitlePatternResult(cleaned,claims.toList(),aliases.toList(),years,spans)
}
