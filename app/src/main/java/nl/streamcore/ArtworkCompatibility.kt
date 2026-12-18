package nl.streamcore

import okhttp3.HttpUrl

/** Only explicitly supplied provider URLs; no guessing URLs or metadata lookup. */
internal val movieArtworkFields=listOf("stream_icon","cover","movie_image","cover_big","poster","poster_url")

private fun validArtwork(raw:String,allowHttp:Boolean):String? =
    raw.trim().takeIf{it.isNotBlank() && it.length<=4096}
        ?.let{runCatching{validateUrl(it,allowHttp).toASCIIString()}.getOrNull()}

internal fun movieArtwork(row:Map<String,String>,allowHttp:Boolean):List<String> =
    movieArtworkFields.asSequence().mapNotNull{row[it]}
        .mapNotNull{validArtwork(it,allowHttp)}.distinct().take(3).toList()

internal fun artworkUrls(media:Media,source:Source?):List<String> {
    if(source==null || !source.enabled || source.id!=media.source)return emptyList()
    val candidates=listOf(media.logo) + if(media.kind==MediaKind.MOVIE) media.artworkAlternatives else emptyList()
    return candidates.asSequence().mapNotNull{validArtwork(it,source.allowHttp)}.distinct().take(3).toList()
}

/** Redirects stay on the original scheme, host and port; never follow another origin. */
internal fun artworkRedirect(origin:HttpUrl,current:HttpUrl,location:String?):HttpUrl? {
    val target=location?.takeIf{it.isNotBlank() && it.length<=4096}?.let{current.resolve(it)} ?: return null
    if(target.scheme!=origin.scheme || target.host!=origin.host || target.port!=origin.port)return null
    if(target.encodedUsername.isNotEmpty() || target.encodedPassword.isNotEmpty() || target.fragment!=null)return null
    return target.takeIf{runCatching{validateUrl(it.toString(),origin.scheme=="http")}.isSuccess}
}
