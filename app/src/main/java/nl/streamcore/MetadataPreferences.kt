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
