package nl.streamcore

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.streamcore.ipc.OfflineWire

/** Generic wishes that travel with the setup screen of any add-on. An add-on decides for itself what it does with them. */
internal object AddonExtras{
    /** Language code of this app, such as "nl". */
    const val LANGUAGE="nl.streamcore.extra.APP_LANGUAGE"
    /** True while the owner sets up everything in one go: show one short page and return. */
    const val ONBOARDING="nl.streamcore.extra.ONBOARDING"
    /** "automatic", "bare" or "custom". */
    const val STYLE="nl.streamcore.extra.SETUP_STYLE"
    /** True while the built-in demo is the only catalogue. */
    const val DEMO="nl.streamcore.extra.DEMO_CATALOG"
    fun put(context:Context,intent:Intent,onboarding:Boolean=false,demo:Boolean=false)=intent.putExtra(LANGUAGE,AppLanguage.code).apply{
        if(onboarding)putExtra(ONBOARDING,true).putExtra(STYLE,style(context)).putExtra(DEMO,demo)
    }
    private fun prefs(context:Context)=context.applicationContext.getSharedPreferences(FirstRun.PREFS,Context.MODE_PRIVATE)
    fun style(context:Context)=prefs(context).getString("style",null) ?: "custom"
    fun setStyle(context:Context,value:String){prefs(context).edit().putString("style",value).apply()}
    fun dismissed(context:Context)=prefs(context).getStringSet("addons-later",emptySet()).orEmpty().toSet()
    fun dismiss(context:Context,packages:List<String>){prefs(context).edit().putStringSet("addons-later",dismissed(context)+packages).apply()}
}
internal enum class AddonRole{METADATA,DEVICES,OFFLINE}
internal data class Addon(val role:AddonRole,val label:String,val component:ComponentName,val fingerprint:String,val linked:Boolean){
    val id get()=role.name+":"+component.packageName
}
/** Installed add-ons by what they can do; no add-on is known by name. */
internal fun discoverAddons(context:Context):List<Addon>{
    val metadata=ExtensionPreference(context).read();val devices=KnowledgeSelection(context).read();val offline=OfflineSelection(context).read()
    return discoverMetadataServices(context).map{Addon(AddonRole.METADATA,it.label,it.component,it.fingerprint,it==metadata)}+
        discoverKnowledgeCapabilities(context).map{Addon(AddonRole.DEVICES,it.label,it.component,it.fingerprint,it==devices)}+
        discoverOfflineAddons(context).map{Addon(AddonRole.OFFLINE,it.label,it.component,it.fingerprint,it==offline)}
}
/** Trusts the add-on that was shown and opens its own setup screen. Consent for what it does is asked and kept there. */
private fun begin(context:Context,addon:Addon,demo:Boolean):Intent?{
    val intent=when(addon.role){
        AddonRole.METADATA->ExtensionChoice(addon.component,addon.fingerprint,addon.label).let{if(ExtensionPreference(context).choose(it))extensionSetupIntent(context,it) else null}
        AddonRole.DEVICES->KnowledgeChoice(addon.component,addon.fingerprint,addon.label).let{if(KnowledgeSelection(context).choose(it))knowledgeSetupIntent(context,it) else null}
        AddonRole.OFFLINE->OfflineChoice(addon.component,addon.fingerprint,addon.label).let{if(OfflineSelection(context).choose(it))addonSetupIntent(context,OfflineWire.SETUP,it.component.packageName) else null}
    } ?: return null
    return AddonExtras.put(context,intent,true,demo)
}
private fun finish(context:Context,addon:Addon,ok:Boolean){
    when(addon.role){
        AddonRole.METADATA->if(!ok)ExtensionPreference(context).clear() else{
            val trailers=TrailerPreferences(context,ProfileContext.LOCAL)
            if(trailers.choice()==null && trailers.choose(ExtensionChoice(addon.component,addon.fingerprint,addon.label)) && AddonExtras.style(context)!="bare")trailers.enable(true)
            MetadataPreferences.connectionChanged()
        }
        AddonRole.DEVICES->if(!ok)KnowledgeSelection(context).clear()
        AddonRole.OFFLINE->if(!ok)OfflineSelection(context).clear()
    }
}
internal fun knowledgeSetupIntent(context:Context,choice:KnowledgeChoice):Intent?{
    if(!choice.trusted(context))return null
    return addonSetupIntent(context,KnowledgeWire.SETUP,choice.component.packageName)
}
internal fun addonSetupIntent(context:Context,action:String,name:String):Intent?{
    val intent=Intent(action).setPackage(name)
    val target=context.packageManager.queryIntentActivities(intent,PackageManager.MATCH_DEFAULT_ONLY).mapNotNull{it.activityInfo}
        .singleOrNull{it.exported && it.packageName==name} ?: return null
    return AddonExtras.put(context,intent.setComponent(ComponentName(target.packageName,target.name)))
}
internal class AddonLinker(val addons:List<Addon>?,val current:Addon?,val problem:String?,val link:(List<Addon>)->Unit)
/** Goes past the setup screens one after the other; whoever leaves one halfway is simply not linked to it. */
@Composable internal fun rememberAddonLinker(demo:Boolean):AddonLinker{
    val context=LocalContext.current
    var addons by remember{mutableStateOf<List<Addon>?>(null)}
    var revision by remember{mutableIntStateOf(0)}
    var queue by remember{mutableStateOf(emptyList<Addon>())}
    var problem by remember{mutableStateOf<String?>(null)}
    var opened by remember{mutableStateOf(false)}
    LifecycleResumeEffect(Unit){revision++;onPauseOrDispose{}}
    LaunchedEffect(revision){addons=withContext(Dispatchers.IO){runCatching{discoverAddons(context)}.getOrDefault(emptyList())}}
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){result->
        queue.firstOrNull()?.let{finish(context,it,result.resultCode==Activity.RESULT_OK);if(result.resultCode!=Activity.RESULT_OK)problem=tr("{0} is niet gekoppeld. Je kunt het later opnieuw proberen.",it.label)}
        queue=queue.drop(1);opened=false;revision++
    }
    LaunchedEffect(queue,opened){
        val next=queue.firstOrNull() ?: return@LaunchedEffect
        if(opened)return@LaunchedEffect
        val intent=begin(context,next,demo)
        if(intent!=null && runCatching{launcher.launch(intent)}.isSuccess)opened=true
        else{finish(context,next,false);problem=tr("Het configuratiescherm van {0} is niet beschikbaar.",next.label);queue=queue.drop(1)}
    }
    return AddonLinker(addons,queue.firstOrNull(),problem){list->if(queue.isEmpty()){problem=null;queue=list}}
}
@Composable internal fun AddonRows(linker:AddonLinker){
    val context=LocalContext.current
    val found=linker.addons
    for((role,title,text) in listOf(
        Triple(AddonRole.METADATA,tr("Metadata, posters en trailers"),tr("Beschrijvingen, waarderingen, filmreeksen en trailers bij je films en series.")),
        Triple(AddonRole.DEVICES,tr("Je andere apparaten"),tr("Samen swipen en je herkende titels delen, rechtstreeks via je eigen wifi.")),
        Triple(AddonRole.OFFLINE,tr("Kijken zonder internet"),tr("Zet films en afleveringen thuis klaar op dit toestel, voor onderweg.")))){
        val addon=found?.filter{it.role==role}?.let{list->list.firstOrNull{it.linked} ?: list.firstOrNull()}
        Surface(Modifier.fillMaxWidth().testTag("addon-"+role.name),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainer){
            Row(Modifier.padding(16.dp),horizontalArrangement=Arrangement.spacedBy(14.dp),verticalAlignment=Alignment.CenterVertically){
                Icon(when(role){AddonRole.METADATA->Icons.Default.MovieFilter;AddonRole.DEVICES->Icons.Default.Devices;AddonRole.OFFLINE->Icons.Default.AirplanemodeActive},null,tint=MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    Text(title,style=MaterialTheme.typography.titleMedium)
                    Text(text,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(when{addon==null->tr("Nog niet geïnstalleerd");addon.linked->addon.label+tr(" · gekoppeld");else->addon.label+" · "+addon.component.packageName},style=MaterialTheme.typography.labelMedium,
                        color=if(addon?.linked==true)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if(addon?.linked==true)Icon(Icons.Default.CheckCircle,tr("Gekoppeld"),tint=MaterialTheme.colorScheme.primary)
            }
        }
    }
    linker.problem?.let{Text(it,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.error)}
    if(found!=null && AddonRole.entries.any{role->found.none{it.role==role}})TextButton(onClick={runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(ADDON_SEARCH)))}}){
        Icon(Icons.Default.OpenInNew,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(tr("Add-ons zoeken op GitHub"))
    }
}
/** An add-on that was installed later introduces itself on the first screen. */
@Composable internal fun AddonArrivalCard(demo:Boolean){
    val context=LocalContext.current
    val linker=rememberAddonLinker(demo)
    var later by remember{mutableStateOf(AddonExtras.dismissed(context))}
    val found=linker.addons.orEmpty()
    val waiting=found.filter{a->!a.linked && a.id !in later && found.none{it.role==a.role && it.linked}}.distinctBy{it.role}
    if(waiting.isEmpty() && linker.problem==null)return
    Card(Modifier.fillMaxWidth().testTag("addon-arrival"),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer,contentColor=MaterialTheme.colorScheme.onPrimaryContainer)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            if(waiting.isNotEmpty()){
                Text(tr("Add-on gevonden"),style=MaterialTheme.typography.titleMedium)
                waiting.forEach{Text(it.label+" · "+it.component.packageName,style=MaterialTheme.typography.bodyMedium)}
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Button(onClick={linker.link(waiting)},enabled=linker.current==null){Text(tr("Vertrouwen en koppelen"))}
                    TextButton(onClick={AddonExtras.dismiss(context,waiting.map{it.id});later=AddonExtras.dismissed(context)}){Text(tr("Niet nu"))}
                }
            }
            linker.problem?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
        }
    }
}
