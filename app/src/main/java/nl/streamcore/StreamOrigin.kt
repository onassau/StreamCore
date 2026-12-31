package nl.streamcore

import java.net.URI
import java.util.Locale

internal data class StreamOrigin(val source:String,val providerId:String?,val localRef:String,val url:String)

/** Display only the origin, not userinfo, path, query, fragment or redirect location. */
internal fun safeStreamOrigin(raw:String):String {
    val uri=runCatching{URI(raw)}.getOrNull() ?: return tr("Onbekend")
    val scheme=uri.scheme?.lowercase(Locale.ROOT) ?: return tr("Onbekend")
    val host=uri.host ?: return tr("Onbekend")
    if(scheme !in setOf("http","https"))return tr("Onbekend")
    return scheme+"://"+host+(if(uri.port>=0)":"+uri.port else "")+"/…"
}

/** A numeric Xtream ID is shown only when it exactly reproduces the imported physical key. */
internal fun streamOrigin(media:Media,source:Source?):StreamOrigin {
    val last=runCatching{URI(media.url).path.substringAfterLast('/').substringBeforeLast('.')}.getOrNull()
    val providerId=last?.takeIf{it.matches(Regex("[0-9]{1,20}")) && media.id==
        stableId(media.source,if(media.kind==MediaKind.EPISODE)"episode" else media.kind.name,it)}
    val local=if(media.id.matches(Regex("[0-9a-fA-F]{16,64}")))media.id.take(16) else stableId("local-reference",media.source,media.kind.name,media.id).take(16)
    return StreamOrigin(source?.let{it.name+" · "+it.kind.name} ?: tr("Onbekend"),providerId,local,safeStreamOrigin(media.url))
}


/** Exact local endpoint comparison: no normalization of credentials, path or query. */
internal fun streamUrlComparison(first:String,second:String):Boolean? =
    if(safeStreamOrigin(first)==tr("Onbekend") || safeStreamOrigin(second)==tr("Onbekend"))null else first==second

internal fun streamUrlComparisonLabel(first:String,second:String):String=when(streamUrlComparison(first,second)){
    true->tr("Exact dezelfde stream-URL")
    false->if(streamFile(first)?.let{a->streamFile(second)?.let{a.same(it,MediaKind.MOVIE)}}==true)tr("Dezelfde stream via een ander account") else tr("Verschillende stream-URL's")
    null->tr("Stream-URL niet vergelijkbaar")
}
