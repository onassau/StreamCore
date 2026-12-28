package nl.streamcore

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Why a title is proposed for a journey. */
internal enum class FillWhy{HERE,NEXT,WATCHLIST,FAVORITE}
internal data class FillTitle(val media:Media,val series:Media?,val why:FillWhy,val minutes:Int,val exact:Boolean){val id get()=offlineId(media)}

/** Close enough: a journey is not planned to the minute. */
private const val SLACK=20
/** Turn by turn from every list, so that no single series fills the journey, until the watching time covers it. */
internal fun fillTrip(lists:List<List<FillTitle>>,minutes:Int):List<FillTitle>{
    val rest=lists.map{it.toMutableList()};val chosen=mutableListOf<FillTitle>();val ids=mutableSetOf<String>();val films=mutableSetOf<String>()
    var left=minutes
    // The same film of another source is still the same film.
    fun fresh(t:FillTitle)=t.id !in ids && (t.media.kind!=MediaKind.MOVIE || filmKey(t.media) !in films)
    fun take(t:FillTitle){chosen+=t;ids+=t.id;if(t.media.kind==MediaKind.MOVIE)films+=filmKey(t.media);left-=t.minutes}
    while(left>0 && rest.any{it.isNotEmpty()})for(list in rest){
        if(left<=0)break
        while(list.isNotEmpty()){val t=list.removeAt(0);if(fresh(t) && t.minutes<=left+SLACK){take(t);break}}
    }
    // Nothing fits any more but there is time left: the shortest that remains is better than an empty hour.
    if(left>SLACK)lists.flatten().filter(::fresh).minByOrNull{it.minutes}?.let(::take)
    return chosen
}
private fun filmKey(m:Media)=m.identity().let{it.key+":"+(it.year ?: "")}

/** Whether a title can be heard in [wish]; null when its languages are not known. */
internal fun offlineSpeaks(audio:List<String>?,wish:String):Boolean?{
    if(wish.isBlank())return true
    val known=audio.orEmpty().map(::baseLanguage)
    return when{baseLanguage(wish) in known->true;known.isEmpty() || "und" in known->null;else->false}
}
/** The sound that titles should have: that of the journey, otherwise the choice at the player. */
internal fun offlineLanguage(context:Context,profile:ProfileContext,trip:OfflineTrip?):String=
    trip?.takeIf{!it.over(System.currentTimeMillis())}?.language?.takeIf{it.isNotBlank()} ?: playbackPreferences(context,profile).audio.takeIf{it!="original" && it!="off"}.orEmpty()

/** The languages of a stream, remembered or read from its first part. Never while its account is in use. */
internal suspend fun offlineAudio(context:Context,media:Media,source:Source):List<String>?=withContext(Dispatchers.IO){
    val store=Store(context)
    store.readStreamTracks(listOf(media)).values.firstOrNull()?.let{return@withContext it.audio}
    val prefs=MetadataPreferences(context)
    if(!prefs.inspection() || OfflineShelf.busy(source))return@withContext null
    val found=try{MkvInspection.inspect(media,source,prefs.manualHeaderKiB(),prefs.learnedHeaderKiB())}catch(e:CancellationException){throw e}catch(_:Exception){return@withContext null}
    found.tracks?.also{store.saveStreamTracks(media,it);prefs.recordHeaderBytes(found.requiredBytes)}?.audio
}
/** The first confirmed version of the same film that is known to speak [wish]. */
internal suspend fun offlineSpeaking(context:Context,engine:CatalogEngine,media:Media,sources:List<Source>,wish:String):Media?{
    val versions=withContext(Dispatchers.IO){ProgressiveIdentityIndex(engine.db,MetadataCacheDb.get(context),engine.crypto){ResourcePreferences(context).posterMode()}.candidatesFor(media,sources.map{it.id})}
        .filter{v->v.confidence in setOf(LocalVersionConfidence.CONFIRMED,LocalVersionConfidence.USER_CONFIRMED,LocalVersionConfidence.POSTER_CONFIRMED) && !v.media.hls && playableDetailSource(v.media,sources.find{it.id==v.media.source})}
    for(v in versions.take(8)){val source=sources.first{it.id==v.media.source};if(offlineSpeaks(offlineAudio(context,v.media,source),wish)==true)return v.media}
    return null
}
/** The length that a description gives, without asking anybody. */
internal suspend fun knownMinutes(context:Context,media:Media):Int?=if(media.kind!=MediaKind.MOVIE || !media.hasDetails())null else withContext(Dispatchers.IO){
    try{MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto()).read(metadataCacheKey(media,MetadataPreferences(context).language()))?.details?.runtime?.takeIf{it in 1..600}}
    catch(e:CancellationException){throw e}catch(_:Exception){null}
}
