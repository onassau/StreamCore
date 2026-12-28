package nl.streamcore

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.text.Cue
import androidx.media3.ui.SubtitleView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.streamcore.ipc.*

/** Draws fetched subtitles over the picture, in the style of the device. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable internal fun SubtitleOverlay(subtitle:ExtraSubtitle,size:Float,position:()->Long,modifier:Modifier){
    var lines by remember{mutableStateOf(emptyList<SubtitleCue>())}
    val now by rememberUpdatedState(position)
    LaunchedEffect(subtitle){while(true){lines=cuesAt(subtitle.cues,now()-subtitle.delay);delay(80)}}
    AndroidView(factory={SubtitleView(it).apply{setUserDefaultStyle()}},modifier=modifier.testTag("extra-subtitle"),update={view->
        view.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION*size)
        view.setCues(if(lines.isEmpty())emptyList() else listOf(Cue.Builder().setText(lines.joinToString("\n"){it.text}).build()))
    })
}
@Composable internal fun SubtitleTiming(delay:Long,shift:(Long)->Unit){
    Row(verticalAlignment=Alignment.CenterVertically){
        Text(tr("Timing {0} s","%+.1f".format(java.util.Locale.ROOT,delay/1000.0)),Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
        TextButton(onClick={shift(-500)}){Text(tr("Eerder"))};TextButton(onClick={shift(500)}){Text(tr("Later"))}
    }
}

/** Chosen before the title plays; the player and the TV pick it up from the shelf. */
@Composable internal fun SubtitlePicker(media:Media,profile:ProfileContext,close:()->Unit){
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    var current by remember(media,profile){mutableStateOf<ExtraSubtitle?>(null)}
    LaunchedEffect(media,profile){current=(ExtraSubtitles.kept(context,profile,media) as? KeptSubtitle.Text)?.subtitle}
    SubtitleFinder(media,profile,current,{found->if(found==null)scope.launch{ExtraSubtitles.keep(context,profile,media,null)};close()},close)
}

/** What the finder shows; every state has a text of its own, so an empty list is never a riddle. */
internal enum class FinderState{CONNECTING,READY,NO_ADDON,NO_SOURCE,OLD_ADDON,UNREACHABLE}
internal class FinderResult(val offers:Map<String,List<SubtitleOffer>> =emptyMap(),val outcomes:Map<String,String> =emptyMap()){
    /** A language that was asked keeps its answer; a source that failed for one language has failed. */
    fun plus(languages:List<String>,r:SubtitleOffers)=FinderResult(offers+languages.associateWith{l->r.offers.filter{it.language==l}},
        (outcomes.keys+r.outcomes.keys).associateWith{id->listOfNotNull(outcomes[id],r.outcomes[id]).minBy{listOf(SubtitlesWire.ACCOUNT,SubtitlesWire.LIMIT,SubtitlesWire.FAILED,SubtitlesWire.OK,SubtitlesWire.NONE).indexOf(it)}})
}
internal fun outcomeText(outcome:String,label:String):String?=when(outcome){
    SubtitlesWire.FAILED->tr("{0} is nu niet bereikbaar.",label)
    SubtitlesWire.LIMIT->tr("{0} geeft voor nu niets meer. Probeer het later opnieuw.",label)
    SubtitlesWire.ACCOUNT->tr("{0} heeft een geldige sleutel of login nodig. Vul die in de add-on in.",label)
    else->null
}

/**
 * Finds extra subtitles for one title through the add-on. [choose] gets the choice, which is then also kept for this
 * title, or null when [current] is taken away.
 */
@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable internal fun SubtitleFinder(media:Media,profile:ProfileContext,current:ExtraSubtitle?,choose:(ExtraSubtitle?)->Unit,close:()->Unit){
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){SubtitleFinderContent(media,profile,current,choose)}
}
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun SubtitleFinderContent(media:Media,profile:ProfileContext,current:ExtraSubtitle?,choose:(ExtraSubtitle?)->Unit){
    val context=LocalContext.current.applicationContext;val scope=rememberCoroutineScope()
    val prefs=remember(profile){SubtitlePreferences(context,profile)}
    val wished=remember(profile){subtitleWish(context,profile).ifEmpty{listOf(AppLanguage.code)}}
    var languages by remember{mutableStateOf(wished.take(SubtitlesWire.MAX_LANGUAGES))}
    var allLanguages by remember{mutableStateOf(false)}
    var filter by remember{mutableStateOf(SubtitleFilter(machine=prefs.machine))}
    var state by remember{mutableStateOf(FinderState.CONNECTING)}
    var addon by remember{mutableStateOf<ExtensionChoice?>(null)}
    var search by remember{mutableStateOf<SubtitleSearch?>(null)}
    var result by remember{mutableStateOf(FinderResult())}
    var searching by remember{mutableStateOf(false)}
    var fetching by remember{mutableStateOf<String?>(null)}
    var problem by remember{mutableStateOf<String?>(null)}
    var round by remember{mutableIntStateOf(0)}
    val setup=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){round++}
    DisposableEffect(round){onDispose{search?.close();search=null}}
    LaunchedEffect(round){
        state=FinderState.CONNECTING;result=FinderResult();problem=null
        val choice=withContext(Dispatchers.IO){ExtensionPreference(context).read()};addon=choice
        if(choice==null){state=FinderState.NO_ADDON;return@LaunchedEffect}
        val s=SubtitleSearch(context,choice,media)
        try{s.open();search=s;state=if(s.sources.isEmpty())FinderState.NO_SOURCE else FinderState.READY}
        catch(e:TimeoutCancellationException){s.close();state=FinderState.UNREACHABLE}
        catch(e:CancellationException){s.close();throw e}
        catch(e:Exception){s.close();state=if((e as? MetadataServiceError)?.status==MetadataWire.INCOMPATIBLE)FinderState.OLD_ADDON else FinderState.UNREACHABLE}
    }
    LaunchedEffect(state,languages,round){
        val s=search?.takeIf{state==FinderState.READY} ?: return@LaunchedEffect
        val missing=languages.filter{it !in result.offers};if(missing.isEmpty())return@LaunchedEffect
        searching=true;problem=null
        try{
            // Two quick taps are one question.
            if(result.offers.isNotEmpty())delay(350)
            result=result.plus(missing,s.search(missing))
        }catch(e:TimeoutCancellationException){problem=tr("De add-on reageert niet. Probeer het opnieuw.")}
        catch(e:CancellationException){throw e}
        catch(_:Exception){problem=tr("Zoeken is niet gelukt. Probeer het opnieuw.")}
        finally{searching=false}
    }
    fun fetch(offer:SubtitleOffer){
        val s=search ?: return;if(fetching!=null)return
        fetching=offer.ref;problem=null
        scope.launch{
            val label=s.sources.firstOrNull{it.id==offer.source}?.label ?: offer.source
            try{val found=s.fetch(offer,true);ExtraSubtitles.keep(context,profile,media,found);choose(found)}
            catch(e:TimeoutCancellationException){problem=tr("De add-on reageert niet. Probeer het opnieuw.")}
            catch(e:CancellationException){throw e}
            catch(e:Exception){problem=when((e as? MetadataServiceError)?.status){
                MetadataWire.RATE_LIMIT->outcomeText(SubtitlesWire.LIMIT,label)
                MetadataWire.REJECTED->outcomeText(SubtitlesWire.ACCOUNT,label)
                else->tr("Deze ondertitels konden niet worden opgehaald. Kies een andere.")
            }}finally{fetching=null}
        }
    }
    val sources=search?.sources.orEmpty()
    val order=remember(sources){orderedSubtitleSources(prefs.order(),sources).map{it.id}}
    val found=languages.flatMap{result.offers[it].orEmpty()}
    val shown=remember(found,filter,order,languages){rankedSubtitles(found.filter(filter::accepts),languages,media.title,prefs.hearing,order)}
    val best=remember(shown){shown.firstOrNull()?.takeIf{releaseFit(media.title,it.release)>0}?.ref}
    fun configure(){addon?.let{extensionSetupIntent(context,it)}?.let(setup::launch) ?: run{problem=tr("Geen configuratiescherm beschikbaar.")}}
    LazyColumn(Modifier.fillMaxWidth().testTag("subtitle-finder"),contentPadding=PaddingValues(start=20.dp,end=20.dp,bottom=32.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
        item("head"){Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(tr("Extra ondertitels"),style=MaterialTheme.typography.titleLarge)
            Text(media.displayTitle(),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
            current?.let{Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){Text(tr("Nu gekozen"),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary);Text(it.title())}
                TextButton(onClick={choose(null)}){Text(tr("Weghalen"))}
            }}
            if(state==FinderState.READY){
                val shownLanguages=(wished+languages+AppLanguage.code+"en").distinct()
                @Composable fun chip(l:String)=FilterChip(l in languages,{
                    languages=if(l in languages)(languages-l).ifEmpty{languages} else (languages+l).takeLast(SubtitlesWire.MAX_LANGUAGES)
                },{Text(flagged(l,subtitleLanguageName(l)))},Modifier.testTag("subtitle-language-$l"))
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    shownLanguages.forEach{key(it){chip(it)}}
                    AssistChip({allLanguages=!allLanguages},{Text(if(allLanguages)tr("Minder talen") else tr("Meer talen"))},leadingIcon={Icon(if(allLanguages)Icons.Default.KeyboardArrowUp else Icons.Default.Language,null,Modifier.size(18.dp))})
                }
                if(allLanguages)FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){subtitleLanguages.filter{it !in shownLanguages}.sortedBy(::subtitleLanguageName).forEach{key(it){chip(it)}}}
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
                    Icon(Icons.Default.FilterList,tr("Filters"),Modifier.size(20.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                    FilterChip(filter.withoutHearing,{filter=filter.copy(withoutHearing=!filter.withoutHearing)},{Text(tr("Zonder SDH / CC"))})
                    FilterChip(filter.machine,{filter=filter.copy(machine=!filter.machine)},{Text(tr("Ook machinevertaling"))})
                    FilterChip(filter.forcedOnly,{filter=filter.copy(forcedOnly=!filter.forcedOnly)},{Text(tr("Alleen anderstalige delen"))})
                    if(sources.size>1)sources.forEach{s->FilterChip(filter.source==s.id,{filter=filter.copy(source=if(filter.source==s.id)null else s.id)},{Text(s.label)})}
                }
            }
        }}
        item("state"){Column(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            when(state){
                FinderState.CONNECTING->FinderNote(tr("Verbinden met de add-on…"),true)
                FinderState.NO_ADDON->FinderNote(tr("Extra ondertitels komen van een metadata-add-on. Koppel die bij Instellingen › Add-ons › Metadata."))
                FinderState.OLD_ADDON->FinderNote(tr("Werk de metadata-add-on bij om extra ondertitels te gebruiken."))
                FinderState.UNREACHABLE->FinderNote(tr("De metadata-add-on is niet bereikbaar of nog niet gekoppeld."))
                FinderState.NO_SOURCE->FinderNote(tr("Er staat nog geen ondertitelbron aan. Zet er een aan in de add-on."))
                FinderState.READY->{
                    if(searching)FinderNote(tr("Ondertitels zoeken…"),true)
                    else if(problem==null && shown.isEmpty())FinderNote(if(found.isNotEmpty())tr("Niets binnen deze filters. Er zijn wel {0} andere.",found.size) else if(result.outcomes.values.any{it==SubtitlesWire.OK || it==SubtitlesWire.NONE} || result.outcomes.isEmpty())tr("Geen ondertitels gevonden in deze taal.") else tr("Geen ondertitels beschikbaar op dit moment."))
                    result.outcomes.forEach{(id,o)->outcomeText(o,sources.firstOrNull{it.id==id}?.label ?: id)?.let{Text(it,style=MaterialTheme.typography.bodySmall)}}
                }
            }
            problem?.let{Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)}
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                if(!KidsMode.on && profile==ProfileContext.LOCAL && addon!=null && state!=FinderState.CONNECTING && (state!=FinderState.READY || SubtitlesWire.ACCOUNT in result.outcomes.values))OutlinedButton(onClick=::configure){Text(tr("Add-on openen"))}
                if(state==FinderState.UNREACHABLE || problem!=null && fetching==null || result.outcomes.values.any{it==SubtitlesWire.FAILED})TextButton(onClick={round++}){Text(tr("Opnieuw proberen"))}
            }
        }}
        items(shown,key={it.ref}){o->
            Row(Modifier.fillMaxWidth().clickable(enabled=fetching==null){fetch(o)}.testTag("subtitle-offer").heightIn(min=56.dp).padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Text(languageFlag(o.language) ?: o.language.uppercase(),style=MaterialTheme.typography.headlineSmall)
                Column(Modifier.weight(1f)){
                    Text(o.release.ifBlank{subtitleLanguageName(o.language)},maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodyMedium)
                    Text(listOfNotNull(subtitleLanguageName(o.language),sources.firstOrNull{it.id==o.source}?.label,if(o.hearing)"SDH / CC" else null,if(o.forced)tr("alleen anderstalige delen") else null,if(o.machine)tr("machinevertaling") else null,o.downloads?.let{tr("{0} keer opgehaald",it)}).joinToString(" · "),
                        style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    if(o.ref==best)Text(tr("Past het best bij deze stream"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                }
                if(fetching==o.ref)CircularProgressIndicator(Modifier.size(22.dp),strokeWidth=2.dp) else Icon(Icons.Default.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item("foot"){Column{sources.forEach{s->
            val left=s.remaining?.let{tr("vandaag nog {0}",it)}
            if(left!=null || s.notice.isNotBlank())Text(listOfNotNull(s.label,left,s.notice.takeIf{it.isNotBlank()}).joinToString(" · "),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }}}
    }
}
@Composable private fun FinderNote(text:String,busy:Boolean=false){
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        if(busy)CircularProgressIndicator(Modifier.size(22.dp),strokeWidth=2.dp) else Icon(Icons.Default.Subtitles,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text,Modifier.weight(1f))
    }
}

/** How extra subtitles behave. Which sources there are, and their accounts, is set in the add-on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun SubtitleSettingsPage(profile:ProfileContext,back:()->Unit,close:()->Unit,languages:()->Unit,addon:(()->Unit)?){
    val context=LocalContext.current.applicationContext;val scope=rememberCoroutineScope()
    val prefs=remember(profile){SubtitlePreferences(context,profile)}
    var automatic by remember{mutableStateOf(prefs.automatic)}
    var hearing by remember{mutableStateOf(prefs.hearing)}
    var machine by remember{mutableStateOf(prefs.machine)}
    var size by remember{mutableFloatStateOf(prefs.size)}
    var order by remember{mutableStateOf(prefs.order())}
    var sources by remember{mutableStateOf<List<SubtitleSourceInfo>?>(null)}
    var status by remember{mutableStateOf<String?>(null)}
    var choice by remember{mutableStateOf<ExtensionChoice?>(null)}
    var cleared by remember{mutableStateOf(false)}
    var round by remember{mutableIntStateOf(0)}
    val setup=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){round++}
    LaunchedEffect(round){
        status=tr("Bronnen laden…");choice=withContext(Dispatchers.IO){ExtensionPreference(context).read()}
        val selected=choice ?: run{sources=emptyList();status=tr("Extra ondertitels komen van een metadata-add-on. Koppel die bij Instellingen › Add-ons › Metadata.");return@LaunchedEffect}
        val client=MetadataServiceClient(context,selected)
        try{client.connect();sources=client.subtitleSources();status=if(sources.isNullOrEmpty())tr("Er staat nog geen ondertitelbron aan. Zet er een aan in de add-on.") else null}
        catch(e:TimeoutCancellationException){status=tr("De metadata-add-on is niet bereikbaar of nog niet gekoppeld.")}
        catch(e:CancellationException){throw e}
        catch(e:Exception){status=if((e as? MetadataServiceError)?.status==MetadataWire.INCOMPATIBLE)tr("Werk de metadata-add-on bij om extra ondertitels te gebruiken.") else tr("De metadata-add-on is niet bereikbaar of nog niet gekoppeld.")}
        finally{client.close()}
    }
    SettingsPage(SettingsPageId.SUBTITLES.title,back,close){
        SettingsToggle(tr("Automatisch ophalen"),automatic){automatic=it;prefs.automatic=it}
        SettingsNote(tr("Heeft een film of aflevering geen ondertitels in jouw taal, dan haalt de add-on ze op, ook voor de TV. Is de film al in jouw taal gesproken, dan gebeurt er niets. StreamCore geeft alleen titel, jaar en afleveringsnummer door, nooit de naam of het adres van je stream."))
        val wished=remember{subtitleWish(context,profile)}
        Text(tr("Talen"),style=MaterialTheme.typography.titleSmall)
        Text(if(wished.isEmpty())tr("Ondertitels staan uit voor dit profiel.") else wished.joinToString("  ›  "){flagged(it,subtitleLanguageName(it))})
        SettingsLink(SettingsPageId.LANGUAGES.title,languages)
        SettingsToggle(tr("Liever met geluidsbeschrijving (SDH / CC)"),hearing){hearing=it;prefs.hearing=it}
        SettingsToggle(tr("Machinevertalingen toestaan"),machine){machine=it;prefs.machine=it}
        Text(tr("Grootte in de speler"),style=MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){for((label,value) in listOf(tr("Klein"),tr("Normaal"),tr("Groot")).zip(SubtitlePreferences.SIZES))FilterChip(size==value,{size=value;prefs.size=value},{Text(label)})}
        HorizontalDivider()
        Text(tr("Ondertitelbronnen"),style=MaterialTheme.typography.titleSmall)
        status?.let{SettingsNote(it)}
        val sorted=orderedSubtitleSources(order,sources.orEmpty())
        if(sorted.size>1)SettingsNote(tr("Bij even goede ondertitels gaat de bovenste bron voor."))
        sorted.forEachIndexed{i,s->
            fun move(to:Int){val ids=sorted.map{it.id}.toMutableList();ids.add(to,ids.removeAt(i));order=ids+order.filter{it !in ids};prefs.reorder(order)}
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text("${i+1}. ${s.label}")
                    Text(listOfNotNull(if(s.ready)tr("Beschikbaar") else tr("Vul in de add-on nog een sleutel in"),s.remaining?.let{tr("vandaag nog {0}",it)},s.notice.takeIf{it.isNotBlank()}).joinToString(" · "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(enabled=i>0,onClick={move(i-1)}){Icon(Icons.Default.KeyboardArrowUp,tr("{0} omhoog",s.label))}
                IconButton(enabled=i<sorted.lastIndex,onClick={move(i+1)}){Icon(Icons.Default.KeyboardArrowDown,tr("{0} omlaag",s.label))}
            }
        }
        if(addon!=null){
            val ready=choice
            if(ready!=null)OutlinedButton(onClick={extensionSetupIntent(context,ready)?.let(setup::launch) ?: run{status=tr("Geen configuratiescherm beschikbaar.")}}){Text(tr("Bronnen instellen in de add-on"))}
            else SettingsLink(tr("Add-on instellen"),addon)
        }
        HorizontalDivider()
        SettingsNote(tr("Gekozen ondertitels blijven versleuteld op dit apparaat, zodat ze ook zonder internet werken en niet twee keer worden opgehaald."))
        TextButton(enabled=!cleared,onClick={scope.launch{withContext(Dispatchers.IO){runCatching{SubtitleShelf(context).clear()}};cleared=true}}){Text(if(cleared)tr("Bewaarde ondertitels gewist") else tr("Bewaarde ondertitels wissen"))}
    }
}
