package nl.streamcore

import android.content.ComponentName
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
@Composable internal fun TrailerSettingsDialog(profile:ProfileContext,owner:Boolean,back:(()->Unit)?,close:()->Unit){
    val context=LocalContext.current
    val prefs=remember(context,profile){TrailerPreferences(context,profile)}
    val scope=rememberCoroutineScope()
    var enabled by remember{mutableStateOf(prefs.enabled())}
    var choice by remember{mutableStateOf(prefs.choice())}
    var services by remember{mutableStateOf(emptyList<ExtensionChoice>())}
    var providers by remember{mutableStateOf(emptyList<ExtrasProviderDescriptor>())}
    var status by remember{mutableStateOf<String?>(null)}
    var busy by remember{mutableStateOf(false)}
    var order by remember{mutableStateOf(prefs.order())}
    var revision by remember{mutableIntStateOf(0)}
    val setup=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){revision++;status="Koppeling gewijzigd. Controleer de providerstatus."}
    LaunchedEffect(revision){services=withContext(Dispatchers.IO){discoverMetadataServices(context)};choice=prefs.choice()}
    fun refresh(){
        val selected=choice ?: return
        scope.launch{
            busy=true;status=null
            val client=MetadataServiceClient(context,selected)
            try{client.connect();providers=client.extrasProviders();status="Providerstatus bijgewerkt."}
            catch(e:CancellationException){throw e}
            catch(_:Exception){providers=emptyList();status="Trailerstatus niet beschikbaar. Controleer koppeling of update de uitbreiding."}
            finally{client.close();busy=false}
        }
    }
    AlertDialog(onDismissRequest=close,title={SettingsHeader("Trailers & extra's",back ?: close,close)},text={
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            SettingsToggle("Externe trailerbronnen",enabled){enabled=it;prefs.enable(it)}
            Text("Bij het openen van een film of serie zoekt de gekozen uitbreiding naar trailers. StreamCore maakt zelf geen verbinding met trailerbronnen. Bronnen en IP-bescherming stel je in de uitbreiding in.",style=MaterialTheme.typography.bodySmall)
            if(owner)services.forEach{item->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Text(item.label,Modifier.weight(1f))
                    RadioButton(selected=choice==item,enabled=enabled && !busy,onClick={
                        if(prefs.choose(item)){choice=item;providers=emptyList();order=emptyList();status=null}
                    })
                }
            }
            if(choice!=null && owner)OutlinedButton(enabled=enabled && !busy,onClick={
                choice?.let{extensionSetupIntent(context,it)?.putExtra("extrasOnly",true)}?.let{setup.launch(it)} ?: run{status="Geen configuratiescherm beschikbaar."}
            }){Text("Uitbreiding configureren")}
            OutlinedButton(enabled=enabled && choice!=null && !busy,onClick={refresh()}){Text("Providerstatus controleren")}
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            status?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
            val sorted=orderedTrailerProviders(order,providers)
            sorted.forEachIndexed{i,item->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Column(Modifier.weight(1f)){
                        Text(item.label)
                        Text(if(item.ready)"Beschikbaar" else if(item.enabled)"Ingesteld · nog niet beschikbaar" else "Uitgeschakeld",style=MaterialTheme.typography.bodySmall)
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
    },confirmButton={TextButton(onClick=close){Text("Sluiten")}})
}
