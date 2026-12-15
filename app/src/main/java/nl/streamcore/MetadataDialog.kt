package nl.streamcore

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Flat bounded extras; deliberately no URI grants, provider account fields or stream URLs. */
internal fun metadataIntent(q:MetadataQuery,nonce:String):Intent {
    require(q.valid())
    return Intent(MetadataProtocol.ACTION).putExtra("version",MetadataProtocol.VERSION)
        .putExtra("nonce",nonce).putExtra("title",q.title).putExtra("kind",q.kind)
        .putExtra("year",q.year ?: 0).putExtra("language",q.language)
}
internal fun metadataResult(data:Intent?,nonce:String,kind:String):MetadataRecord?=runCatching {
    require(data!=null && nonce.isNotBlank() && data.getIntExtra("version",-1)==MetadataProtocol.VERSION &&
        data.getStringExtra("nonce")==nonce)
    MetadataRecord(data.getStringExtra("provider").orEmpty(),data.getStringExtra("externalId").orEmpty(),
        data.getStringExtra("title").orEmpty(),data.getStringExtra("kind").orEmpty(),
        data.getIntExtra("year",0).takeIf{it!=0},data.getStringExtra("overview").orEmpty(),
        if(data.hasExtra("rating"))data.getDoubleExtra("rating",Double.NaN) else null,
        if(data.hasExtra("votes"))data.getIntExtra("votes",-1) else null)
        .takeIf{it.valid() && it.kind==kind}
}.getOrNull()

@Composable internal fun MetadataDialog(media:Media,onClose:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val query=remember(media){metadataQuery(media)}
    val key=remember(media){metadataCacheKey(media,query.language)}
    var title by rememberSaveable(key){mutableStateOf(query.title)}
    var pending by rememberSaveable(key){mutableStateOf("")}
    var candidate by remember{mutableStateOf<MetadataRecord?>(null)}
    var saved by remember{mutableStateOf<MetadataRecord?>(null)}
    var message by remember{mutableStateOf<String?>(null)}
    var loading by remember{mutableStateOf(true)}
    suspend fun cache():MetadataCache=withContext(Dispatchers.IO){
        MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto())
    }
    LaunchedEffect(key){
        try{val c=cache();saved=withContext(Dispatchers.IO){c.read(key)}}
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){message="Lokale metadata niet beschikbaar."}
        finally{loading=false}
    }
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){ result->
        val nonce=pending
        pending=""
        if(result.resultCode==Activity.RESULT_OK){
            candidate=metadataResult(result.data,nonce,media.kind.name)
            if(candidate==null)message="Ongeldig antwoord van metadata-app."
        }
    }
    AlertDialog(onDismissRequest=onClose,title={Text("Metadata")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(media.title,style=MaterialTheme.typography.titleMedium)
            query.year?.let{Text("Jaar: $it")}
            if(media.description.isNotBlank())Text(media.description.take(2000))
            if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
            saved?.let{record->
                Text("Lokaal opgeslagen · "+record.provider,style=MaterialTheme.typography.labelMedium)
                Text(record.title)
                record.rating?.let{Text("Waardering: $it / 10")}
                Text(record.overview)
                TextButton(onClick={scope.launch{
                    try{val c=cache();withContext(Dispatchers.IO){c.remove(key)};saved=null}
                    catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(_:Exception){message="Verwijderen mislukt."}
                }}){Text("Metadata verwijderen")}
            }
            HorizontalDivider()
            Text("Optionele metadata-app",style=MaterialTheme.typography.titleSmall)
            Text("Je kiest zelf een geïnstalleerde app. Alleen onderstaande titel, mediatype, jaar en taal worden gedeeld. Er worden geen IPTV-inloggegevens of streamlinks gedeeld.")
            OutlinedTextField(value=title,onValueChange={title=it.take(MetadataProtocol.MAX_TITLE)},label={Text("Zoektitel")},singleLine=true)
            TextButton(enabled=title.isNotBlank() && pending.isEmpty(),onClick={
                val q=query.copy(title=title.trim())
                if(!q.valid()){message="Ongeldige zoektitel.";return@TextButton}
                val nonce=UUID.randomUUID().toString()
                val intent=metadataIntent(q,nonce)
                if(intent.resolveActivity(context.packageManager)==null){message="Geen compatibele metadata-app geïnstalleerd.";return@TextButton}
                pending=nonce
                try{launcher.launch(Intent.createChooser(intent,"Kies metadata-app"))}
                catch(_:Exception){pending="";message="Metadata-app kon niet worden geopend."}
            }){Text("Kies metadata-app")}
            candidate?.let{record->
                HorizontalDivider()
                Text("Resultaat van "+record.provider,style=MaterialTheme.typography.titleSmall)
                Text(record.title+" "+(record.year?.toString() ?: ""))
                if(!metadataMatches(query.copy(title=title.trim()),record))Text("Titel of jaar wijkt af. Controleer de match.")
                Text(record.overview)
                Row{
                    TextButton(onClick={candidate=null}){Text("Negeren")}
                    TextButton(enabled=!loading,onClick={scope.launch{
                        try{val c=cache();withContext(Dispatchers.IO){c.save(key,record)};saved=record;candidate=null}
                        catch(e:kotlinx.coroutines.CancellationException){throw e}
                        catch(_:Exception){message="Opslaan mislukt."}
                    }}){Text("Match opslaan")}
                }
            }
            message?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
        }
    },confirmButton={TextButton(onClick=onClose){Text("Sluiten")}})
}
