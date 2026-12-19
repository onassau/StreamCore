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
import kotlinx.coroutines.*

internal fun playbackPreferences(context:Context):PlaybackPreferences {
    val prefs=context.getSharedPreferences("player-preferences",Context.MODE_PRIVATE)
    val profile=PlaybackProfile.entries.find{it.name==prefs.getString("smart-profile",null)}
        ?: PlaybackProfile.BALANCED
    val hdr=runCatching{context.getSystemService(DisplayManager::class.java)
        ?.getDisplay(Display.DEFAULT_DISPLAY)?.isHdr}.getOrNull()
    return PlaybackPreferences(profile,prefs.getString("audio","").orEmpty(),
        if(prefs.getBoolean("textOff",false))"" else prefs.getString("text","").orEmpty(),hdr)
}

@Composable internal fun SmartPlaybackSettings(){
    val app=LocalContext.current.applicationContext
    val prefs=remember(app){app.getSharedPreferences("player-preferences",Context.MODE_PRIVATE)}
    var profile by remember{mutableStateOf(playbackPreferences(app).profile)}
    var audio by remember{mutableStateOf(prefs.getString("audio","").orEmpty())}
    var subtitles by remember{mutableStateOf(if(prefs.getBoolean("textOff",false))"off" else prefs.getString("text","").orEmpty())}
    var message by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    HorizontalDivider()
    Text("Slim afspelen",style=MaterialTheme.typography.titleSmall)
    Text("Kies wat bij meerdere bevestigde versies telt. De talen gelden ook voor de speler.",style=MaterialTheme.typography.bodySmall)
    Column{
        for(p in PlaybackProfile.entries)Row(verticalAlignment=Alignment.CenterVertically){
            RadioButton(selected=profile==p,onClick={profile=p;prefs.edit().putString("smart-profile",p.name).apply()})
            Text(p.label)
        }
    }
    LanguageMenu("Audio",audio,false){audio=it;prefs.edit().putString("audio",it).apply()}
    LanguageMenu("Ondertiteling",subtitles,true){
        subtitles=it
        val editor=prefs.edit().putBoolean("textOff",it=="off")
        if(it!="off")editor.putString("text",it)
        editor.apply()
    }
    Text("Alleen lokaal. De laatste 7 dagen tellen mee. Er worden geen andere streams geopend.",style=MaterialTheme.typography.bodySmall)
    TextButton(onClick={
        scope.launch{
            try{
                withContext(Dispatchers.IO){Store(app).clearPlaybackEvidence()}
                message="Afspeelmetingen gewist. Kijkposities zijn bewaard."
            }catch(e:CancellationException){throw e}
            catch(_:Exception){message="Wissen mislukt."}
        }
    }){Text("Lokale afspeelmetingen wissen")}
    if(message.isNotEmpty())Text(message,style=MaterialTheme.typography.bodySmall)
}

@Composable private fun LanguageMenu(label:String,selected:String,canDisable:Boolean,change:(String)->Unit){
    var open by remember{mutableStateOf(false)}
    val options=languageOptions()+if(canDisable)listOf("off" to "Uit") else emptyList()
    Box{
        OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){
            Text(label+" · "+(options.find{it.first==selected}?.second ?: selected))
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false}){
            options.forEach{(value,title)->DropdownMenuItem(text={Text(title)},onClick={change(value);open=false})}
        }
    }
}
