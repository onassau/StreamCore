package nl.streamcore

import java.text.Normalizer
import java.util.Locale

/** Classifies provider-defined labels, not the language or origin of individual media. */
object RegionClassifier {
    private val isoCountries=Locale.getISOCountries().toSet()
    private val titleCodes=(Locale.getISOLanguages().toList()+isoCountries+
        listOf("UK","ENG","NLD","DUT","GER","DEU","FRE","FRA","SPA","POR","ITA","RUS","ARA","TUR","POL","MULTI","DUAL")).map{it.uppercase(Locale.ROOT)}.toSet()
    /** Strict title-tag vocabulary; category classification remains unchanged. */
    internal fun isTitleTag(value:String):Boolean{
        val code=value.uppercase(Locale.ROOT).replace('_','-')
        return code.substringBefore('-') in titleCodes && ('-' !in code || code.substringAfter('-') in titleCodes)
    }
    private val codes=isoCountries+"XK"
    private val aliases=mapOf(
        "NL" to listOf("NL","NLD","NETHERLANDS","HOLLAND","NEDERLAND"),
        "BE" to listOf("BE","BEL","BELGIUM","BELGIE","BELGIË","BELGIQUE"),
        "DE" to listOf("DE","DEU","GER","GERMANY","DEUTSCHLAND"),
        "FR" to listOf("FR","FRA","FRANCE"),
        "GB" to listOf("UK","GB","GBR","UNITED KINGDOM","GREAT BRITAIN"),
        "IE" to listOf("IE","IRL","IRELAND"),
        "US" to listOf("US","USA","UNITED STATES"),
        "ES" to listOf("ES","ESP","SPAIN","ESPAÑA"),
        "IT" to listOf("IT","ITA","ITALY","ITALIA"),
        "PT" to listOf("PT","PRT","PORTUGAL"),
        "TR" to listOf("TR","TUR","TURKEY","TÜRKİYE"),
        "PL" to listOf("PL","POL","POLAND","POLSKA"),
        "EN" to listOf("EN","ENG","ENGLISH"),
        "MULTI" to listOf("MULTI","MULTILINGUAL","MULTI LANGUAGE","MULTI-LANGUAGE","MULTI AUDIO"),
        "INT" to listOf("INT","WORLD","INTERNATIONAL","GLOBAL"),
        "ADULT" to listOf("FOR ADULTS","ADULT","ADULTS","XXX","18+","ADULT CONTENT","18 PLUS"),
        "AR_LABEL" to listOf("AR","ARABIC","ARAB"),
        "LATAM" to listOf("LATAM","LATINO","LATIN AMERICA"),
        "MENA" to listOf("MENA"),
        "NORDIC" to listOf("NORDIC","SCANDINAVIA")
    ).flatMap{(code,names)->names.map{it to code}}.toMap()
    private val formatChars=Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u206F\\uFEFF]")
    private val spaces=Regex("[\\p{Z}\\s]+")
    private val delimiters=Regex("[|│┃｜¦❘∣:»•]|\\s+[-–—]\\s+")
    private val bracket=Regex("^[\\[(]([^\\])]+)[\\])]")
    private val compactDash=Regex("^([A-Z]{2,3})[-–—]\\s*(.+)$")
    fun classify(category:String):String {
        val normalized=spaces.replace(formatChars.replace(Normalizer.normalize(category,Normalizer.Form.NFKC),"")," ").trim().uppercase(Locale.ROOT)
        if(normalized.isEmpty())return "UNKNOWN"
        val token=bracket.find(normalized)?.groupValues?.get(1)?.trim()
            ?: delimiters.split(normalized,limit=2).first().trim().let{first->
                if(first==normalized)compactDash.matchEntire(first)?.groupValues?.get(1) ?: first else first
            }
        return aliases[token] ?: token.takeIf{it in codes} ?: "UNKNOWN"
    }
}
