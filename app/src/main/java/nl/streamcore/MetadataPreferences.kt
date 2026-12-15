package nl.streamcore

import android.content.Context

/** Local preferences only; no external account or service identifiers. */
internal class MetadataPreferences(context:Context) {
    private val prefs=context.applicationContext.getSharedPreferences("metadata_preferences",Context.MODE_PRIVATE)
    fun language()=metadataLanguage(prefs.getString("language",null))
    fun setLanguage(value:String){
        require(value in metadataLanguages)
        prefs.edit().putString("language",value).apply()
    }
}
