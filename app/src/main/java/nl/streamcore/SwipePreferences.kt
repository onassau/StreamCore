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
        prefs.getInt("maximum",SwipeOptions.DEFAULT_SIZE).takeIf{it in SwipeOptions.SIZES} ?: SwipeOptions.DEFAULT_SIZE,prefs.getBoolean("random",true),
        prefs.getInt("age",0).takeIf{it in SwipeOptions.AGES},prefs.getInt("judged_return",0).takeIf{it in SwipeOptions.RETURNS})
    fun save(o:SwipeOptions)=prefs.edit().putString("filter",o.filter.name).putBoolean("hide_seen",o.hideSeen).putBoolean("hide_rated",o.hideRated)
        .putInt("maximum",o.maximum).putBoolean("random",o.random).putInt("age",o.maxAge ?: 0).putInt("judged_return",o.returnMonths ?: 0).apply()
    /** The slider in the swipe itself. Off until the user slides it to play. */
    fun autoplay()=prefs.getBoolean("autoplay",false)
    fun autoplay(value:Boolean)=prefs.edit().putBoolean("autoplay",value).apply()
    fun sound()=prefs.getBoolean("sound",false)
    fun sound(value:Boolean)=prefs.edit().putBoolean("sound",value).apply()
}
internal fun SwipeOptions.summary()=listOfNotNull(tr("{0} titels",maximum),when(filter){AvailabilityFilter.AVAILABLE->tr("beschikbaar");AvailabilityFilter.UNAVAILABLE->tr("niet beschikbaar");else->tr("alles")},
    maxAge?.let{tr("tot {0} jaar",it)},if(random)tr("willekeurig") else tr("op volgorde")).joinToString(" · ")

@Composable internal fun SwipeSettingsPage(profile:ProfileContext,back:()->Unit,close:()->Unit,trailers:()->Unit,devices:(()->Unit)?){
    val context=LocalContext.current
    val prefs=remember(context,profile){SwipePreferences(context,profile)}
    var options by remember{mutableStateOf(prefs.options())}
    var autoplay by remember{mutableStateOf(prefs.autoplay())}
    var sound by remember{mutableStateOf(prefs.sound())}
    fun set(value:SwipeOptions){options=value;prefs.save(value)}
    SettingsPage(tr("Swipen"),back,close){
        ChoiceRow(tr("Aantal titels"),SwipeOptions.SIZES,options.maximum,{it.toString()}){set(options.copy(maximum=it))}
        ChoiceRow(tr("Toon"),AvailabilityFilter.entries,options.filter,{it.label}){set(options.copy(filter=it))}
        ChoiceRow(tr("Geschikt voor"),listOf<Int?>(null)+SwipeOptions.AGES,options.maxAge,{it?.let{a->tr("{0} jaar",a)} ?: tr("Geen grens")}){set(options.copy(maxAge=it))}
        if(options.maxAge!=null)SettingsNote(tr("Titels zonder bekende leeftijdsclassificatie doen dan niet mee."))
        SettingsToggle(tr("Willekeurige volgorde"),options.random){set(options.copy(random=it))}
        SettingsToggle(tr("Bekeken titels weglaten"),options.hideSeen){set(options.copy(hideSeen=it))}
        SettingsToggle(tr("Eerder beoordeelde titels weglaten"),options.hideRated){set(options.copy(hideRated=it))}
        if(options.hideRated)ChoiceRow(tr("Daarna weer gebruiken"),listOf<Int?>(null)+SwipeOptions.RETURNS,options.returnMonths,{when(it){1->tr("Na een maand");3->tr("Na een kwartaal");6->tr("Na een halfjaar");else->tr("Nooit")}}){set(options.copy(returnMonths=it))}
        SettingsNote(tr("Wijzigingen gelden vanaf de volgende swipe."))
        SettingsToggle(tr("Trailers automatisch afspelen"),autoplay){autoplay=it;prefs.autoplay(it)}
        SettingsToggle(tr("Trailers met geluid"),sound){sound=it;prefs.sound(it)}
        SettingsNote(tr("Tijdens het swipen schuif je trailers op elk moment naar afspelen of pauze."))
        SettingsLink(tr("Trailerbronnen"),trailers)
        devices?.let{SettingsLink(tr("Apparaten koppelen voor samen swipen"),it)}
    }
}
