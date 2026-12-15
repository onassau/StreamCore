package nl.streamcore

import android.content.Context

enum class BrowseSort(val label:String,val shortLabel:String=label) {
    TITLE_ASC("A–Z"), TITLE_DESC("Z–A"), PROVIDER_ORDER("Provider-volgorde","Provider"), MANUAL("Handmatige volgorde","Handmatig"),
    ADDED_NEW("Provider toegevoegd · nieuw–oud","Toegevoegd ↓"), ADDED_OLD("Provider toegevoegd · oud–nieuw","Toegevoegd ↑"),
    RELEASE_NEW("Releasedatum · nieuw–oud","Release ↓"), RELEASE_OLD("Releasedatum · oud–nieuw","Release ↑"),
    SEEN_NEW("Lokaal voor het eerst gezien · nieuw–oud","Gezien ↓"), SEEN_OLD("Lokaal voor het eerst gezien · oud–nieuw","Gezien ↑")
}
data class BrowseChoice(val group:String="",val sort:BrowseSort=BrowseSort.TITLE_ASC,val favorites:Boolean=false)

/** Local UI preferences, scoped to media kind and selected source. No provider URLs or credentials. */
class BrowsePreferences(context:Context) {
    private val prefs=context.applicationContext.getSharedPreferences("catalog-browse",Context.MODE_PRIVATE)
    private fun prefix(kind:MediaKind,source:String)=kind.name+":"+source+":"
    fun source(kind:MediaKind):String=prefs.getString(kind.name+":source","").orEmpty()
    fun setSource(kind:MediaKind,source:String){prefs.edit().putString(kind.name+":source",source).apply()}
    fun read(kind:MediaKind,source:String):BrowseChoice {
        val p=prefix(kind,source)
        val sort=BrowseSort.entries.firstOrNull{it.name==prefs.getString(p+"sort",null)} ?: BrowseSort.TITLE_ASC
        return BrowseChoice(prefs.getString(p+"group","").orEmpty(),sort,prefs.getBoolean(p+"favorites",false))
    }
    fun write(kind:MediaKind,source:String,choice:BrowseChoice) {
        val p=prefix(kind,source)
        prefs.edit().putString(p+"group",choice.group).putString(p+"sort",choice.sort.name).putBoolean(p+"favorites",choice.favorites).apply()
    }
}
