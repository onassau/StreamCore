package nl.streamcore

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Local preferences only; no external account or service identifiers. */
internal class MetadataPreferences(context:Context) {
    private val prefs=context.applicationContext.getSharedPreferences("metadata_preferences",Context.MODE_PRIVATE)
    fun language()=metadataLanguage(prefs.getString("language",null))
    fun setLanguage(value:String){
        require(value in metadataLanguages)
        prefs.edit().putString("language",value).apply()
        revision.update{it+1}
    }
    companion object {
        private val revision=MutableStateFlow(0L)
        val changes=revision.asStateFlow()
    }
}
