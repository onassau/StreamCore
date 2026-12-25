package nl.streamcore

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

internal sealed interface DiscoveryRoute{
    data object Home:DiscoveryRoute
    /** A rail of the catalog, or a collection ("x:" and its id), in full. */
    data class Rail(val key:String):DiscoveryRoute
    data object Lists:DiscoveryRoute
    /** A stored external list that is not, or not yet, part of a collection. */
    data class ListPreview(val key:String):DiscoveryRoute
    data class Edit(val id:String?,val list:String?=null):DiscoveryRoute
    data object Watchlist:DiscoveryRoute
    /** Release dates of what the user follows. */
    data object Calendar:DiscoveryRoute
    /** Suggestions from what this device knows about the profile. */
    data object ForYou:DiscoveryRoute
    /** [filtered]: with the filters of the catalog view it was opened from. */
    data class SwipeSetup(val rails:List<String>,val filtered:Boolean=false):DiscoveryRoute
    data class Swipe(val session:String):DiscoveryRoute
    /** Waiting for everyone who swipes on an own device. */
    data object Live:DiscoveryRoute
    /** All film series, and one of them. */
    data object SeriesOverview:DiscoveryRoute
    data class Series(val key:String):DiscoveryRoute
    fun encode():String=when(this){
        Home->"home";is Rail->"rail\n$key";Lists->"lists";is ListPreview->"list\n$key";is Edit->"edit\n${id.orEmpty()}\n${list.orEmpty()}"
        Watchlist->"watch";Calendar->"calendar";ForYou->"foryou";is SwipeSetup->"setup\n$filtered\n"+rails.joinToString("\n");is Swipe->"swipe\n$session";Live->"live"
        SeriesOverview->"collections";is Series->"series\n$key"
    }
    companion object{
        fun decode(raw:String):DiscoveryRoute{
            val p=raw.split('\n')
            return when(p[0]){"rail"->Rail(p[1]);"lists"->Lists;"list"->ListPreview(p[1]);"edit"->Edit(p[1].ifBlank{null},p[2].ifBlank{null})
                "watch"->Watchlist;"calendar"->Calendar;"foryou"->ForYou;"setup"->SwipeSetup(p.drop(2).filter{it.isNotBlank()},p[1]=="true");"swipe"->Swipe(p[1]);"live"->Live;"collections"->SeriesOverview;"series"->Series(p[1]);else->Home}
        }
    }
}
/** Survives rotation, playback and process recreation. */
internal class DiscoveryNavigator{
    var stack by mutableStateOf(emptyList<DiscoveryRoute>());private set
    var kind by mutableStateOf(MediaKind.MOVIE);private set
    val isOpen get()=stack.isNotEmpty()
    val route get()=stack.lastOrNull()
    /** The catalog filters stay in force for everything that was opened from a rail. */
    val filtered get()=stack.firstOrNull().let{it is DiscoveryRoute.Rail || it is DiscoveryRoute.SwipeSetup && it.filtered}
    fun open(kind:MediaKind,route:DiscoveryRoute){this.kind=kind;stack=listOf(route)}
    fun push(route:DiscoveryRoute){if(stack.lastOrNull()!=route)stack=stack+route}
    fun replace(route:DiscoveryRoute){stack=stack.dropLast(1)+route}
    fun back(){stack=stack.dropLast(1)}
    fun close(){stack=emptyList()}
    fun select(value:MediaKind){if(value in setOf(MediaKind.MOVIE,MediaKind.SERIES))kind=value}
    companion object{
        val Saver=listSaver<DiscoveryNavigator,String>(save={listOf(it.kind.name)+it.stack.map{r->r.encode()}},restore={saved->
            DiscoveryNavigator().apply{kind=MediaKind.valueOf(saved[0]);stack=saved.drop(1).map(DiscoveryRoute::decode)}})
    }
}
