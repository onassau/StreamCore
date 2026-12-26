package nl.streamcore

/** Local profile context; no peer, transport or login implies authority over it. */
data class ProfileContext(val id:String){
    init { require(id.isNotBlank()) }
    companion object { val LOCAL=ProfileContext(DEFAULT_WATCH_PROFILE) }
}

/** Local physical address, not playable authorization or a cross-device identifier. */
data class LibraryMediaRef(val source:String,val kind:String,val id:String){
    companion object {
        fun from(media:Media)=LibraryMediaRef(media.source,media.kind.name,media.id)
    }
}

enum class LibraryCollection { FAVORITE, WATCHLIST }

/** Local gating shared by direct, checked and alternative playback paths. */
internal fun corePlaybackBlock(media:Media,source:Source?,account:Account?,now:Long):String? {
    if(source==null || !source.enabled || source.id!=media.source)return tr("Bron niet beschikbaar.")
    if(media.kind!=MediaKind.SERIES && runCatching{validateUrl(media.url,source.allowHttp)}.isFailure)return tr("Onveilige of ongeldige stream-URL")
    return accountBlock(account,now)
}
