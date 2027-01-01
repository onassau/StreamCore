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
    /** The words of a name with one space between them: "L’Été & moi" is "l ete and moi". Word for word what [terms] makes of a question. */
    fun words(text:String):String{
        val out=StringBuilder(text.length+4);var gap=false
        fun put(s:String){if(gap && out.isNotEmpty())out.append(' ');gap=false;out.append(s)}
        for(c in text)when(c){
            in 'a'..'z',in '0'..'9'->{if(gap){if(out.isNotEmpty())out.append(' ');gap=false};out.append(c)}
            in 'A'..'Z'->{if(gap){if(out.isNotEmpty())out.append(' ');gap=false};out.append(c+32)}
            '&'->{gap=true;put("and");gap=true}
            else->{if(c.code>=128)return wordsOfAny(text);gap=true}
        }
        return out.toString()
    }
    internal fun wordsOfAny(text:String):String=separators.split(marks.replace(Normalizer.normalize(text,Normalizer.Form.NFKD),"")
        .lowercase(Locale.ROOT).replace("&"," and ")).filter{it.isNotBlank()}.joinToString(" ")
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
