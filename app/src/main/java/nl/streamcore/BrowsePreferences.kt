package nl.streamcore

import android.content.Context

/**
 * [ADDED_NEW] is the standard order and keeps its stored name: rails and the featured titles put new and popular first
 * ([CatalogRanking]); one long list has the newest first. [ADDED_LATEST] is the strict order by date, for who asks for it.
 */
enum class BrowseSort(private val nl:String,private val nlShort:String=nl) {
    ADDED_NEW("Nieuw en populair"), TITLE_ASC("A–Z"), TITLE_DESC("Z–A"), PROVIDER_ORDER("Provider-volgorde","Provider"), MANUAL("Handmatige volgorde","Handmatig"),
    ADDED_LATEST("Provider toegevoegd · nieuw–oud","Toegevoegd ↓"), ADDED_OLD("Provider toegevoegd · oud–nieuw","Toegevoegd ↑"),
    RELEASE_NEW("Releasedatum · nieuw–oud","Release ↓"), RELEASE_OLD("Releasedatum · oud–nieuw","Release ↑"),
    SEEN_NEW("Lokaal voor het eerst gezien · nieuw–oud","Gezien ↓"), SEEN_OLD("Lokaal voor het eerst gezien · oud–nieuw","Gezien ↑");
    val label get()=tr(nl);val shortLabel get()=tr(nlShort)
    /** The name that the queries know. */
    internal val query get()=if(this==ADDED_LATEST)ADDED_NEW.name else name
    internal companion object{
        /** Channels have no release or popularity, so for them the standard is simply the date. */
        fun choices(ranked:Boolean)=if(ranked)entries.toList() else entries-ADDED_LATEST
    }
}
enum class CatalogLayout { LIST, GRID }
enum class CardDensity(private val nl:String,val width:Int) {
    LARGE("Groot",144), NORMAL("Normaal",100), COMPACT("Compact",72);
    val label get()=tr(nl)
}
data class BrowseChoice(val group:String="",val sort:BrowseSort=BrowseSort.ADDED_NEW,val favorites:Boolean=false,val layout:CatalogLayout=CatalogLayout.LIST,val density:CardDensity=CardDensity.NORMAL,val excludedRegions:Set<String> = emptySet(),val groupRegion:String="",val yearFrom:Int?=null,val yearTo:Int?=null,val addedPeriod:AddedPeriod=AddedPeriod.ALL,val metadata:MetadataFilterChoice=MetadataFilterChoice())

/** Local UI preferences, scoped to media kind and selected source. No provider URLs or credentials. */
class BrowsePreferences(context:Context,profile:ProfileContext=ProfileContext.LOCAL) {
    private val prefs=context.applicationContext.getSharedPreferences(if(profile==ProfileContext.LOCAL)"catalog-browse" else "catalog-browse:"+profile.id,Context.MODE_PRIVATE)
    private fun prefix(kind:MediaKind,source:String)=kind.name+":"+source+":"
    internal fun railMode(kind:MediaKind):CatalogRailMode=CatalogRailMode.entries.firstOrNull{it.name==prefs.getString(kind.name+":railMode",null)} ?: CatalogRailMode.CHANNEL
    internal fun setRailMode(kind:MediaKind,mode:CatalogRailMode){prefs.edit().putString(kind.name+":railMode",mode.name).apply()}
    /** Everything below each other reads best as small covers; the choice stays free afterwards. */
    internal fun flatChoice(choice:BrowseChoice)=choice.copy(layout=CatalogLayout.GRID,density=CardDensity.COMPACT)
    internal fun genreRules():List<GenreRailRule> = parseGenreRules(prefs.getString("genreRails",null) ?: defaultGenreRulesText) ?: parseGenreRules(defaultGenreRulesText).orEmpty()
    internal fun writeGenreRules(rules:List<GenreRailRule>){prefs.edit().putString("genreRails",formatGenreRules(rules)).apply()}
    internal fun channelRules():List<ChannelRailRule> = prefs.getString("channelRails",null)?.let(::parseChannelRules) ?: defaultChannelRules
    internal fun writeChannelRules(rules:List<ChannelRailRule>){prefs.edit().putString("channelRails",formatChannelRules(rules)).apply()}
    internal fun railLayout(kind:MediaKind,mode:CatalogRailMode):RailLayout=parseRailLayout(prefs.getString(kind.name+":railLayout:"+mode.name,null).orEmpty())
    internal fun writeRailLayout(kind:MediaKind,mode:CatalogRailMode,layout:RailLayout){prefs.edit().putString(kind.name+":railLayout:"+mode.name,formatRailLayout(layout)).apply()}
    fun source(kind:MediaKind):String=prefs.getString(kind.name+":source","").orEmpty()
    fun setSource(kind:MediaKind,source:String){prefs.edit().putString(kind.name+":source",source).apply()}
    /** What a tab on the bottom bar shows when it is pressed: all sources, no filters, the standard order and view. */
    internal fun startOver(kind:MediaKind){
        for(id in setOf("",source(kind))){
            write(kind,id,read(kind,id).startOver())
            if(kind==MediaKind.TV)writeTvNavigation(id,TvNavigation())
        }
        setSource(kind,"");prefs.edit().remove(kind.name+":railMode").apply()
    }
    /** The featured title that is there at once the next time. Only which stream it is: the title and picture come from the catalog. */
    internal fun featured(kind:MediaKind):FeaturedRef?=parseFeatured(prefs.getString(kind.name+":featured",null))
    internal fun setFeatured(kind:MediaKind,value:FeaturedRef){if(featured(kind)!=value)prefs.edit().putString(kind.name+":featured",formatFeatured(value)).apply()}
    /** Channels or guide. Two ways to look at the same channels, so it stays as chosen when the tab starts over. */
    internal fun tvView():TvView=TvView.entries.firstOrNull{it.name==prefs.getString("TV:view",null)} ?: TvView.CHANNELS
    internal fun setTvView(view:TvView){prefs.edit().putString("TV:view",view.name).apply()}
    fun readTvNavigation(source:String):TvNavigation{
        val p=prefix(MediaKind.TV,source)+"menu:"
        return TvNavigation(prefs.getString(p+"country",null),prefs.getString(p+"category",null),
            prefs.getStringSet(p+"expanded",emptySet()).orEmpty().toSet(),prefs.getString(p+"anchor",null),
            prefs.getInt(p+"index",0).coerceAtLeast(0),prefs.getInt(p+"offset",0).coerceAtLeast(0))
    }
    fun writeTvNavigation(source:String,value:TvNavigation){
        val p=prefix(MediaKind.TV,source)+"menu:"
        prefs.edit().putString(p+"country",value.country).putString(p+"category",value.category)
            .putStringSet(p+"expanded",value.expanded.toSet()).putString(p+"anchor",value.anchorKey)
            .putInt(p+"index",value.anchorIndex).putInt(p+"offset",value.anchorOffset).apply()
    }
    fun readDisplay(scope:String):BrowseChoice=readPrefix("display:"+scope+":")
    fun writeDisplay(scope:String,choice:BrowseChoice)=writePrefix("display:"+scope+":",choice)
    fun read(kind:MediaKind,source:String):BrowseChoice=readPrefix(prefix(kind,source))
    private fun readPrefix(p:String):BrowseChoice {
        val sort=BrowseSort.entries.firstOrNull{it.name==prefs.getString(p+"sort",null)} ?: BrowseSort.ADDED_NEW
        val layout=CatalogLayout.entries.firstOrNull{it.name==prefs.getString(p+"layout",null)} ?: CatalogLayout.LIST
        val density=CardDensity.entries.firstOrNull{it.name==prefs.getString(p+"density",null)} ?: CardDensity.NORMAL
        return BrowseChoice(prefs.getString(p+"group","").orEmpty(),sort,prefs.getBoolean(p+"favorites",false),if(layout==CatalogLayout.GRID && density==CardDensity.LARGE)CatalogLayout.LIST else layout,density,prefs.getStringSet(p+"excludedRegions",emptySet()).orEmpty().toSet(),prefs.getString(p+"groupRegion","").orEmpty(),prefs.getInt(p+"yearFrom",0).takeIf{it in 1800..2199},prefs.getInt(p+"yearTo",0).takeIf{it in 1800..2199},AddedPeriod.entries.firstOrNull{it.name==prefs.getString(p+"addedPeriod",null)} ?: AddedPeriod.ALL,readMetadata(p))
    }
    private fun readMetadata(p:String)=MetadataFilterChoice(prefs.getString(p+"metaGenre","").orEmpty(),
        prefs.getString(p+"metaRating",null)?.toDoubleOrNull(),prefs.getString(p+"metaVotes",null)?.toIntOrNull(),
        prefs.getString(p+"metaMinRuntime",null)?.toIntOrNull(),prefs.getString(p+"metaMaxRuntime",null)?.toIntOrNull(),
        prefs.getString(p+"metaLanguage","").orEmpty(),prefs.getString(p+"metaCertification","").orEmpty(),prefs.getString(p+"metaRegion","").orEmpty()).let{if(it.valid())it else MetadataFilterChoice()}
    fun write(kind:MediaKind,source:String,choice:BrowseChoice)=writePrefix(prefix(kind,source),choice)
    private fun writePrefix(p:String,choice:BrowseChoice) {
        prefs.edit().putString(p+"group",choice.group).putString(p+"sort",choice.sort.name).putBoolean(p+"favorites",choice.favorites).putString(p+"layout",choice.layout.name).putString(p+"density",choice.density.name).putStringSet(p+"excludedRegions",choice.excludedRegions.toSet()).putString(p+"groupRegion",choice.groupRegion).putInt(p+"yearFrom",choice.yearFrom ?: 0).putInt(p+"yearTo",choice.yearTo ?: 0).putString(p+"addedPeriod",choice.addedPeriod.name)
            .putString(p+"metaGenre",choice.metadata.genre).putString(p+"metaRating",choice.metadata.minRating?.toString())
            .putString(p+"metaVotes",choice.metadata.minVotes?.toString()).putString(p+"metaMinRuntime",choice.metadata.minRuntime?.toString())
            .putString(p+"metaMaxRuntime",choice.metadata.maxRuntime?.toString()).putString(p+"metaLanguage",choice.metadata.language)
            .putString(p+"metaCertification",choice.metadata.certification).putString(p+"metaRegion",choice.metadata.region).apply()
    }
}
