package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

private val HTTP=Regex("^(https?)://",RegexOption.IGNORE_CASE)
private val OTHER_SCHEME=Regex("^[a-z][a-z0-9+.-]*://",RegexOption.IGNORE_CASE)

/**
 * An address in the two parts the source form shows: http or https as a choice that stays in view, and the rest.
 * A messaging app or keyboard can turn http into https in a pasted address, which goes unnoticed in a hidden or scrolled field.
 */
internal data class SourceAddress(val secure:Boolean,val rest:String){
    /** What is stored. Nothing for an empty field; an address with another scheme stays as typed, so that validation refuses it. */
    val full:String get()=rest.trim().let{when{it.isEmpty()->"";OTHER_SCHEME.containsMatchIn(it)->it;else->(if(secure)"https://" else "http://")+it}}
    /** A scheme in the text wins over the choice; without one the choice stays. */
    fun typed(text:String):SourceAddress{
        val clean=text.trimStart()
        val scheme=HTTP.find(clean) ?: return copy(rest=text)
        return SourceAddress(scheme.groupValues[1].equals("https",true),clean.substring(scheme.range.last+1))
    }
    companion object{fun of(url:String)=SourceAddress(true,"").typed(url)}
}
internal fun hasScheme(text:String)=HTTP.containsMatchIn(text.trimStart())

/** The same source over http, with a guide on the same server moving along; null when it does not use https. */
internal fun Source.overHttp():Source?{
    val address=SourceAddress.of(url)
    if(!address.secure || address.rest.isBlank())return null
    fun host(value:String)=runCatching{java.net.URI(value).host}.getOrNull()?.lowercase()
    val guide=SourceAddress.of(epg)
    return copy(url=address.copy(secure=false).full,allowHttp=true,
        epg=if(guide.secure && host(epg)!=null && host(epg)==host(url))guide.copy(secure=false).full else epg)
}

/**
 * Whether http is worth offering: https failed and this source never delivered anything, so switching clears nothing.
 * Not when the server was not found at all, because that is the same over http and often just a phone without internet.
 */
internal fun mayTryHttp(source:Source,failures:List<String>,hasCatalog:Boolean):Boolean=
    source.enabled && !hasCatalog && failures.isNotEmpty() && failures.none{it.endsWith(tr("server niet gevonden"))} && !DemoProvider.matches(source) && source.overHttp()!=null

/** [httpAllowed] only makes the message stand out: an https address then contradicts what was just allowed. */
@Composable internal fun SourceAddressField(label:String,address:SourceAddress,change:(SourceAddress)->Unit,httpAllowed:Boolean,tag:String,
    transformation:VisualTransformation,trailing:(@Composable ()->Unit)?=null){
    val initial=remember{address}
    var pasted by remember{mutableStateOf(false)}
    var chosen by remember{mutableStateOf(false)}
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(Modifier.selectableGroup(),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
            for(secure in listOf(false,true))FilterChip(selected=address.secure==secure,onClick={chosen=true;change(address.copy(secure=secure))},
                label={Text(if(secure)"https://" else "http://")},modifier=Modifier.testTag(tag+if(secure)"-https" else "-http"))
        }
        OutlinedTextField(address.rest,{if(hasScheme(it)){pasted=true;chosen=false};change(address.typed(it))},label={Text(label)},singleLine=true,
            modifier=Modifier.fillMaxWidth().testTag(tag),visualTransformation=transformation,trailingIcon=trailing)
        if(address.secure && address.rest.isNotBlank() && address!=initial && !chosen && (pasted || httpAllowed))Surface(
            color=if(httpAllowed)MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
            shape=MaterialTheme.shapes.small,modifier=Modifier.fillMaxWidth()){
            Column(Modifier.padding(start=12.dp,end=12.dp,top=10.dp)){
                Text(if(httpAllowed)tr("Je staat http toe, maar dit adres begint met https.") else tr("Dit adres begint met https."),style=MaterialTheme.typography.titleSmall)
                Text(tr("Sommige apps maken van http zelf https als je een adres kopieert. Gaf je provider http? Kies dan http."),style=MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){
                    TextButton(onClick={chosen=true}){Text(tr("https klopt"))}
                    TextButton(onClick={chosen=true;change(address.copy(secure=false))}){Text(tr("Maak er http van"))}
                }
            }
        }
    }
}

/** Never silent: over http the login can be read on the way, so the switch follows only after this explanation. */
@Composable internal fun TryHttpOffer(enabled:Boolean,confirm:()->Unit){
    var ask by remember{mutableStateOf(false)}
    Text(tr("Lukt het niet met https? Misschien werkt je provider alleen met http."),style=MaterialTheme.typography.bodySmall)
    OutlinedButton(onClick={ask=true},enabled=enabled){Text(tr("Probeer met http"))}
    if(ask)AlertDialog(onDismissRequest={ask=false},title={Text(tr("Met http proberen?"))},
        text={Text(tr("Het adres van deze bron wordt http en de import start opnieuw. Je inloggegevens en wat je kijkt gaan dan onversleuteld over het internet en kunnen onderweg leesbaar zijn."))},
        confirmButton={TextButton(onClick={ask=false;confirm()}){Text(tr("Probeer met http"))}},
        dismissButton={TextButton(onClick={ask=false}){Text(tr("Annuleren"))}})
}
