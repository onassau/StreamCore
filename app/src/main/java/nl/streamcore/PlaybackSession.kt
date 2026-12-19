package nl.streamcore

/** Per-player state. Ignore startup, seeking and short interruptions. */
internal class PlaybackSession(val start:Long=System.currentTimeMillis()){
    private var playingSince:Long?=null
    private var bufferSince:Long?=null
    private var lastSeek:Long?=null
    private var recorded:PlaybackOutcome?=null

    fun started(now:Long){playingSince=now;bufferSince=null}
    fun buffer(now:Long){if(playingSince!=null)bufferSince=now}
    fun seek(now:Long){lastSeek=now;bufferSince=null}
    fun isStall(now:Long):Boolean{
        val buffer=bufferSince ?: return false
        return now-buffer>=2500 && lastSeek?.let{buffer-it>2500}!=false
    }
    fun accept(result:PlaybackOutcome):Boolean{
        if(recorded?.let{it.ordinal>=result.ordinal}==true)return false
        recorded=result
        return true
    }
}
