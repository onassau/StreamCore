package nl.streamcore

import android.content.Context
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.SecureFlagPolicy
import kotlinx.coroutines.flow.MutableStateFlow

/** Explicit device-owner preference; default and non-owner behavior stay secure. */
internal class CapturePolicy(context:Context,storage:String="device-policy",private val profilesStorage:String="local_profiles"){
    private val app=context.applicationContext
    private val prefs=app.getSharedPreferences(storage,Context.MODE_PRIVATE)
    fun allowed():Boolean=runCatching{
        LocalProfiles(app,profilesStorage).read().active==ProfileContext.LOCAL && prefs.getBoolean("allow-protected-capture",false)
    }.getOrDefault(false)
    fun setAllowed(value:Boolean){
        require(LocalProfiles(app,profilesStorage).read().active==ProfileContext.LOCAL)
        check(prefs.edit().putBoolean("allow-protected-capture",value).commit())
        revision.value++
    }
    companion object{val revision=MutableStateFlow(0L)}
}
@Composable internal fun protectedCapturePolicy():SecureFlagPolicy{
    val context=LocalContext.current
    val revision by CapturePolicy.revision.collectAsState()
    val policy=remember(context,revision){CapturePolicy(context)}
    val allowed=policy.allowed()
    return if(allowed)SecureFlagPolicy.SecureOff else SecureFlagPolicy.SecureOn
}
@Composable internal fun CapturePolicySettings(){
    val context=LocalContext.current
    val policy=remember(context){CapturePolicy(context)}
    var allowed by remember{mutableStateOf(policy.allowed())}
    var confirm by remember{mutableStateOf(false)}
    DetailSection("Beleid, privacy en wetgeving"){
        SettingsToggle("Screenshots en schermopnames toestaan",allowed){value->
            if(value)confirm=true else{policy.setAllowed(false);allowed=false}
        }
        Text("Beschermde StreamCore-schermen kunnen persoonlijke gegevens en providerinformatie bevatten. Android- en DRM-beperkingen blijven gelden.",style=MaterialTheme.typography.bodySmall)
    }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Schermopnames toestaan?")},text={Text("Je kunt gevoelige gegevens zichtbaar maken in screenshots en opnames. Deel nooit providercredentials.")},
        confirmButton={TextButton(onClick={policy.setAllowed(true);allowed=true;confirm=false}){Text("Toestaan")}},
        dismissButton={TextButton(onClick={confirm=false}){Text("Annuleren")}})
}
