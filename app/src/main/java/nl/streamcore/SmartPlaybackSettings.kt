package nl.streamcore

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.*

internal fun smartPlaybackEnabled(context:Context,profile:ProfileContext=ProfileContext.LOCAL)=profilePrefs(context,"player-preferences",profile).getBoolean("smart-enabled",true)
internal fun languagePreferencesEnabled(context:Context,profile:ProfileContext=ProfileContext.LOCAL)=profilePrefs(context,"player-preferences",profile).getBoolean("language-enabled",true)
internal fun playbackPreferences(context:Context,owner:ProfileContext=ProfileContext.LOCAL):PlaybackPreferences {
    val prefs=profilePrefs(context,"player-preferences",owner)
    val profile=PlaybackProfile.entries.find{it.name==prefs.getString("smart-profile",null)} ?: PlaybackProfile.BALANCED
    val hdr=runCatching{context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.isHdr}.getOrNull()
    val language=languagePreferencesEnabled(context,owner)
    val textOff=prefs.getBoolean("textOff",false)
    return PlaybackPreferences(profile,if(language)prefs.getString("audio","").orEmpty() else "",
        if(language && !textOff)prefs.getString("text","").orEmpty() else "",hdr,
        if(language)prefs.getString("audio2","").orEmpty() else "",
        if(language && !textOff)prefs.getString("text2","").orEmpty() else "")
}

internal fun preferredLanguageOrder(first:String,second:String,original:String?):List<String> =
    listOf(first,second).map{if(it=="original")original.orEmpty() else it}.filter{it.isNotBlank() && it!="off"}.distinct()

internal suspend fun originalLanguage(context:Context,media:Media):String? {
    if(!media.hasDetails())return null
    return try{withContext(Dispatchers.IO){
        val cache=MetadataCache(MetadataCacheDb.get(context),Store(context).catalogCrypto())
        val key=metadataCacheKey(media,MetadataPreferences(context).language())
        val match=cache.match(key)
        cache.read(key)?.takeIf{it.kind==media.kind.name && (match==null || match.sourceYear==media.identity().year)}?.details?.originalLanguage
    }}catch(e:CancellationException){throw e}catch(_:Exception){null}
}

@Composable internal fun SettingsToggle(title:String,enabled:Boolean,onChange:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
        Switch(checked=enabled,onCheckedChange=onChange,modifier=Modifier.semantics{contentDescription=title})
    }
}

@Composable internal fun SmartPlaybackSettings(owner:ProfileContext=ProfileContext.LOCAL,canClearEvidence:Boolean=true){
    val app=LocalContext.current.applicationContext
    val prefs=remember(app,owner){profilePrefs(app,"player-preferences",owner)}
    var enabled by remember{mutableStateOf(smartPlaybackEnabled(app,owner))}
    var profile by remember{mutableStateOf(playbackPreferences(app,owner).profile)}
    var message by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    SettingsToggle(tr("Slim afspelen"),enabled){enabled=it;prefs.edit().putBoolean("smart-enabled",it).apply()}
    Text(tr("Kies wat bij meerdere bevestigde versies telt. Uit: je kiest zelf een stream."),style=MaterialTheme.typography.bodySmall)
    for(p in PlaybackProfile.entries)Row(verticalAlignment=Alignment.CenterVertically){
        RadioButton(selected=profile==p,enabled=enabled,onClick={profile=p;prefs.edit().putString("smart-profile",p.name).apply()})
        Text(p.label,color=if(enabled)LocalContentColor.current else MaterialTheme.colorScheme.onSurface.copy(alpha=.38f))
    }
    Text(tr("Alleen lokaal. De laatste 7 dagen tellen mee. Er worden geen andere streams geopend."),style=MaterialTheme.typography.bodySmall)
    if(canClearEvidence)TextButton(onClick={
        scope.launch{
            try{withContext(Dispatchers.IO){Store(app).clearPlaybackEvidence()};message=tr("Afspeelmetingen gewist. Kijkposities zijn bewaard.")}
            catch(e:CancellationException){throw e}
            catch(_:Exception){message=tr("Wissen mislukt.")}
        }
    }){Text(tr("Lokale afspeelmetingen wissen"))}
    if(message.isNotEmpty())Text(message,style=MaterialTheme.typography.bodySmall)
}
/** Profile-scoped audio and subtitle order; also read by smart playback. */
@Composable internal fun LanguageSettings(owner:ProfileContext=ProfileContext.LOCAL){
    val app=LocalContext.current.applicationContext
    val prefs=remember(app,owner){profilePrefs(app,"player-preferences",owner)}
    var languages by remember{mutableStateOf(languagePreferencesEnabled(app,owner))}
    var audio by remember{mutableStateOf(prefs.getString("audio","").orEmpty())}
    var audio2 by remember{mutableStateOf(prefs.getString("audio2","").orEmpty())}
    var subtitles by remember{mutableStateOf(if(prefs.getBoolean("textOff",false))"off" else prefs.getString("text","").orEmpty())}
    var subtitles2 by remember{mutableStateOf(prefs.getString("text2","").orEmpty())}
    SettingsToggle(tr("Voorkeur taal & ondertiteling"),languages){languages=it;prefs.edit().putBoolean("language-enabled",it).apply()}
    Text(tr("De speler probeert eerst voorkeur 1 en daarna voorkeur 2. Origineel gebruikt bekende lokale metadata. Bij slim afspelen tellen de voorkeuren ook mee in de score."),style=MaterialTheme.typography.bodySmall)
    LanguageMenu(tr("Audio 1"),audio,languages,true,false){audio=it;prefs.edit().putString("audio",it).apply()}
    LanguageMenu(tr("Audio 2"),audio2,languages,true,false){audio2=it;prefs.edit().putString("audio2",it).apply()}
    LanguageMenu(tr("Ondertiteling 1"),subtitles,languages,false,true){
        subtitles=it;prefs.edit().putBoolean("textOff",it=="off").putString("text",if(it=="off")"" else it).apply()
    }
    LanguageMenu(tr("Ondertiteling 2"),subtitles2,languages && subtitles!="off",false,false){subtitles2=it;prefs.edit().putString("text2",it).apply()}
}

@Composable private fun LanguageMenu(label:String,selected:String,enabled:Boolean,original:Boolean,canDisable:Boolean,change:(String)->Unit){
    var open by remember{mutableStateOf(false)}
    val options=languageOptions()+(if(original)listOf("original" to tr("Origineel")) else emptyList())+
        (if(canDisable)listOf("off" to tr("Uit")) else emptyList())
    Box{
        OutlinedButton(onClick={open=true},enabled=enabled,modifier=Modifier.fillMaxWidth()){
            Text(label+" · "+flagged(selected,options.find{it.first==selected}?.second ?: selected))
        }
        DropdownMenu(expanded=open && enabled,onDismissRequest={open=false}){
            options.forEach{(value,title)->DropdownMenuItem(text={Text(flagged(value,title))},onClick={change(value);open=false})}
        }
    }
}
