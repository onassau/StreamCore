package nl.streamcore

internal fun nextProviderName(names:List<String>):String {
    val used=names.map{it.trim().lowercase()}.toSet()
    return generateSequence(1){it+1}.map{"iptv$it"}.first{it !in used}
}
