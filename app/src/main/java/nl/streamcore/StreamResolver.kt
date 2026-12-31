package nl.streamcore

import java.util.Locale

internal enum class PlaybackProfile(private val nl:String) {
    BALANCED("Gebalanceerd"), QUALITY("Beeldkwaliteit"), ECONOMY("Databesparing");
    val label get()=tr(nl)
}

internal data class PlaybackPreferences(
    val profile:PlaybackProfile=PlaybackProfile.BALANCED,
    val audio:String="", val subtitles:String="", val hdrDisplay:Boolean?=null,
    val audio2:String="", val subtitles2:String="", val original:String?=null
)

internal enum class PlaybackOutcome { SMOOTH, STALLED, FAILED, DECODER }
internal data class PlaybackSample(
    val key:String, val provider:String, val time:Long, val outcome:PlaybackOutcome, val bandwidth:Long=0
)
internal fun providerSampleKey(id:String)=stableId("playback-source-v1",id)
internal data class PlaybackEvidence(
    val tracks:Map<String,StreamTrackSnapshot> = emptyMap(),
    val samples:List<PlaybackSample> = emptyList()
)

internal data class StreamRank(
    val media:Media, val score:Int?, val reasons:List<String>, val blocked:String?=null,
    val recommended:Boolean=false,val preferenceTier:Int=0,val decoderProblem:Boolean=false
)
internal fun accountBlock(account:Account?,now:Long):String? {
    if(account==null)return null
    if(account.expiry!=null && account.expiry in 1..now)return tr("Abonnement verlopen. Ververs de bron.")
    if(now-account.checked !in 0L until 60_000L)return null
    if(account.status.trim().lowercase(Locale.ROOT) in setOf("banned","disabled","expired","inactive","blocked"))
        return tr("Account niet actief. Ververs de bron.")
    if(account.maximum!=null && account.maximum>0 && account.active!=null && account.active>=account.maximum)
        return tr("Alle providerconnecties zijn momenteel bezet. Probeer opnieuw na verversen.")
    return null
}

private val qualityTag=Regex("""(?i)(?<![\p{L}\d])(4k|uhd|2160p|1080p|720p|480p)(?![\p{L}\d])""")
private fun advertisedHeight(title:String):Int {
    val tag=qualityTag.find(title)?.value?.lowercase(Locale.ROOT) ?: return 0
    return if(tag=="4k" || tag=="uhd")2160 else tag.removeSuffix("p").toIntOrNull() ?: 0
}

internal fun baseLanguage(tag:String):String {
    val language=normalizeTrackLanguageTag(tag).substringBefore('-')
    return when(language) {
        "nld","dut"->"nl"
        "eng"->"en"
        "deu","ger"->"de"
        "fra","fre"->"fr"
        "spa"->"es"
        "ita"->"it"
        "por"->"pt"
        "tur"->"tr"
        "ara"->"ar"
        else->language
    }
}

/** Suitability points, never a confidence percentage. PMII decides identity before we rank. */
internal fun rankStreams(
    versions:List<LocalStreamVersion>, sources:List<Source>, accounts:Map<String,Snapshot>,
    positions:Map<String,Long>, preferences:PlaybackPreferences, evidence:PlaybackEvidence, now:Long
):List<StreamRank> {
    val visible=sources.filter{it.enabled}.associateBy{it.id}
    val samples=evidence.samples.filter{now-it.time in 0L until 7*86_400_000L}
    val last=samples.groupBy{it.key}.mapValues{(_,rows)->rows.maxBy{it.time}}
    val providers=samples.filter{it.outcome!=PlaybackOutcome.DECODER}.groupBy{it.provider}
    val network=samples.filter{it.bandwidth>0 && now-it.time<120_000L}.maxByOrNull{it.time}?.bandwidth
    val current=versions.singleOrNull{it.confidence==LocalVersionConfidence.CURRENT}?.media ?: return emptyList()
    if(current.kind!=MediaKind.MOVIE)return emptyList()
    val identity=current.identity()
    val ranks=versions.mapNotNull{version->
        val m=version.media
        if(m.kind!=MediaKind.MOVIE || version.outsideFilters || !playableDetailSource(m,visible[m.source]))return@mapNotNull null
        if(version.confidence !in setOf(LocalVersionConfidence.CURRENT,LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.CONFIRMED,LocalVersionConfidence.POSTER_CONFIRMED))
            return@mapNotNull null
        if(version.confidence!=LocalVersionConfidence.CURRENT){
            val other=m.identity()
            if(identity.key.isBlank() || (identity.key!=other.key && !version.canonicalPeer) || identity.conflict || other.conflict ||
                (identity.year!=null && other.year!=null && identity.year!=other.year))return@mapNotNull null
        }
        accountBlock(accounts[m.source]?.account,now)?.let{return@mapNotNull StreamRank(m,null,emptyList(),it)}
        val key=streamTrackKey(m)
        val track=evidence.tracks[key]?.takeIf{it.fresh(now)}
        val history=last[key]
        val reasons=mutableListOf<String>()
        var points=50
        var required=0
        var matched=0
        val claims=providerTitle(m.title,m.group).claims
        val audioClaims=claims.filter{it.kind==ProviderLanguageKind.AUDIO}.map{it.language}
        val subClaims=claims.filter{it.kind in setOf(ProviderLanguageKind.SUBTITLE,ProviderLanguageKind.BURNED_IN)}.map{it.language}
        fun weigh(first:String,second:String,values:List<String>?,claimed:List<String>,label:String,weight:Int) {
            val wanted=listOf(first,second).map{if(it=="original")preferences.original.orEmpty() else it}.map{if(it.isBlank())"" else baseLanguage(it)}
            if(wanted.all{it.isBlank() || it=="und"})return
            required++
            val known=(values ?: claimed).map(::baseLanguage)
            if(known.isEmpty() && values==null)return
            val index=wanted.indexOfFirst{it.isNotBlank() && it!="und" && it in known}
            if(index>=0){
                matched++
                points+=if(values==null)weight/2 else if(index==0)weight else weight/2
                reasons+="$label "+wanted[index].uppercase(Locale.ROOT)+if(values==null)" (provider)" else ""
            }else if("und" !in known && !(first=="original" && preferences.original==null)){
                points-=weight/2
                reasons+="$label "+wanted.filter{it.isNotBlank() && it!="und"}.joinToString("/").uppercase(Locale.ROOT)+if(values==null)tr(" niet vermeld (provider)") else tr(" niet gezien")
            }
        }
        weigh(preferences.audio,preferences.audio2,track?.audio,audioClaims,tr("Audio"),16)
        weigh(preferences.subtitles,preferences.subtitles2,track?.subtitles,subClaims,tr("Ondertiteling"),10)
        if(track!=null){
            val extra=(track.audio.map(::baseLanguage).filter{it!="und"}.distinct().size-1).coerceAtLeast(0)+
                (track.subtitles.map(::baseLanguage).filter{it!="und"}.distinct().size-1).coerceAtLeast(0)
            if(extra>0){points+=extra.coerceAtMost(6);reasons+=tr("Extra taalkeuze")}
        }
        if((positions[m.id] ?: 0)>0){
            points+=15
            reasons+=tr("Verder kijken")
        }
        val measured=track?.height ?: 0
        val height=measured.takeIf{it>0} ?: advertisedHeight(m.title)
        if(height>0){
            val level=when{height>=2000->4;height>=1000->3;height>=700->2;else->1}
            val bonus=when(preferences.profile){
                PlaybackProfile.QUALITY->level*5
                PlaybackProfile.BALANCED->level*2
                PlaybackProfile.ECONOMY->(3-level)*6
            }
            points+=if(measured>0)bonus else bonus/2
            reasons+="${height}p"+if(measured==0)tr(" volgens titel") else ""
        }
        if(track!=null){
            if(track.hdr){
                points+=when(preferences.hdrDisplay){true->3;false->-6;null->0}
                reasons+=if(preferences.hdrDisplay==false)tr("HDR op SDR-scherm") else "HDR"
            }
            if(track.codec.isNotBlank()){
                val channels=when(track.channels){2->"stereo";6->"5.1";8->"7.1";else->""}
                reasons+=listOf(track.codec,channels).filter(String::isNotEmpty).joinToString(" ")
                if(track.supported==true)points+=if(track.channels>=6 && preferences.profile==PlaybackProfile.QUALITY)4 else 2
            }
            if(track.bitrate>0){
                if(preferences.profile==PlaybackProfile.ECONOMY)points-=(track.bitrate/1_000_000).coerceAtMost(12)
                if(network!=null && track.bitrate*13L>network*10L){
                    points-=24
                    reasons+=tr("Weinig bandbreedtemarge")
                }
            }
        }
        val sourceHistory=providers[providerSampleKey(m.source)].orEmpty().filter{it.key!=key}
            .sortedByDescending{it.time}.take(12)
        if(sourceHistory.size>=2){
            val good=sourceHistory.count{it.outcome==PlaybackOutcome.SMOOTH}
            val adjustment=good*12/sourceHistory.size-6
            points+=adjustment
            if(adjustment>=4)reasons+=tr("Bron eerder stabiel")
            if(adjustment<=-4)reasons+=tr("Bron eerder instabiel")
        }
        when(history?.outcome){
            PlaybackOutcome.SMOOTH->{points+=8;reasons+=tr("Eerder soepel gestart")}
            PlaybackOutcome.STALLED->{points-=14;reasons+=tr("Eerder gebufferd")}
            PlaybackOutcome.FAILED->{points-=32;reasons+=tr("Eerdere afspeelfout")}
            else->Unit
        }
        if(track?.supported==false || history?.outcome==PlaybackOutcome.DECODER){
            points-=65
            reasons+=tr("Decoderprobleem op dit toestel")
        }
        if(reasons.isEmpty())reasons+=tr("Nog geen gegevens · neutrale start")
        StreamRank(m,points.coerceIn(0,100),reasons,preferenceTier=if(required>0 && matched==required)1 else 0,decoderProblem=track?.supported==false || history?.outcome==PlaybackOutcome.DECODER)
    }.sortedWith(compareByDescending<StreamRank>{it.score!=null}.thenBy{it.decoderProblem}.thenByDescending{it.preferenceTier}.thenByDescending{it.score ?: -1}
        .thenByDescending{it.media.source==current.source && it.media.id==current.id}
        .thenBy{it.media.source}.thenBy{it.media.id})
    val top=ranks.firstOrNull()?.score
    return ranks.mapIndexed{i,r->
        if(i==0 && r.score!=null)r.copy(recommended=true)
        else if(top!=null && r.score!=null && r.score>=top && (r.preferenceTier<ranks.first().preferenceTier || r.decoderProblem && !ranks.first().decoderProblem))
            r.copy(score=(top-1).coerceAtLeast(0)) else r
    }
}
