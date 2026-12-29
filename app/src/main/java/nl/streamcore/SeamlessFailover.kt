package nl.streamcore

import androidx.media3.common.PlaybackException
import kotlin.math.abs
import kotlinx.coroutines.*

/** Conservative failure classification; generic I/O, authorization, security and decoder errors stop. */
internal fun recoverableStreamFailure(code:Int,httpStatus:Int?=null,securityFailure:Boolean=false):Boolean {
    if(securityFailure)return false
    if(httpStatus!=null)return httpStatus==408 || httpStatus in setOf(500,502,503,504)
    return code==2001 || code==2002 || decoderTaken(code)
}

/** Android took the decoder back for something else. That says nothing about the stream; asking again gives a new one. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun decoderTaken(code:Int)=code==PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED

internal class StreamPolicyException:java.io.IOException(tr("HTTP niet toegestaan"))

internal data class FailoverOffer(val media:Media,val position:Long,val duration:Long,
    val automatic:Boolean,val sourceName:String)
internal data class PendingFailover(val original:Media,val offer:FailoverOffer,val released:Boolean=false)

private val editionHint=Regex("""(?i)\b(director.?s cut|extended|uncut|unrated|theatrical|redux|remaster(?:ed)?|special edition|alternate cut)\b""")

/** Equal observed duration is a conservative compatibility heuristic, not proof of equal edits. */
internal fun compatibleTimeline(position:Long,original:Long,alternative:Long,seekable:Boolean):Boolean =
    seekable && position>=0 && original>0 && alternative>0 && position<minOf(original,alternative) &&
        abs(original-alternative)<=1000L

internal fun candidateAutomatic(reference:Media,version:LocalStreamVersion,position:Long,duration:Long,observed:WatchProgress?):Boolean {
    val candidate=version.media
    if(version.confidence !in setOf(LocalVersionConfidence.CONFIRMED,LocalVersionConfidence.USER_CONFIRMED))return false
    if(reference.identity().year==null || reference.identity().year!=candidate.identity().year)return false
    if(editionHint.containsMatchIn(reference.title) || editionHint.containsMatchIn(candidate.title))return false
    return observed?.takeIf{it.matches(candidate)}?.duration?.let{compatibleTimeline(position,duration,it,true)}==true
}
internal fun failoverEligible(reference:Media,version:LocalStreamVersion):Boolean {
    val other=version.media
    val a=reference.identity();val b=other.identity()
    return reference.kind==MediaKind.MOVIE && other.kind==MediaKind.MOVIE &&
        (reference.source!=other.source || reference.id!=other.id) &&
        reference.url!=other.url && !version.outsideFilters &&
        version.confidence in setOf(LocalVersionConfidence.CONFIRMED,LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.POSTER_CONFIRMED) &&
        a.key.isNotBlank() && a.key==b.key && !a.conflict && !b.conflict &&
        (a.year==null || b.year==null || a.year==b.year)
}


// Account status only, after old player release; no media connection or speculative probes.
internal suspend fun checkedFailoverAccount(source:Source):Account?=withTimeoutOrNull(12000L){
    coroutineScope {
        val provider=Provider()
        val cancel=launch(start=CoroutineStart.UNDISPATCHED){try{awaitCancellation()}finally{provider.cancelRequests()}}
        try{runInterruptible(Dispatchers.IO){provider.account(source)}}finally{cancel.cancel()}
    }
}
