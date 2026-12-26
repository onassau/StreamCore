package nl.streamcore

import android.content.ComponentName
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.streamcore.ipc.ExtrasProviderDescriptor

internal fun orderedTrailerProviders(saved:List<String>,providers:List<ExtrasProviderDescriptor>):List<ExtrasProviderDescriptor>{
    val byId=providers.associateBy{it.id}
    return (saved+providers.map{it.id}).distinct().mapNotNull{byId[it]}
}
internal class TrailerPreferences(private val context:Context,profile:ProfileContext){
    private val prefs=profilePrefs(context,"extras_preferences",profile)
    fun enabled()=prefs.getBoolean("enabled",false)
    fun enable(value:Boolean){prefs.edit().putBoolean("enabled",value).apply()}
    fun choice():ExtensionChoice?{
        val component=ComponentName.unflattenFromString(prefs.getString("component",null) ?: return null) ?: return null
        val pin=prefs.getString("pin",null) ?: return null
        return discoverMetadataServices(context).firstOrNull{it.component==component && it.fingerprint==pin}
    }
    fun choose(choice:ExtensionChoice):Boolean=choice.trusted(context) && prefs.edit().putString("component",choice.component.flattenToString()).putString("pin",choice.fingerprint).remove("order").commit()
    fun order()=prefs.getString("order",null).orEmpty().split(",").filter{it.matches(Regex("[a-z0-9][a-z0-9._-]{0,63}"))}.distinct().take(16)
    fun reorder(order:List<String>){prefs.edit().putString("order",order.distinct().take(16).joinToString(",")).apply()}
}
/** What trailers do. Selecting and pairing the add-on lives on [TrailerAddonPage]. */
@Composable internal fun TrailerSettingsPage(profile:ProfileContext,back:()->Unit,close:()->Unit,addon:(()->Unit)?){
    val context=LocalContext.current
    val prefs=remember(context,profile){TrailerPreferences(context,profile)}
    var enabled by remember{mutableStateOf(prefs.enabled())}
    SettingsPage(tr("Trailers"),back,close){
        SettingsToggle(tr("Externe trailerbronnen"),enabled){enabled=it;prefs.enable(it)}
        SettingsNote(tr("Bij het openen van een film of serie zoekt de gekozen add-on naar trailers. StreamCore maakt zelf geen verbinding met trailerbronnen. Bronnen, IP-bescherming en of trailers buiten StreamCore mogen openen stel je in de add-on in. Wat daar uit staat, zie je hier niet."))
        TrailerProviderOrder(prefs,enabled)
        addon?.let{SettingsLink(tr("Add-on instellen"),it)}
    }
}
@Composable internal fun TrailerAddonPage(profile:ProfileContext,back:()->Unit,close:()->Unit,settings:()->Unit){
    val context=LocalContext.current
    val prefs=remember(context,profile){TrailerPreferences(context,profile)}
    var enabled by remember{mutableStateOf(prefs.enabled())}
    var choice by remember{mutableStateOf(prefs.choice())}
    var services by remember{mutableStateOf<List<ExtensionChoice>?>(null)}
    var status by remember{mutableStateOf<String?>(null)}
    var revision by remember{mutableIntStateOf(0)}
    val setup=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){revision++;status=tr("Koppeling gewijzigd. Controleer de bronstatus bij Trailers.")}
    LaunchedEffect(revision){services=withContext(Dispatchers.IO){discoverMetadataServices(context)};choice=prefs.choice()}
    SettingsPage("Add-on · Trailers",back,close){
        SettingsToggle(tr("Externe trailerbronnen"),enabled){enabled=it;prefs.enable(it)}
        if(services?.isEmpty()==true)SettingsNote(tr("Geen compatibele add-on gevonden."))
        services?.forEach{item->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                Text(item.label,Modifier.weight(1f))
                RadioButton(selected=choice==item,enabled=enabled,onClick={if(prefs.choose(item)){choice=item;status=null}})
            }
        }
        if(choice!=null)OutlinedButton(enabled=enabled,onClick={
            choice?.let{extensionSetupIntent(context,it)?.putExtra("extrasOnly",true)}?.let{setup.launch(it)} ?: run{status=tr("Geen configuratiescherm beschikbaar.")}
        }){Text(tr("Add-on configureren"))}
        status?.let{SettingsNote(it)}
        SettingsLink(tr("Trailers"),settings)
    }
}
@Composable private fun TrailerProviderOrder(prefs:TrailerPreferences,enabled:Boolean){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val choice=remember{prefs.choice()}
    var providers by remember{mutableStateOf(emptyList<ExtrasProviderDescriptor>())}
    var status by remember{mutableStateOf<String?>(null)}
    var busy by remember{mutableStateOf(false)}
    var order by remember{mutableStateOf(prefs.order())}
    fun refresh(){
        val selected=choice ?: return
        scope.launch{
            busy=true;status=null
            val client=MetadataServiceClient(context,selected)
            try{client.connect();providers=client.extrasProviders();status=if(providers.isEmpty())tr("In de add-on staat geen trailerbron aan.") else tr("Bronstatus bijgewerkt.")}
            catch(e:CancellationException){throw e}
            catch(_:Exception){providers=emptyList();status=tr("Trailerstatus niet beschikbaar. Controleer koppeling of update de add-on.")}
            finally{client.close();busy=false}
        }
    }
    OutlinedButton(enabled=enabled && choice!=null && !busy,onClick={refresh()}){Text(tr("Bronstatus controleren"))}
    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
    status?.let{SettingsNote(it)}
    val sorted=orderedTrailerProviders(order,providers)
    sorted.forEachIndexed{i,item->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Column(Modifier.weight(1f)){
                Text(item.label)
                Text(if(item.ready)tr("Beschikbaar") else if(item.enabled)tr("Ingesteld · nog niet beschikbaar") else tr("Uitgeschakeld"),style=MaterialTheme.typography.bodySmall)
            }
            fun move(to:Int){
                val visible=sorted.map{it.id}.toMutableList()
                val id=visible.removeAt(i);visible.add(to,id)
                val updated=visible+order.filter{it !in visible}
                prefs.reorder(updated);order=updated
            }
            TextButton(enabled=enabled && i>0,onClick={move(i-1)}){Text("↑")}
            TextButton(enabled=enabled && i<sorted.lastIndex,onClick={move(i+1)}){Text("↓")}
        }
    }
}
