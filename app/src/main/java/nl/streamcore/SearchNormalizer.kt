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
}
