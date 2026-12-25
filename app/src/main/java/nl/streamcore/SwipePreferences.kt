package nl.streamcore

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

/** Everything that is not a choice of this moment lives in the settings; the swipe itself stays simple. */
internal class SwipePreferences(context:Context,profile:ProfileContext){
    private val prefs=profilePrefs(context,"swipe",profile)
    fun options()=SwipeOptions(
        AvailabilityFilter.entries.firstOrNull{it.name==prefs.getString("filter",null)} ?: AvailabilityFilter.AVAILABLE,
        prefs.getBoolean("hide_seen",true),prefs.getBoolean("hide_rated",true),
        prefs.getInt("maximum",30).takeIf{it in SwipeOptions.SIZES} ?: 30,prefs.getBoolean("random",true),
        prefs.getInt("age",0).takeIf{it in SwipeOptions.AGES})
    fun save(o:SwipeOptions)=prefs.edit().putString("filter",o.filter.name).putBoolean("hide_seen",o.hideSeen).putBoolean("hide_rated",o.hideRated)
        .putInt("maximum",o.maximum).putBoolean("random",o.random).putInt("age",o.maxAge ?: 0).apply()
    /** The slider in the swipe itself. Off until the user slides it to play. */
    fun autoplay()=prefs.getBoolean("autoplay",false)
    fun autoplay(value:Boolean)=prefs.edit().putBoolean("autoplay",value).apply()
    fun sound()=prefs.getBoolean("sound",false)
    fun sound(value:Boolean)=prefs.edit().putBoolean("sound",value).apply()
}
internal fun SwipeOptions.summary()=listOfNotNull("$maximum titels",when(filter){AvailabilityFilter.AVAILABLE->"beschikbaar";AvailabilityFilter.UNAVAILABLE->"niet beschikbaar";else->"alles"},
    maxAge?.let{"tot $it jaar"},if(random)"willekeurig" else "op volgorde").joinToString(" · ")

@Composable internal fun SwipeSettingsPage(profile:ProfileContext,back:()->Unit,close:()->Unit,trailers:()->Unit,devices:(()->Unit)?){
    val context=LocalContext.current
    val prefs=remember(context,profile){SwipePreferences(context,profile)}
    var options by remember{mutableStateOf(prefs.options())}
    var autoplay by remember{mutableStateOf(prefs.autoplay())}
    var sound by remember{mutableStateOf(prefs.sound())}
    fun set(value:SwipeOptions){options=value;prefs.save(value)}
    SettingsPage("Swipen",back,close){
        ChoiceRow("Aantal titels",SwipeOptions.SIZES,options.maximum,{it.toString()}){set(options.copy(maximum=it))}
        ChoiceRow("Toon",AvailabilityFilter.entries,options.filter,{it.label}){set(options.copy(filter=it))}
        ChoiceRow("Geschikt voor",listOf<Int?>(null)+SwipeOptions.AGES,options.maxAge,{it?.let{a->"$a jaar"} ?: "Geen grens"}){set(options.copy(maxAge=it))}
        if(options.maxAge!=null)SettingsNote("Titels zonder bekende leeftijdsclassificatie doen dan niet mee.")
        SettingsToggle("Willekeurige volgorde",options.random){set(options.copy(random=it))}
        SettingsToggle("Bekeken titels weglaten",options.hideSeen){set(options.copy(hideSeen=it))}
        SettingsToggle("Eerder beoordeelde titels weglaten",options.hideRated){set(options.copy(hideRated=it))}
        SettingsNote("Wijzigingen gelden vanaf de volgende swipe.")
        SettingsToggle("Trailers automatisch afspelen",autoplay){autoplay=it;prefs.autoplay(it)}
        SettingsToggle("Trailers met geluid",sound){sound=it;prefs.sound(it)}
        SettingsNote("Tijdens het swipen schuif je trailers op elk moment naar afspelen of pauze.")
        SettingsLink("Trailerbronnen",trailers)
        devices?.let{SettingsLink("Apparaten koppelen voor samen swipen",it)}
    }
}
