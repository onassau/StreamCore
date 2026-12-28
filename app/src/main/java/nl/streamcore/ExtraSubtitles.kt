package nl.streamcore

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.streamcore.ipc.*
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** Where a language has no country of its own, the one where most people expect it. Only for the little flag. */
private val flagCountries=mapOf("nl" to "NL","en" to "GB","de" to "DE","fr" to "FR","es" to "ES","it" to "IT","pt" to "PT","pt-BR" to "BR","tr" to "TR","ar" to "SA","pl" to "PL","ru" to "RU",
    "uk" to "UA","sv" to "SE","da" to "DK","no" to "NO","fi" to "FI","cs" to "CZ","sk" to "SK","hu" to "HU","ro" to "RO","bg" to "BG","el" to "GR","hr" to "HR","sr" to "RS","sl" to "SI",
    "et" to "EE","lv" to "LV","lt" to "LT","is" to "IS","he" to "IL","fa" to "IR","hi" to "IN","id" to "ID","vi" to "VN","th" to "TH","ko" to "KR","ja" to "JP","zh" to "CN")
/** Everything that can be searched for; the first ones are those of the language settings. */
internal val subtitleLanguages=flagCountries.keys.toList()
/** Tracks name a language in several ways; a country only counts where it is another translation. */
internal fun subtitleLanguage(tag:String?):String?{
    val clean=tag?.trim().orEmpty();if(clean.isEmpty())return null
    if(clean.equals("pt-BR",true))return "pt-BR"
    return when(val base=baseLanguage(clean)){"nb","nn","nob","nno","nor"->"no";"iw","heb"->"he";"in","ind"->"id";else->base.takeIf{it in flagCountries} ?:
        Locale.getISOLanguages().firstOrNull{l->runCatching{Locale(l).isO3Language}.getOrNull()==base}?.let{if(it=="nb" || it=="nn")"no" else it} ?: base}
}
internal fun languageFlag(tag:String?):String?=flagCountries[subtitleLanguage(tag)]?.map{Character.toChars(0x1F1E6+(it-'A')).concatToString()}?.joinToString("")
internal fun subtitleLanguageName(tag:String):String=when(tag){
    "pt-BR"->tr("Portugees (Brazilië)")
    else->Locale.forLanguageTag(tag).getDisplayLanguage(AppLanguage.locale).ifBlank{tag}.replaceFirstChar{it.titlecase(AppLanguage.locale)}
}
/** A label with the flag in front, when there is one. */
internal fun flagged(tag:String?,label:String)=languageFlag(tag)?.let{"$it $label"} ?: label

/** Fetched subtitles, chosen for one title. [chosen]: picked by hand, so it stays when the preferred language changes. */
internal data class ExtraSubtitle(val language:String,val source:String,val release:String,val hearing:Boolean,val machine:Boolean,val cues:List<SubtitleCue>,val delay:Long=0L,val chosen:Boolean=true){
    fun title()=(listOf(flagged(language,subtitleLanguageName(language)))+listOfNotNull(source.takeIf{it.isNotBlank()},if(hearing)"SDH / CC" else null,if(machine)tr("machinevertaling") else null)).joinToString(" · ")
    override fun toString()="ExtraSubtitle($language)"
}
/** What to do with a title that was played before. [OFF]: no fetched subtitles, on purpose. */
internal sealed interface KeptSubtitle{
    data object Off:KeptSubtitle
    data class Text(val subtitle:ExtraSubtitle):KeptSubtitle
}

internal class SubtitlePreferences(context:Context,profile:ProfileContext){
    private val prefs=profilePrefs(context,NAME,profile)
    /** Fetches by itself when the title has no subtitles in the wished language. Does nothing until a source is on in the add-on. */
    var automatic:Boolean
        get()=prefs.getBoolean("automatic",true)
        set(value)=prefs.edit().putBoolean("automatic",value).apply()
    var hearing:Boolean
        get()=prefs.getBoolean("hearing",false)
        set(value)=prefs.edit().putBoolean("hearing",value).apply()
    var machine:Boolean
        get()=prefs.getBoolean("machine",false)
        set(value)=prefs.edit().putBoolean("machine",value).apply()
    var size:Float
        get()=prefs.getFloat("size",1f).takeIf{it in SIZES} ?: 1f
        set(value)=prefs.edit().putFloat("size",value).apply()
    fun order()=prefs.getString("order",null).orEmpty().split(",").filter{SubtitlesWire.sourceId.matches(it)}.distinct().take(16)
    fun reorder(order:List<String>)=prefs.edit().putString("order",order.distinct().take(16).joinToString(",")).apply()
    companion object{const val NAME="extra_subtitles";val SIZES=listOf(.8f,1f,1.35f)}
}
internal fun orderedSubtitleSources(saved:List<String>,sources:List<SubtitleSourceInfo>):List<SubtitleSourceInfo>{
    val byId=sources.associateBy{it.id};return (saved+sources.map{it.id}).distinct().mapNotNull{byId[it]}
}

/** The wished languages in order; without a preference the language of the app. Empty: this profile wants no subtitles. */
internal fun subtitleWish(context:Context,profile:ProfileContext):List<String>{
    if(!languagePreferencesEnabled(context,profile) || profilePrefs(context,"player-preferences",profile).getBoolean("textOff",false))return emptyList()
    val p=playbackPreferences(context,profile)
    return listOf(p.subtitles,p.subtitles2).filter{it.isNotEmpty() && it!="original" && it!="off"}.mapNotNull(::subtitleLanguage).distinct().ifEmpty{listOf(AppLanguage.code)}
}
private fun sameLanguage(a:String?,b:String)=subtitleLanguage(a)?.substringBefore('-')==b.substringBefore('-')
/**
 * True when the title can already be followed: it is spoken in a wished language, or its provider says that it has
 * the subtitles. A bare label such as "NL" proves neither. [audio] is null when the player or TV does not tell.
 */
internal fun alreadyUnderstood(media:Media,wished:List<String>,audio:String?,original:String?):Boolean{
    val spoken=audio?.takeIf{it.isNotBlank() && !it.equals("und",true)}
    if(spoken!=null && wished.any{sameLanguage(spoken,it)})return true
    val claims=providerTitle(media.title,media.group).claims
    fun claimed(vararg kinds:ProviderLanguageKind)=claims.any{c->c.kind in kinds && wished.any{sameLanguage(c.language.lowercase(Locale.ROOT),it)}}
    if(claimed(ProviderLanguageKind.SUBTITLE,ProviderLanguageKind.BURNED_IN))return true
    return spoken==null && (claimed(ProviderLanguageKind.AUDIO) || claims.none{it.kind==ProviderLanguageKind.AUDIO} && original!=null && wished.any{sameLanguage(original,it)})
}

private val releaseWords=Regex("[^a-z0-9]+")
private val pictures=mapOf("2160p" to "2160","4k" to "2160","uhd" to "2160","1080p" to "1080","1080i" to "1080","fhd" to "1080","720p" to "720","480p" to "480")
private val origins=mapOf("web" to "web","webdl" to "web","webrip" to "web","bluray" to "disc","bdrip" to "disc","brrip" to "disc","remux" to "disc","bdremux" to "disc","hdtv" to "tv","pdtv" to "tv","dvdrip" to "dvd","dvd" to "dvd","cam" to "cam","hdcam" to "cam","telesync" to "cam")
private val editions=setOf("extended","unrated","theatrical","remastered","imax","uncut")
/** How well a release fits the name of the stream; subtitles of the same edition usually have the right timing. The name stays in StreamCore. */
internal fun releaseFit(stream:String,release:String):Int{
    fun words(text:String)=text.lowercase(Locale.ROOT).replace("web-dl","webdl").replace("blu-ray","bluray").split(releaseWords).filter{it.isNotEmpty()}
    val a=words(stream);val b=words(release)
    fun shared(kinds:Map<String,String>):Int{val x=a.mapNotNull(kinds::get).toSet();val y=b.mapNotNull(kinds::get).toSet();return when{x.isEmpty() || y.isEmpty()->0;x.any{it in y}->1;else->-1}}
    val cut=a.filter{it in editions}.toSet();val other=b.filter{it in editions}.toSet()
    return shared(origins)*3+shared(pictures)+(if(cut==other)(if(cut.isEmpty())0 else 3) else -2)
}
/** The best one first, for this title and these wishes. */
internal fun rankedSubtitles(offers:List<SubtitleOffer>,languages:List<String>,stream:String,hearing:Boolean,order:List<String>):List<SubtitleOffer> =
    offers.sortedWith(compareBy<SubtitleOffer>{languages.indexOf(it.language).let{i->if(i<0)Int.MAX_VALUE else i}}.thenBy{it.forced}.thenBy{it.machine}.thenBy{it.hearing!=hearing}
        .thenByDescending{releaseFit(stream,it.release)}.thenBy{order.indexOf(it.source).let{i->if(i<0)Int.MAX_VALUE else i}}.thenByDescending{it.downloads ?: 0})
internal data class SubtitleFilter(val withoutHearing:Boolean=false,val machine:Boolean=false,val forcedOnly:Boolean=false,val source:String?=null){
    fun accepts(o:SubtitleOffer)=(!withoutHearing || !o.hearing) && (machine || !o.machine) && (!forcedOnly || o.forced) && (source==null || o.source==source)
}

/** The lines that belong on screen at [at]; [cues] are in order of their start. Lines that overlap are shown together. */
internal fun cuesAt(cues:List<SubtitleCue>,at:Long):List<SubtitleCue>{
    var low=0;var high=cues.size
    while(low<high){val mid=(low+high) ushr 1;if(cues[mid].start<=at)low=mid+1 else high=mid}
    return (maxOf(0,low-6) until low).map(cues::get).filter{at<it.end}
}

/** Fetched subtitles stay on this device, sealed: the choice returns, works without internet and is not fetched twice. */
internal class SubtitleShelf(private val folder:File,private val crypto:CatalogCrypto){
    constructor(context:Context):this(File(context.noBackupFilesDir,"subtitles"),Store(context).catalogCrypto())
    private fun name(profile:ProfileContext,media:Media)=crypto.identityToken("extra-subtitle-v1",profile.id,media.source,media.kind.name,media.id)
    fun read(profile:ProfileContext,media:Media):KeptSubtitle?{
        val name=name(profile,media);val file=File(folder,name);if(!file.isFile)return null
        return try{
            val o=JSONObject(crypto.open("subtitle:$name",file.readBytes()))
            if(o.optBoolean("off"))KeptSubtitle.Off else{
                file.setLastModified(System.currentTimeMillis())
                val cues=SubtitleFile.parse(o.getString("text"));if(cues.isEmpty())return null
                KeptSubtitle.Text(ExtraSubtitle(o.getString("language"),o.getString("source"),o.getString("release"),o.getBoolean("hearing"),o.getBoolean("machine"),cues,o.getLong("delay").coerceIn(-MAX_DELAY,MAX_DELAY),o.getBoolean("chosen")))
            }
        }catch(_:Exception){file.delete();null}
    }
    /** Null: no fetched subtitles for this title, also not by themselves. */
    fun keep(profile:ProfileContext,media:Media,subtitle:ExtraSubtitle?){
        val name=name(profile,media)
        val o=if(subtitle==null)JSONObject().put("off",true) else JSONObject().put("language",subtitle.language).put("source",subtitle.source).put("release",subtitle.release).put("hearing",subtitle.hearing)
            .put("machine",subtitle.machine).put("delay",subtitle.delay).put("chosen",subtitle.chosen).put("text",SubtitleFile.srt(subtitle.cues))
        folder.mkdirs();val part=File(folder,"$name.part")
        part.writeBytes(crypto.seal("subtitle:$name",o.toString()));if(!part.renameTo(File(folder,name)))part.delete()
        folder.listFiles().orEmpty().sortedByDescending{it.lastModified()}.drop(MAX_FILES).forEach{it.delete()}
    }
    fun forget(profile:ProfileContext,media:Media){File(folder,name(profile,media)).delete()}
    fun clear(){folder.listFiles().orEmpty().forEach{it.delete()}}
    companion object{const val MAX_FILES=120;const val MAX_DELAY=60_000L}
}

internal object ExtraSubtitles{
    fun offered(media:Media)=media.kind==MediaKind.MOVIE || media.kind==MediaKind.EPISODE
    suspend fun kept(context:Context,profile:ProfileContext,media:Media):KeptSubtitle?=withContext(Dispatchers.IO){try{SubtitleShelf(context).read(profile,media)}catch(e:CancellationException){throw e}catch(_:Exception){null}}
    suspend fun keep(context:Context,profile:ProfileContext,media:Media,subtitle:ExtraSubtitle?){withContext(Dispatchers.IO){try{SubtitleShelf(context).keep(profile,media,subtitle)}catch(e:CancellationException){throw e}catch(_:Exception){/* Watching goes on; next time it is fetched again. */}}}
    /** Back to what happens by itself for this title. */
    suspend fun forget(context:Context,profile:ProfileContext,media:Media){withContext(Dispatchers.IO){try{SubtitleShelf(context).forget(profile,media)}catch(e:CancellationException){throw e}catch(_:Exception){}}}
    /** An episode is found through its series. */
    private suspend fun title(context:Context,media:Media):Media?=if(media.kind!=MediaKind.EPISODE)media else
        CatalogDb.open(context).catalog().playableRow(media.source,MediaKind.SERIES.name,media.seriesId)?.let(Store(context).catalogCrypto()::media)
    private class Known(val title:Media,val record:MetadataRecord?)
    private suspend fun known(context:Context,media:Media):Known?=withContext(Dispatchers.IO){
        val title=title(context,media) ?: return@withContext null
        val cache=MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto());val key=metadataCacheKey(title,MetadataPreferences(context).language())
        val match=cache.match(key)
        Known(title,cache.read(key)?.takeIf{it.kind==title.kind.name && (match==null || match.sourceYear==title.identity().year)})
    }
    /** What an add-on may know about this title: names, year and number, never the name or address of the stream. */
    suspend fun query(context:Context,media:Media,languages:List<String>):SubtitleQuery?{
        val k=known(context,media) ?: return null;val number=if(media.kind==MediaKind.EPISODE)episodeNumber(media) else null
        // The identifier goes only as part of its own namespace, so another extension cannot mistake it.
        val own=k.record?.takeIf{SubtitlesWire.externalId.matches(it.externalId) && SubtitlesWire.externalId.matches(it.provider)}
        return SubtitleQuery(trailerTitles(k.title,k.record).map{t->t.filterNot{it.isISOControl()}.take(200)}.filter{it.isNotBlank()}.take(SubtitlesWire.MAX_TITLES),media.kind.name,k.record?.year ?: k.title.identity().year,number?.season,number?.episode,
            languages.take(SubtitlesWire.MAX_LANGUAGES),own?.provider.orEmpty(),own?.externalId.orEmpty()).takeIf{it.valid()}
    }
    /**
     * Subtitles without a question: what this title had before, and otherwise the best of the sources that are on.
     * [audio] is the language of the sound, as far as known. Null: there is nothing to add.
     */
    suspend fun automatic(context:Context,profile:ProfileContext,media:Media,audio:String?):ExtraSubtitle?{
        if(!offered(media))return null
        val wished=subtitleWish(context,profile);if(wished.isEmpty())return null
        when(val k=kept(context,profile,media)){
            KeptSubtitle.Off->return null
            is KeptSubtitle.Text->if(k.subtitle.chosen || k.subtitle.language==wished.first())return k.subtitle
            null->Unit
        }
        val prefs=SubtitlePreferences(context,profile);if(!prefs.automatic)return null
        return try{
            val choice=withContext(Dispatchers.IO){ExtensionPreference(context).read()} ?: return null
            val original=known(context,media)?.record?.details?.originalLanguage
            if(alreadyUnderstood(media,wished,audio,original))return null
            withContext(Dispatchers.Main){SubtitleSearch(context,choice,media).use{s->
                s.open();if(s.sources.none{it.ready})return@use null
                val best=rankedSubtitles(s.search(wished).offers.filter{!it.forced && (prefs.machine || !it.machine)},wished,media.title,prefs.hearing,orderedSubtitleSources(prefs.order(),s.sources).map{it.id})
                // A second try helps against one broken file, not against a source that is used up.
                best.take(2).firstNotNullOfOrNull{o->try{s.fetch(o,false)}catch(e:MetadataServiceError){if(e.status!=MetadataWire.FAILED)throw e;null}}
            }}?.also{keep(context,profile,media,it)}
        }catch(e:kotlinx.coroutines.TimeoutCancellationException){null}catch(e:CancellationException){throw e}catch(_:Exception){null}
    }
}

/** One title at the add-on. The references of a search are valid until this closes. Main thread only. */
internal class SubtitleSearch(private val context:Context,choice:ExtensionChoice,private val media:Media):AutoCloseable{
    private val client=MetadataServiceClient(context,choice)
    var sources=emptyList<SubtitleSourceInfo>()
        private set
    suspend fun open(){client.connect();sources=client.subtitleSources()}
    suspend fun search(languages:List<String>):SubtitleOffers{
        val query=ExtraSubtitles.query(context,media,languages) ?: return SubtitleOffers(emptyList(),emptyMap())
        return client.subtitleSearch(query)
    }
    suspend fun fetch(offer:SubtitleOffer,chosen:Boolean):ExtraSubtitle{
        val text=client.subtitleText(offer.ref)
        val cues=withContext(Dispatchers.Default){SubtitleFile.parse(text)}
        if(cues.isEmpty())throw MetadataServiceError(MetadataWire.FAILED)
        return ExtraSubtitle(offer.language,sources.firstOrNull{it.id==offer.source}?.label.orEmpty(),offer.release,offer.hearing,offer.machine,cues,chosen=chosen)
    }
    suspend fun refresh(){sources=client.subtitleSources()}
    override fun close()=client.close()
}
