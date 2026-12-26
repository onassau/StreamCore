package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.util.Locale

private fun languageBase(raw:String?):String?{
    val code=normalizeTrackLanguageTag(raw).substringBefore('-')
    if(code=="und")return null
    val iso=runCatching{Locale.forLanguageTag(code).getISO3Language()}.getOrNull()?.takeIf{it.isNotBlank()} ?: code
    return when(iso){"dut"->"nld";"ger"->"deu";"fre"->"fra";"cze"->"ces";"rum"->"ron";"slo"->"slk";"chi"->"zho";else->iso}
}
internal fun sameTrackLanguage(a:String?,b:String?):Boolean{
    val x=languageBase(a)
    return x!=null && x==languageBase(b)
}
internal fun orderTrackLanguages(values:List<String>,preferences:List<String>):List<String> =
    values.map{normalizeTrackLanguageTag(it)}.distinct().sortedWith(compareBy<String>{
        val index=preferences.indexOfFirst{pref->sameTrackLanguage(it,pref)}
        if(index<0)Int.MAX_VALUE else index
    }.thenBy{it})

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun TrackLanguageBadges(label:String,values:List<String>,preferences:List<String>,original:String?,provider:Boolean,expanded:Boolean=true){
    val modifier=Modifier.testTag("track-languages-"+label)
    if(values.isEmpty()){
        Text(label+": "+if(provider)tr("Onbekend") else tr("Geen waargenomen"),modifier=modifier,style=MaterialTheme.typography.bodySmall)
    }else FlowRow(modifier=modifier,horizontalArrangement=Arrangement.spacedBy(4.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
        Text(label+if(provider)" (provider):" else ":",style=MaterialTheme.typography.labelSmall)
        val ordered=orderTrackLanguages(values,preferences)
        // A compact row must still identify at least one known track when none matches the preferences.
        val shown=if(expanded)ordered else ordered.filter{value->preferences.any{sameTrackLanguage(it,value)}}.ifEmpty{ordered.take(1)}
        shown.forEach{value->
            val preferred=preferences.any{sameTrackLanguage(value,it)}
            Surface(color=if(preferred)Color(0xFF355841) else Color(0xFFB4CCBB),
                contentColor=if(preferred)Color(0xFFE1F0E4) else Color(0xFF263D2E),
                shape=MaterialTheme.shapes.extraSmall){
                Text((if(value=="und")"?" else value.uppercase(Locale.ROOT))+
                    if(!provider && sameTrackLanguage(value,original))tr(" (Origineel)") else "",
                    Modifier.padding(horizontal=5.dp,vertical=2.dp),style=MaterialTheme.typography.labelSmall)
            }
        }
        if(shown.size<ordered.size)Text("+"+(ordered.size-shown.size),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
