package nl.streamcore

/** One guide refresh after the channels: not twice, and not after a trial portion. */
internal fun guideFollows(selection:SyncSelection,channels:Boolean,wanted:Boolean)=wanted && channels && !selection.epg && !selection.portion
/** Stable WorkManager bitmask; old queued requests keep their original guide-only behavior. */
data class SyncSelection(val mask:Int,val portion:Boolean=false) {
    init { require(mask in 1..15) }
    val mediaKinds:List<MediaKind> get()=listOf(MediaKind.TV to TV,MediaKind.MOVIE to MOVIES,MediaKind.SERIES to SERIES).filter{mask and it.second!=0}.map{it.first}
    val catalogKinds:List<String> get()=mediaKinds.flatMap{if(it==MediaKind.SERIES)listOf(it.name,MediaKind.EPISODE.name) else listOf(it.name)}
    val epg:Boolean get()=mask and EPG!=0
    companion object {
        const val PORTION_SIZE=500
        const val TV=1
        const val MOVIES=2
        const val SERIES=4
        const val EPG=8
        const val CATALOG=TV or MOVIES or SERIES
        fun legacy(guide:Boolean)=SyncSelection(if(guide)EPG else CATALOG)
        fun fromInput(mask:Int?,guide:Boolean):SyncSelection=if(mask==null)legacy(guide) else SyncSelection(mask)
    }
}
