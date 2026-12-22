package nl.streamcore

import java.text.Normalizer
import java.util.Locale

/** Compact, accent-insensitive comparison without changing the displayed provider title. */
object SearchNormalizer {
    private val marks=Regex("\\p{M}+")
    private val separators=Regex("[^\\p{L}\\p{N}]+")
    fun normalize(text:String):String =
        separators.replace(marks.replace(Normalizer.normalize(text,Normalizer.Form.NFKD),"")
            .lowercase(Locale.ROOT).replace("&"," and "),"")
    /** Query terms are separate from immutable identity normalization. All must match. */
    fun terms(query:String):List<String>{
        if(query.length>256)return listOf("~")
        val normalized=marks.replace(Normalizer.normalize(query,Normalizer.Form.NFKD),"")
            .lowercase(Locale.ROOT).replace("&"," and ")
        val words=separators.split(normalized).filter{it.isNotBlank()}.distinct()
        return if(words.size>24)listOf("~") else words
    }
    fun encodedTerms(query:String):String=terms(query).let{if(it.isEmpty())"" else it.joinToString(",",postfix=",")}
    fun matches(query:String,vararg titles:String):Boolean{
        val normalized=titles.map(::normalize)
        return terms(query).all{term->normalized.any{it.contains(term)}}
    }
}
