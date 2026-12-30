package nl.streamcore

import java.text.Normalizer
import java.util.Locale

/** Compact, accent-insensitive comparison without changing the displayed provider title. */
object SearchNormalizer {
    private val marks=Regex("\\p{M}+")
    private val separators=Regex("[^\\p{L}\\p{N}]+")
    fun normalize(text:String):String=plain(text) ?: normalizeAny(text)
    /** The same for a text of ordinary letters only, as most titles are, in one pass. */
    private fun plain(text:String):String?{
        val out=StringBuilder(text.length+4)
        for(c in text)when(c){
            in 'a'..'z',in '0'..'9'->out.append(c)
            in 'A'..'Z'->out.append(c+32)
            '&'->out.append("and")
            else->if(c.code>=128)return null
        }
        return out.toString()
    }
    internal fun normalizeAny(text:String):String =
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
