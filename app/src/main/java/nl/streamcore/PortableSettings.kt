package nl.streamcore

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject
import org.json.JSONArray
import java.io.ByteArrayOutputStream

/** Schema is an allowlist, not a SharedPreferences dump. No trust pins, credentials, IDs or URLs. */
internal object PortableSettings{
    private data class Field(val default:Any,val valid:(Any)->Boolean)
    private fun flag(default:Boolean)=Field(default){it is Boolean}
    private fun number(default:Int,range:IntRange)=Field(default){it is Int && it in range}
    private fun choice(default:String,options:Set<String>)=Field(default){it is String && it in options}
    private fun selected(default:Int,options:Set<Int>)=Field(default){it is Int && it in options}
    private val languages=languageOptions().map{it.first}.toSet()+"original"
    /** Sizes of earlier versions: such a file stays readable, the size becomes the default. */
    private val OLD_SIZES=setOf(10,20)
    private val queueLevels=setOf("0","1","2","3","4")
    private fun set(default:Set<String>,allowed:Set<String>)=Field(default){it is Set<*> && it.all{v->v in allowed}}
    private val fields=mapOf(
        "metadata_preferences" to mapOf("automatic" to flag(false),"visible_automatic" to flag(false),"minimized_automatic" to flag(false),
            "stream_inspection" to flag(true),"manual_header_kib" to Field(0){it is Int && it in 0..MKV_MAX_KIB && it%MKV_STEP_KIB==0},"language" to choice("nl-NL",metadataLanguages.keys),
            "manual_interval_ms" to Field(0){it is Int && it in 0..10_000 && it%100==0}),
        "logical_catalog" to mapOf("progressive_matching" to flag(true),"budget_mib" to selected(50,setOf(25,50,100)),"picture_mib" to selected(512,PICTURE_SIZES),
            "background" to flag(true),"charging_only" to flag(true),"poster_matching" to number(2,0..2),
            "bundle_enabled" to flag(true),"outside_browse" to flag(false)),
        "process_queue" to mapOf("priority_level" to number(3,0..5),"terminal_priorities" to set(emptySet(),processOrder.toSet()),
            "execution_paused" to set(DEFAULT_PAUSED,queueLevels),"terminal_opacity" to Field(1f/3f){it is Float && it.isFinite() && it in 0f..1f}),
        "personal_library" to mapOf("continuity" to flag(true),"history" to flag(true),"series_intelligence" to flag(true),"failover" to flag(false),"movie_watch_filter" to number(0,0..2)),
        "player-preferences" to mapOf("smart-enabled" to flag(true),"language-enabled" to flag(true),"smart-profile" to choice("BALANCED",PlaybackProfile.entries.map{it.name}.toSet()),
            "audio" to choice("",languages),"audio2" to choice("",languages),"text" to choice("",languages-"original"),"text2" to choice("",languages-"original"),"textOff" to flag(false),"autoNext" to flag(true)),
        "catalog_timeline" to mapOf("recording" to flag(true),"days" to selected(30,setOf(7,30,90)),"interval" to selected(12,setOf(3,6,12,24)),"unmetered" to flag(true),"charging" to flag(false),"startup_new" to number(0,0..15)),
        "swipe" to mapOf("filter" to choice("AVAILABLE",AvailabilityFilter.entries.map{it.name}.toSet()),"hide_seen" to flag(true),"hide_rated" to flag(true),
            "maximum" to selected(SwipeOptions.DEFAULT_SIZE,SwipeOptions.SIZES.toSet()+OLD_SIZES),"judged_return" to selected(0,SwipeOptions.RETURNS.toSet()+0),"random" to flag(true),"age" to selected(0,SwipeOptions.AGES.toSet()+0),"autoplay" to flag(false),"sound" to flag(false)),
        "film_series_v1" to mapOf("check" to choice("WEEKLY",SeriesCheck.entries.map{it.name}.toSet())),
        "series-own" to mapOf("suggest" to flag(true)),
        "import-diagnostics" to mapOf("enabled" to flag(true)),
        "discovery" to mapOf("notify" to flag(true),"recommend_history" to flag(false),"follow" to flag(false),"series-order" to choice("RELEASE",setOf("RELEASE","STORY"))),
        "extras_preferences" to mapOf("enabled" to flag(false)),
        SubtitlePreferences.NAME to mapOf("automatic" to flag(true),"hearing" to flag(false),"machine" to flag(false),"size" to Field(1f){it is Float && it in SubtitlePreferences.SIZES}),
        "knowledge_auto_v1" to mapOf("enabled" to flag(false)),
        "device-policy" to mapOf("allow-protected-capture" to flag(false))
    )
    private val browseFields=mapOf(
        "sort" to choice("ADDED_NEW",BrowseSort.entries.map{it.name}.toSet()),
        "layout" to choice("LIST",CatalogLayout.entries.map{it.name}.toSet()),
        "density" to choice("NORMAL",CardDensity.entries.map{it.name}.toSet()),
        "favorites" to flag(false),"yearFrom" to number(0,0..2199),"yearTo" to number(0,0..2199),
        "addedPeriod" to choice("ALL",AddedPeriod.entries.map{it.name}.toSet())
    )
    private fun groups(context:Context):Map<String,Pair<String,Map<String,Field>>>{
        val out=fields.mapValues{(key,value)->key to value}.toMutableMap()
        val browse=BrowsePreferences(context)
        for(kind in listOf(MediaKind.MOVIE,MediaKind.SERIES,MediaKind.TV)){
            val prefix=kind.name+":"+browse.source(kind)+":"
            out["browse_"+kind.name]="catalog-browse" to browseFields.mapKeys{prefix+it.key}
        }
        for(scope in listOf("timeline","episodes")+LibrarySection.entries.map{"library:"+it.name}){
            val prefix="display:$scope:"
            out["display_$scope"]="catalog-browse" to browseFields.mapKeys{prefix+it.key}
        }
        return out
    }
    private fun portableKey(key:String)=key.substringAfterLast(':')
    private fun name(group:String,key:String)=if(group.startsWith("browse_") || group.startsWith("display_"))portableKey(key) else key
    private fun jsonValue(value:Any):Any=if(value is Set<*>)JSONArray(value.toList().sortedBy{it.toString()}) else value
    fun export(context:Context):String{
        require(LocalProfiles(context).read().selected.owner)
        val root=JSONObject()
        groups(context).forEach{(group,pair)->
            val prefs=context.getSharedPreferences(pair.first,Context.MODE_PRIVATE)
            val item=JSONObject()
            pair.second.forEach{(key,field)->
                val stored=prefs.all[key]?.takeIf(field.valid) ?: field.default
                item.put(name(group,key),jsonValue(stored))
            };root.put(group,item)
        }
        return JSONObject().put("schema",1).put("settings",root).toString(2)
    }
    private fun decode(raw:Any,field:Field):Any{
        val value=when(field.default){
            is Boolean->{require(raw is Boolean);raw}
            is Int->{require(raw is Number && raw.toDouble()==raw.toInt().toDouble());raw.toInt()}
            is Float->{require(raw is Number);raw.toFloat()}
            is String->{require(raw is String);raw}
            is Set<*>->{require(raw is JSONArray && raw.length()<=32);(0 until raw.length()).map{require(raw.get(it) is String);raw.getString(it)}.toSet()}
            else->error("Unsupported schema")
        }
        require(field.valid(value));return value
    }
    /** Checks a file that comes with the app; browse settings depend on the device and do not belong in one. */
    internal fun check(doc:JSONObject,name:String){
        require(doc.getInt("schema")==1){name}
        val root=doc.getJSONObject("settings")
        for(group in root.keys())for(key in root.getJSONObject(group).keys()){
            val field=requireNotNull(fields[group]?.get(key)){"$name: $group.$key"}
            decode(root.getJSONObject(group).get(key),field)
        }
    }
    fun import(context:Context,raw:String){
        require(LocalProfiles(context).read().selected.owner && raw.length<=65536)
        val doc=JSONObject(raw)
        require(doc.keys().asSequence().toSet()==setOf("schema","settings") && doc.getInt("schema")==1)
        val root=doc.getJSONObject("settings")
        val definitions=groups(context)
        val writes=mutableListOf<Triple<String,String,Any>>()
        for(group in root.keys()){
            val (storage,definition)=requireNotNull(definitions[group])
            val entries=root.getJSONObject(group)
            val keys=definition.entries.associateBy{name(group,it.key)}
            for(key in entries.keys()){
                val item=requireNotNull(keys[key])
                writes+=Triple(storage,item.key,decode(entries.get(key),item.value))
            }
        }
        // Validate the entire document before any disk write. Merge, never clear unrelated data.
        for((storage,entries) in writes.groupBy{it.first}){
            val edit=context.getSharedPreferences(storage,Context.MODE_PRIVATE).edit()
            for((_,key,value) in entries)when(value){
                is Boolean->edit.putBoolean(key,value)
                is Int->edit.putInt(key,value)
                is Float->edit.putFloat(key,value)
                is String->edit.putString(key,value)
                is Set<*>->edit.putStringSet(key,value.filterIsInstance<String>().toSet())
                else->error("Unsupported schema")
            }
            check(edit.commit())
        }
    }
    /** Everything that keeps a setting in memory reads it again. */
    fun applied(context:Context){MetadataPreferences.connectionChanged();CapturePolicy.revision.value++;PriorityExecution.load(context);IdentityBackground.schedule(context)}
    fun read(context:Context,uri:Uri):String=context.contentResolver.openInputStream(uri)!!.use{input->
        val out=ByteArrayOutputStream();val buffer=ByteArray(4096)
        while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=65536);out.write(buffer,0,n)}
        out.toString("UTF-8")
    }
}
@Composable internal fun PortableSettingsMenu(onApplied:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var menu by remember{mutableStateOf(false)}
    fun notice(text:String)=android.widget.Toast.makeText(context,text,android.widget.Toast.LENGTH_LONG).show()
    var pending by remember{mutableStateOf<String?>(null)}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
        if(uri!=null)scope.launch{
            try{withContext(Dispatchers.IO){context.contentResolver.openOutputStream(uri)!!.use{it.write(PortableSettings.export(context).toByteArray(Charsets.UTF_8))}};notice(tr("Instellingen geëxporteerd."))}
            catch(e:CancellationException){throw e}catch(_:Exception){notice(tr("Exporteren mislukt."))}
        }
    }
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)scope.launch{try{pending=withContext(Dispatchers.IO){PortableSettings.read(context,uri)}}catch(e:CancellationException){throw e}catch(_:Exception){notice(tr("Bestand kon niet worden gelezen."))}}
    }
    Box{
        IconButton(onClick={menu=true}){Icon(Icons.Default.Save,tr("Instellingen importeren of exporteren"))}
        DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
            DropdownMenuItem(text={Text(tr("Exporteren naar JSON"))},onClick={menu=false;export.launch("StreamCore-settings.json")})
            DropdownMenuItem(text={Text(tr("Importeren uit JSON"))},onClick={menu=false;import.launch(arrayOf("application/json","text/plain","application/octet-stream"))})
            Text(tr("Zonder accounts, sleutels, provider-URL’s, koppelingen of catalogusdata."),Modifier.widthIn(max=260.dp).padding(horizontal=12.dp,vertical=8.dp),style=MaterialTheme.typography.bodySmall)
        }
    }
    pending?.let{data->
        AlertDialog(onDismissRequest={pending=null},title={Text(tr("Instellingen toepassen?"))},
            text={Text(tr("Dit kan metadata-aanvragen, achtergrondwerk, MKV-inspectie en schermopnames inschakelen. Vertrouw alleen bestanden die je zelf hebt gecontroleerd. De app wordt opnieuw geopend."))},
            confirmButton={TextButton(onClick={pending=null;scope.launch{
                try{withContext(Dispatchers.IO){PortableSettings.import(context,data)};PortableSettings.applied(context);onApplied()}
                catch(e:CancellationException){throw e}catch(_:Exception){notice(tr("Ongeldig of niet-ondersteund instellingenbestand."))}
            }}){Text(tr("Toepassen"))}},dismissButton={TextButton(onClick={pending=null}){Text(tr("Annuleren"))}})
    }
}
