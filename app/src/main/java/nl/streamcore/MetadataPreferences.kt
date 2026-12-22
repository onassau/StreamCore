package nl.streamcore

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Local preferences only; no external account or service identifiers. */
internal class MetadataPreferences(context:Context) {
    private val prefs=context.applicationContext.getSharedPreferences("metadata_preferences",Context.MODE_PRIVATE)
    fun automatic()=prefs.getBoolean("automatic",false)
    fun setAutomatic(value:Boolean){prefs.edit().putBoolean("automatic",value).apply();revision.update{it+1}}
    fun visibleAutomatic()=prefs.getBoolean("visible_automatic",false)
    fun setVisibleAutomatic(value:Boolean){prefs.edit().putBoolean("visible_automatic",value).apply();revision.update{it+1}}
    fun minimizedAutomatic()=prefs.getBoolean("minimized_automatic",false)
    fun setMinimizedAutomatic(value:Boolean){prefs.edit().putBoolean("minimized_automatic",value).apply();revision.update{it+1}}
    fun inspection()=prefs.getBoolean("stream_inspection",false)
    fun setInspection(value:Boolean){prefs.edit().putBoolean("stream_inspection",value).apply();revision.update{it+1}}
    fun manualInterval()=prefs.getInt("manual_interval_ms",0).coerceIn(0,10_000)
    fun learnedInterval()=prefs.getInt("learned_interval_ms",2000).coerceIn(100,10_000)
    fun setManualInterval(value:Int){require(value==0 || value in 100..10_000 && value%100==0);prefs.edit().putInt("manual_interval_ms",value).apply();MetadataRateControl.revision.value++}
    fun learnInterval(value:Int){if(value in 100..10_000 && value%100==0 && value!=learnedInterval()){prefs.edit().putInt("learned_interval_ms",value).apply();MetadataRateControl.revision.value++}}
    fun language()=metadataLanguage(prefs.getString("language",null))
    fun setLanguage(value:String){
        require(value in metadataLanguages)
        prefs.edit().putString("language",value).apply()
        revision.update{it+1}
    }
    companion object {
        private val revision=MutableStateFlow(0L)
        val changes=revision.asStateFlow()
        fun connectionChanged(){revision.update{it+1}}
    }
}
