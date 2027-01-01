package nl.streamcore

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every settings page. [owner] pages change shared device state and stay hidden for other profiles. */
internal enum class SettingsPageId(private val nl:String,val owner:Boolean=false){
    ROOT("Instellingen"),
    PROFILES("Profielen"),PLAYBACK("Verder kijken en geschiedenis"),PRIVACY("Privacy en schermopnames",true),
    LANGUAGES("Talen en ondertiteling"),SUBTITLES("Extra ondertitels"),SMART("Slim afspelen en scores"),SWIPE("Swipen"),SERIES("Filmreeksen"),
    BUNDLES("Films en series bundelen"),PROCESS_DISPLAY("Procesbalk"),RESET_FILTERS("Zoekfilters herstellen"),
    METADATA("Metadata ophalen",true),STREAMS("Streaminformatie",true),TRAILERS("Trailers"),PROCESSES("Processen en tempo"),
    IDENTITY("Titels en posters herkennen",true),TITLE_RULES("Titelregels",true),IMPORT("Importdiagnostiek",true),
    STARTUP_SYNC("Bronnen bij opstarten",true),TIMELINE("Catalog Time Machine",true),
    ADDON_METADATA("Metadata",true),ADDON_TRAILERS("Trailers",true),ADDON_DEVICES("Synchronisatie tussen apparaten",true),ADDON_OFFLINE("Kijken zonder internet",true);
    val title get()=tr(nl)
}
internal enum class SettingsGroup(private val nl:String,val pages:List<SettingsPageId>){
    PERSONAL("Profiel en privacy",listOf(SettingsPageId.PROFILES,SettingsPageId.PLAYBACK,SettingsPageId.PRIVACY)),
    PREFERENCES("Voorkeuren",listOf(SettingsPageId.LANGUAGES,SettingsPageId.SUBTITLES,SettingsPageId.SMART,SettingsPageId.SERIES,SettingsPageId.SWIPE)),
    APPEARANCE("Uiterlijk",listOf(SettingsPageId.BUNDLES,SettingsPageId.PROCESS_DISPLAY,SettingsPageId.RESET_FILTERS)),
    ENRICHMENT("Metadata, trailers en processen",listOf(SettingsPageId.METADATA,SettingsPageId.STREAMS,SettingsPageId.TRAILERS,SettingsPageId.PROCESSES)),
    CATALOG("Catalogus en herkenning",listOf(SettingsPageId.IDENTITY,SettingsPageId.TITLE_RULES,SettingsPageId.IMPORT)),
    SYNC("Synchronisatie",listOf(SettingsPageId.STARTUP_SYNC,SettingsPageId.TIMELINE,SettingsPageId.ADDON_DEVICES)),
    ADDONS("Add-ons",listOf(SettingsPageId.ADDON_METADATA,SettingsPageId.ADDON_TRAILERS,SettingsPageId.ADDON_DEVICES,SettingsPageId.ADDON_OFFLINE));
    val title get()=tr(nl)
}
internal fun settingsPages(group:SettingsGroup,owner:Boolean,canResetFilters:Boolean):List<SettingsPageId> =
    group.pages.filter{(owner || !it.owner) && (it!=SettingsPageId.RESET_FILTERS || canResetFilters)}
/** Add-ons are optional and unnamed here; the owner of the device picks them on the public project page. */
internal const val ADDON_SEARCH="https://github.com/search?q=user%3Aonassau+StreamCore&type=repositories"

internal class SettingsNavigator{
    var stack by mutableStateOf(emptyList<SettingsPageId>());private set
    val open get()=stack.isNotEmpty()
    fun start(page:SettingsPageId=SettingsPageId.ROOT){stack=listOf(page)}
    /** A page that is still sliding away must not navigate again; cross-links return to a page that is already open. */
    fun push(from:SettingsPageId,to:SettingsPageId){if(stack.lastOrNull()==from)stack=if(to in stack)stack.take(stack.indexOf(to)+1) else stack+to}
    fun back(from:SettingsPageId){if(stack.lastOrNull()==from)stack=stack.dropLast(1)}
    fun close(){stack=emptyList()}
}

@Composable internal fun SettingsScreen(vm:MainModel,navigator:SettingsNavigator,canResetFilters:Boolean,resetFilters:()->Unit,help:()->Unit={},tour:()->Unit={},profileChanged:()->Unit){
    val owner=vm.ownsDevice
    val stack=navigator.stack
    val current=stack.lastOrNull() ?: return
    if(current.owner && !owner){LaunchedEffect(current){navigator.close()};return}
    var expanded by rememberSaveable{mutableStateOf(emptyList<String>())}
    val scroll=rememberScrollState()
    BackHandler{navigator.back(current)}
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background,contentColor=MaterialTheme.colorScheme.onBackground){
        Box(Modifier.fillMaxSize().safeDrawingPadding(),contentAlignment=Alignment.TopCenter){
            AnimatedContent(targetState=stack,contentKey={it.lastOrNull()},label="settings",modifier=Modifier.widthIn(max=720.dp).fillMaxSize(),transitionSpec={
                val direction=if(targetState.size>=initialState.size)1 else -1
                (slideInHorizontally(tween(260)){it*direction}+fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(260)){-it*direction}+fadeOut(tween(200)))
            }){shown->
                val page=shown.lastOrNull() ?: return@AnimatedContent
                val back={navigator.back(page)}
                val close={navigator.close()}
                val open={to:SettingsPageId->navigator.push(page,to)}
                when(page){
                    SettingsPageId.ROOT->SettingsRoot(vm,owner,canResetFilters,expanded,{group->expanded=if(group in expanded)expanded-group else expanded+group},scroll,open,resetFilters,help,tour,profileChanged,back,close)
                    SettingsPageId.PROFILES->ProfilePage(vm,close,profileChanged,back)
                    SettingsPageId.PLAYBACK->SettingsPage(page.title,back,close){PlaybackHistorySettings(vm)}
                    SettingsPageId.PRIVACY->SettingsPage(page.title,back,close){CapturePolicySettings()}
                    SettingsPageId.LANGUAGES->SettingsPage(page.title,back,close){
                        Text(tr("Taal van de app"),style=MaterialTheme.typography.titleSmall)
                        LanguagePicker()
                        SettingsNote(tr("Geldt voor alle knoppen en teksten. De talen voor metadata, audio en ondertiteling kies je hieronder apart."))
                        HorizontalDivider()
                        LanguageSettings(vm.profile)
                        SettingsLink(SettingsPageId.SUBTITLES.title,{open(SettingsPageId.SUBTITLES)})
                        if(owner){HorizontalDivider();MetadataLanguageSettings()}
                    }
                    SettingsPageId.SUBTITLES->SubtitleSettingsPage(vm.profile,back,close,{open(SettingsPageId.LANGUAGES)},if(owner)({open(SettingsPageId.ADDON_METADATA)}) else null)
                    SettingsPageId.SMART->SettingsPage(page.title,back,close){SmartPlaybackSettings(vm.profile,owner)}
                    SettingsPageId.SWIPE->SwipeSettingsPage(vm.profile,back,close,{open(SettingsPageId.TRAILERS)},if(owner)({open(SettingsPageId.ADDON_DEVICES)}) else null)
                    SettingsPageId.SERIES->SeriesSettingsPage(vm,owner,back,close)
                    SettingsPageId.BUNDLES->SettingsPage(page.title,back,close){
                        SettingsToggle(tr("Slim films en series bundelen"),vm.bundleEnabled,vm::setBundleEnabled)
                        SettingsNote(tr("Toont bekende versies als één titel met meerdere streams. Uit: iedere stream verschijnt afzonderlijk; herkenning en opgeslagen relaties blijven bestaan."))
                    }
                    SettingsPageId.PROCESS_DISPLAY->SettingsPage(page.title,back,close){ProcessDisplaySettings(vm.progress,vm.importing)}
                    SettingsPageId.METADATA->MetadataSettingsPage(back,close){open(SettingsPageId.ADDON_METADATA)}
                    SettingsPageId.STREAMS->SettingsPage(page.title,back,close){StreamInspectionSettings()}
                    SettingsPageId.TRAILERS->TrailerSettingsPage(vm.profile,back,close,if(owner)({open(SettingsPageId.ADDON_TRAILERS)}) else null)
                    SettingsPageId.PROCESSES->SettingsPage(page.title,back,close){
                        ProcessExecutionSettings()
                        SettingsLink(SettingsPageId.PROCESS_DISPLAY.title,{open(SettingsPageId.PROCESS_DISPLAY)})
                    }
                    SettingsPageId.IDENTITY->IdentitySettingsPage(vm,back,close)
                    SettingsPageId.TITLE_RULES->TitleRulePage(vm,back,close)
                    SettingsPageId.IMPORT->ImportDiagnosticsPage(vm.sources,back,close)
                    SettingsPageId.STARTUP_SYNC->SettingsPage(page.title,back,close){StartupSyncSettings(vm)}
                    SettingsPageId.TIMELINE->TimelineSettingsPage(vm,back,close)
                    SettingsPageId.ADDON_METADATA->SettingsPage("Add-on · "+page.title,back,close){
                        MetadataConnectionSettings()
                        SettingsLink(SettingsPageId.METADATA.title,{open(SettingsPageId.METADATA)})
                    }
                    SettingsPageId.ADDON_TRAILERS->TrailerAddonPage(vm.profile,back,close){open(SettingsPageId.TRAILERS)}
                    SettingsPageId.ADDON_DEVICES->SettingsPage(page.title,back,close){KnowledgeCapabilityPanel()}
                    SettingsPageId.ADDON_OFFLINE->SettingsPage(page.title,back,close){OfflineSettings()}
                    SettingsPageId.RESET_FILTERS->Unit
                }
            }
        }
    }
}

@Composable private fun SettingsRoot(vm:MainModel,owner:Boolean,canResetFilters:Boolean,expanded:List<String>,toggle:(String)->Unit,scroll:ScrollState,
    open:(SettingsPageId)->Unit,resetFilters:()->Unit,help:()->Unit,tour:()->Unit,profileChanged:()->Unit,back:()->Unit,close:()->Unit){
    val context=LocalContext.current
    // Recomputed on every return to this page; reads local choices and pinned signers only.
    var configured by remember{mutableStateOf(emptySet<SettingsPageId>())}
    LaunchedEffect(vm.profile){
        configured=withContext(Dispatchers.IO){buildSet{
            if(runCatching{ExtensionPreference(context).read()!=null}.getOrDefault(false))add(SettingsPageId.ADDON_METADATA)
            if(runCatching{TrailerPreferences(context,vm.profile).let{it.enabled() && it.choice()!=null}}.getOrDefault(false))add(SettingsPageId.ADDON_TRAILERS)
            if(runCatching{KnowledgeSelection(context).read()!=null}.getOrDefault(false))add(SettingsPageId.ADDON_DEVICES)
            if(runCatching{OfflineSelection(context).read()!=null}.getOrDefault(false))add(SettingsPageId.ADDON_OFFLINE)
        }}
    }
    Column(Modifier.fillMaxSize()){
        SettingsBar(tr("Terug"),back,close,brief=true){if(owner)PortableSettingsMenu(profileChanged)}
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal=16.dp).padding(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(Modifier.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Image(painterResource(R.drawable.streamcore_brand),null,Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                Column{
                    Text("StreamCore",style=MaterialTheme.typography.titleMedium)
                    Text(remember{vm.getApplication<Application>().let{app->app.packageManager.getPackageInfo(app.packageName,0)}.let{tr("Versie ")+it.versionName+" · build "+it.longVersionCode}},
                        style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                HelpTile(Icons.Default.TouchApp,tr("Uitleg"),tr("Tik iets aan en zie wat het doet"),"settings-help",Modifier.weight(1f),help)
                HelpTile(Icons.Default.PlayCircle,tr("Rondleiding"),tr("De app in een paar stappen"),"settings-tour",Modifier.weight(1f),tour)
            }
            val processRevision by ProcessQueuePreference.revision.collectAsState()
            if(remember(processRevision){ProcessQueuePreference.read(context)}==0){
                OutlinedButton(onClick={ProcessQueuePreference.restore(context)},modifier=Modifier.fillMaxWidth()){Text(tr("Procesbalk tonen"))}
            }
            LanguagePicker()
            for(group in SettingsGroup.entries){
                val pages=settingsPages(group,owner,canResetFilters)
                if(pages.isEmpty())continue
                key(group){SettingsGroupCard(group,pages,group.name in expanded,if(group==SettingsGroup.ADDONS)configured else emptySet(),vm,{toggle(group.name)}){
                    if(it==SettingsPageId.RESET_FILTERS)resetFilters() else open(it)
                }}
            }
            if(owner)SupportNote()
        }
    }
}

@Composable private fun HelpTile(icon:androidx.compose.ui.graphics.vector.ImageVector,title:String,text:String,tag:String,modifier:Modifier,open:()->Unit){
    Surface(onClick=open,modifier=modifier.fillMaxHeight().testTag(tag),shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.primaryContainer,contentColor=MaterialTheme.colorScheme.onPrimaryContainer){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Icon(icon,null)
            Text(title,style=MaterialTheme.typography.titleMedium)
            Text(text,style=MaterialTheme.typography.bodySmall)
        }
    }
}
@Composable private fun SettingsGroupCard(group:SettingsGroup,pages:List<SettingsPageId>,open:Boolean,configured:Set<SettingsPageId>,vm:MainModel,toggle:()->Unit,select:(SettingsPageId)->Unit){
    val context=LocalContext.current
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)){
        Row(Modifier.fillMaxWidth().clickable(onClickLabel=if(open)tr("Inklappen") else tr("Uitklappen"),role=Role.Button,onClick=toggle)
            .semantics{stateDescription=if(open)tr("Uitgeklapt") else tr("Ingeklapt")}.padding(horizontal=16.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Text(group.title,style=MaterialTheme.typography.titleMedium)
                if(configured.isNotEmpty() && !open)Text(pages.filter{it in configured}.joinToString(" · "){it.title+" ✅"},
                    style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(if(open)Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,null)
        }
        AnimatedVisibility(open,enter=fadeIn(tween(160))+expandVertically(tween(200)),exit=fadeOut(tween(90))+shrinkVertically(tween(160))){
            Column(Modifier.padding(bottom=6.dp)){
                for(page in pages)SettingsRow(page.title,if(page in configured)tr("ingesteld ✅") else null,
                    page!=SettingsPageId.PROFILES || vm.canSwitchProfile,if(page==SettingsPageId.RESET_FILTERS)null else Icons.Default.KeyboardArrowRight){select(page)}
                if(group==SettingsGroup.ADDONS)SettingsRow(tr("Add-ons zoeken op GitHub"),null,true,Icons.Default.OpenInNew){
                    runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(ADDON_SEARCH)))}
                        .onFailure{Toast.makeText(context,tr("Geen browser beschikbaar."),Toast.LENGTH_SHORT).show()}
                }
            }
        }
    }
}

@Composable private fun SettingsRow(title:String,state:String?,enabled:Boolean,icon:androidx.compose.ui.graphics.vector.ImageVector?,select:()->Unit){
    val color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().clickable(enabled=enabled,role=Role.Button,onClick=select).heightIn(min=48.dp).padding(horizontal=16.dp,vertical=8.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge,color=color)
        state?.let{Text(it,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        icon?.let{Icon(it,null,Modifier.size(20.dp),tint=color)}
    }
}

@Composable private fun PlaybackHistorySettings(vm:MainModel){
    SettingsToggle(tr("Verder kijken"),vm.continuityEnabled,vm::setContinuityEnabled)
    SettingsNote(tr("Bewaart afspeelvoortgang lokaal. Uit: geen automatische opslag of hervatten; bestaande gegevens blijven behouden."))
    SettingsToggle(tr("Kijkgeschiedenis"),vm.historyEnabled,vm::setHistoryEnabled)
    SettingsNote(tr("Bewaart bekekenstatus en recente afspeelmomenten lokaal. Uitschakelen verbergt geschiedenis en stopt nieuwe registratie."))
    SettingsToggle(tr("Series Intelligence"),vm.seriesIntelligenceEnabled,vm::setSeriesIntelligenceEnabled)
    SettingsNote(tr("Volgende onbekeken aflevering, serievoortgang en nieuw waargenomen afleveringen. Uit: bestaande gegevens blijven behouden."))
    SettingsToggle(tr("Seamless Failover"),vm.failoverEnabled,vm::setFailoverEnabled)
    SettingsNote(tr("Bij verbindingsverlies: begrensd herstel en maximaal één bevestigde filmversie. Bij een onzekere tijdlijn kies je zelf."))
}
