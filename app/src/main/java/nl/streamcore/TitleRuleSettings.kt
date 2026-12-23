package nl.streamcore

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextDecoration
import java.util.Locale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Shared display rules, explicitly approved by the device owner; independent of identity storage. */
internal class TitleRulePreferences(context:Context,storage:String="title_rules_v1",private val profilesStorage:String="local_profiles"){
    private val app=context.applicationContext
    private val prefs=app.getSharedPreferences(storage,Context.MODE_PRIVATE)
    fun read():Set<String> = prefs.getStringSet("approved",emptySet()).orEmpty().filter{validTitleRule(it) || TitlePatternRule.decode(it)!=null}.sorted().take(32).toSet()
    fun set(marker:String,enabled:Boolean):Boolean=synchronized(lock){
        if(!runCatching{LocalProfiles(app,profilesStorage).read().selected.owner}.getOrDefault(false) || !(validTitleRule(marker) || TitlePatternRule.decode(marker)!=null))return@synchronized false
        val current=read()
        val next=if(enabled)current+marker else current-marker
        if(next.size>32)return@synchronized false
        val saved=prefs.edit().putStringSet("approved",next).commit()
        if(saved)revision.update{it+1}
        saved
    }
    companion object{
        private val lock=Any()
        private val revision=MutableStateFlow(0L)
        val changes=revision.asStateFlow()
    }
}
@Composable internal fun rememberTitleRules():Set<String>{
    val context=LocalContext.current.applicationContext
    val revision by TitleRulePreferences.changes.collectAsState()
    return remember(context,revision){TitleRulePreferences(context).read()}
}
@Composable internal fun TitleRuleDialog(vm:MainModel,back:(()->Unit)?=null,onClose:()->Unit){
    if(!vm.ownsDevice)return
    val context=LocalContext.current.applicationContext
    val rules=rememberTitleRules()
    val prefs=remember(context){TitleRulePreferences(context)}
    val sources=vm.sources.filter{it.enabled}.map{it.id}.take(128)
    var error by remember{mutableStateOf(false)}
    var pattern by remember{mutableStateOf("")}
    var action by remember{mutableStateOf(TitleRuleAction.NONE)}
    var lang by remember{mutableStateOf("NL")}
    var strip by remember{mutableStateOf(true)}
    var sample by remember{mutableStateOf("Robin Robin [NL GESPROKEN]")}
    val draft=TitlePatternRule(pattern,action,lang,strip)
    val preview=remember(sample,rules,draft){applyTitlePatterns(sample,rules+listOfNotNull(draft.takeIf{it.valid()}?.encode()))}
    // Reset on source/rule changes; cancellation of the previous scope must not publish stale proposals.
    var suggestions by remember(sources,rules){mutableStateOf<List<TitleRuleSuggestion>>(emptyList())}
    LaunchedEffect(sources,rules){
        val next=try{
            if(sources.isEmpty())emptyList() else suggestTitleRules(vm.dao.titleRuleSamples(sources),rules)
        }catch(e:CancellationException){throw e}
        catch(_:Exception){error=true;emptyList()}
        suggestions=next
    }
    AlertDialog(onDismissRequest=back ?: onClose,title={SettingsHeader("Titelregels",back ?: onClose,onClose,enabled=true)} ,text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Pas lokale titelpatronen toe voor zoek- en metadatavoorbereiding. Originele brongegevens en bestaande matchbeslissingen blijven intact.")
            OutlinedTextField(pattern,{pattern=it.take(96)},label={Text("Zoekterm")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Text("Letterlijke tekst, *[*]*, *(*)*, * 19##* of * 20##*",style=MaterialTheme.typography.bodySmall)
            for(option in TitleRuleAction.entries){
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                    RadioButton(selected=action==option,onClick={action=option})
                    Text(when(option){TitleRuleAction.NONE->"Geen extractie";TitleRuleAction.AUDIO->"Audio (providerclaim)";TitleRuleAction.SUBTITLE->"Ondertiteling (providerclaim)";TitleRuleAction.ALTERNATIVE->"Mogelijke alternatieve titel";TitleRuleAction.YEAR->"Zoekjaar"})
                }
            }
            if(action in setOf(TitleRuleAction.AUDIO,TitleRuleAction.SUBTITLE))OutlinedTextField(lang,{lang=it.uppercase(Locale.ROOT).take(3)},label={Text("Taalcode")},singleLine=true)
            Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Checkbox(strip,{strip=it});Text("Wegfilteren bij titelvoorbereiding")}
            OutlinedTextField(sample,{sample=it.take(1024)},label={Text("Testtitel")},modifier=Modifier.fillMaxWidth())
            Text(buildAnnotatedString{
                sample.forEachIndexed{i,ch->withStyle(SpanStyle(color=if(preview.removed.any{i in it})MaterialTheme.colorScheme.error else Color(0xFF2E7D32),textDecoration=if(preview.removed.any{i in it})TextDecoration.LineThrough else TextDecoration.None)){append(ch)}}
            })
            Text("Zoektitel: "+preview.cleaned)
            if(preview.alternatives.isNotEmpty())Text("Alternatief: "+preview.alternatives.joinToString())
            if(preview.years.isNotEmpty())Text("Zoekjaar: "+preview.years.joinToString())
            if(preview.claims.isNotEmpty())Text(preview.claims.joinToString{it.label()})
            Button(enabled=draft.valid() && rules.size<32,onClick={error=!prefs.set(draft.encode(),true);if(!error)pattern=""}){Text("Regel toevoegen")}
            if(error)Text("Wijziging of lokale analyse mislukt.",color=MaterialTheme.colorScheme.error)
            Text("Actieve regels",style=MaterialTheme.typography.titleSmall)
            if(rules.isEmpty())Text("Geen aangepaste regels")
            rules.sorted().forEach{marker->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                Text(TitlePatternRule.decode(marker)?.let{it.pattern+" · "+it.action.name+if(it.strip)" · filter" else ""} ?: marker,Modifier.weight(1f));TextButton(onClick={error=!prefs.set(marker,false)}){Text("Ongedaan maken")}
            }}
            Text("Voorstellen",style=MaterialTheme.typography.titleSmall)
            if(suggestions.isEmpty())Text("Geen terugkerende markeringen aangetroffen in de lokale steekproef.")
            suggestions.forEach{item->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                Text(item.marker+" · "+item.titles+" titels",Modifier.weight(1f))
                TextButton(enabled=rules.size<32,onClick={error=!prefs.set(item.marker,true)}){Text("Goedkeuren")}
            }}
        }
    },confirmButton={})
}
