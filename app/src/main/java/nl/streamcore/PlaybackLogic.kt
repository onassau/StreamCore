package nl.streamcore

import java.util.Locale
import kotlin.math.abs

enum class GestureZone { BRIGHTNESS, SEEK, VOLUME }
fun gestureZone(x:Float,width:Float):GestureZone = when {
    width<=0f -> GestureZone.SEEK
    x<width*0.25f -> GestureZone.BRIGHTNESS
    x>=width*0.75f -> GestureZone.VOLUME
    else -> GestureZone.SEEK
}
fun adjustedLevel(initial:Float,dy:Float,height:Float):Float =
    if(height<=0f) initial.coerceIn(0f,1f) else (initial-dy/height).coerceIn(0f,1f)
fun seekTarget(position:Long,delta:Long,duration:Long,seekable:Boolean):Long? {
    if(!seekable || duration<=0L) return null
    val current=position.coerceIn(0L,duration)
    return if(delta>=0L) current+delta.coerceAtMost(duration-current) else current+delta.coerceAtLeast(-current)
}
fun horizontalSeekDelta(dx:Float,width:Float):Long =
    if(width<=0f) 0 else (dx/width*120000f).coerceIn(-120000f,120000f).toLong()
fun retryablePlaybackError(code:Int):Boolean = code==2001 || code==2002 || code==2000
fun retryDelayMillis(attempt:Int):Long? = when(attempt) { 0->1000L; 1->2000L; 2->4000L; else->null }
fun trackLanguage(language:String?):String {
    val tag=language?.trim().orEmpty()
    if(tag.isBlank() || tag.equals("und",true)) return "Onbekende taal"
    val loc=Locale.forLanguageTag(tag)
    return loc.getDisplayLanguage(Locale.forLanguageTag("nl")).ifBlank{tag}
}
fun trackTitle(language:String?,ordinal:Int,label:String?,forced:Boolean,sdh:Boolean,channels:Int):String =
    listOfNotNull(trackLanguage(language)+" · Track "+ordinal,label?.takeIf{it.isNotBlank()},if(forced)"Forced" else null,if(sdh)"SDH / CC" else null,when(channels){1->"Mono";2->"Stereo";6->"5.1";8->"7.1";else->null}).joinToString(" · ")
fun followingEpisode(current:Media,episodes:List<Media>):Media? {
    if(current.kind!=MediaKind.EPISODE || current.seriesId.isBlank()) return null
    val ordered=episodes.filter{it.source==current.source && it.seriesId==current.seriesId && it.kind==MediaKind.EPISODE}
        .distinctBy{it.id}.sortedWith(compareBy<Media>{it.season}.thenBy{it.episode}.thenBy{it.title}.thenBy{it.id})
    val index=ordered.indexOfFirst{it.id==current.id}
    return if(index<0) null else ordered.getOrNull(index+1)
}
fun playbackClock(ms:Long):String {
    val seconds=ms.coerceAtLeast(0L)/1000L
    return if(seconds>=3600) String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,(seconds/60)%60,seconds%60)
    else String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60)
}

/** Landscape is always immersive; portrait fullscreen is explicitly requested. */
fun playerFullscreen(landscape:Boolean,portraitFullscreen:Boolean):Boolean = landscape || portraitFullscreen
