package nl.streamcore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.net.URI
import java.util.Locale

/**
 * One provider, several accounts. The address of a stream is then the same except for the user name and the password:
 * the domain and the name of the file say which stream it is. Nothing here goes into a log or to another device.
 */
internal data class StreamFile(val host:String,val prefix:String,val name:String,val user:String,val password:String){
    val number get()=name.substringBeforeLast('.')
    /** A channel is offered as .ts and as .m3u8, or without an ending; that is the same channel. */
    fun same(other:StreamFile,kind:MediaKind)=host==other.host && prefix==other.prefix &&
        (if(kind==MediaKind.TV)number==other.number else name==other.name)
    fun account(other:StreamFile)=user==other.user && password==other.password
    override fun toString()="StreamFile(redacted)"
}
private val streamTypes=setOf("movie","series","live")
private val streamNumber=Regex("[0-9]{1,20}(?:\\.[A-Za-z0-9]{1,8})?")
/**
 * Only the shape [movie|series|live]/user/password/number.ending. Elsewhere a file can be called index.m3u8 for every channel,
 * and an address with a query says something this does not know: those never count as the same.
 */
internal fun streamFile(url:String):StreamFile?{
    if(url.isBlank() || url.length>8192)return null
    val uri=runCatching{URI(url)}.getOrNull() ?: return null
    if(uri.scheme?.lowercase(Locale.ROOT) !in setOf("http","https") || uri.rawQuery!=null || uri.rawFragment!=null)return null
    val host=uri.host?.lowercase(Locale.ROOT)?.removeSuffix(".") ?: return null
    val parts=uri.rawPath.orEmpty().removePrefix("/").split('/')
    if(parts.size<3 || parts.any{it.isEmpty()} || !streamNumber.matches(parts.last()))return null
    val before=parts.dropLast(3)
    if(before.isNotEmpty() && before.last().lowercase(Locale.ROOT) !in streamTypes)return null
    if(parts[parts.size-3].lowercase(Locale.ROOT) in streamTypes)return null // One part short: no account stands in it.
    return StreamFile(host,before.dropLast(1).joinToString("/"),parts.last(),parts[parts.size-3],parts[parts.size-2])
}
/** The kind goes along: a film and an episode can carry the same number. */
internal fun sameStream(a:Media,b:Media):Boolean=a.kind==b.kind && a.kind!=MediaKind.SERIES && a.source!=b.source &&
    streamFile(a.url)?.let{x->streamFile(b.url)?.let{x.same(it,a.kind)}}==true

private val secretKeys=mapOf("username" to "*U*","user" to "*U*","password" to "*P*","pass" to "*P*","token" to "*P*")
/** The whole address with *U* and *P* where the account stands; null when no account was found in it. */
internal fun maskedStreamUrl(url:String):String?{
    val query=url.indexOf('?').let{if(it<0)url.length else it}
    val start=url.indexOf("://").let{if(it<0)return null else it+3}
    val path=url.substring(0,query)
    val slash=path.indexOf('/',start).takeIf{it>=0} ?: path.length
    val parts=path.substring(slash).split('/').toMutableList()
    var found=false
    // The first part is the empty text before the leading slash.
    if(parts.size>=4 && (parts.size==4 || parts[parts.size-4].lowercase(Locale.ROOT) in streamTypes)){
        parts[parts.size-3]="*U*";parts[parts.size-2]="*P*";found=true
    }
    val rest=if(query==url.length)"" else "?"+url.substring(query+1).split('&').joinToString("&"){pair->
        val mask=secretKeys[pair.substringBefore('=').lowercase(Locale.ROOT)]
        if(mask!=null && '=' in pair){found=true;pair.substringBefore('=')+"="+mask}else pair
    }
    return if(found)path.substring(0,slash)+parts.joinToString("/")+rest else null
}

/**
 * One stream, one key: the provider, the kind and the number, without the account. Worked out once per row, when it is read.
 * The catalog holds it only as a keyed token. Empty when the address does not say which stream it is; such a stream is never the same as another one.
 */
internal fun streamKey(kind:MediaKind,url:String,seriesId:String,source:Source):String{
    if(kind==MediaKind.SERIES)return if(seriesId.isBlank() || url.isNotBlank())"" else providerHost(source)?.let{listOf(it,"",kind.name,seriesId).joinToString("\n")}.orEmpty()
    val file=streamFile(url) ?: return ""
    return listOf(file.host,file.prefix,kind.name,if(kind==MediaKind.TV)file.number else file.name).joinToString("\n")
}
internal fun providerHost(s:Source):String?=providerAccount(s)?.let(::hostOf)
private fun providerAccount(s:Source)=if(s.kind==SourceKind.DIRECT)null else runCatching{xtream(s)}.getOrNull()
private fun hostOf(x:Xtream)=runCatching{URI(x.base).host}.getOrNull()?.lowercase(Locale.ROOT)?.removeSuffix(".")
/** The other accounts at the provider of each source; sources without any are left out. */
internal fun accountPool(sources:List<Source>):Map<String,List<Source>>{
    val known=sources.filter{it.enabled}.mapNotNull{s->providerAccount(s)?.let{x->hostOf(x)?.let{Triple(s,x,it)}}}
    return known.associate{(s,x,host)->s.id to known.filter{(o,y,h)->o.id!=s.id && h==host && (y.user!=x.user || y.password!=x.password)}.map{it.first}}
        .filterValues{it.isNotEmpty()}
}
/**
 * The ids under which the same stream can stand in the catalog of [other]: as the interface of the provider gives it and as its
 * playlist does. Both hold the number, so a hit is the same stream and not just the same title.
 */
internal fun accountIds(m:Media,from:Source,other:Source):List<String>{
    val file=streamFile(m.url) ?: return emptyList()
    val a=providerAccount(from) ?: return emptyList();val b=providerAccount(other) ?: return emptyList()
    if(file.user!=encPath(a.user) && file.user!=a.user)return emptyList()
    val tail="/"+file.user+"/"+file.password+"/"+file.name
    val swapped=m.url.removeSuffix(tail)+"/"+encPath(b.user)+"/"+encPath(b.password)+"/"+file.name
    return listOf(stableId(other.id,if(m.kind==MediaKind.EPISODE)"episode" else m.kind.name,file.number),stableId(other.id,swapped,m.title))
}

/** [released]: this device let go of the account a moment ago, and the provider may still count that. */
internal fun accountFull(a:Account,released:Boolean=false):Boolean=a.maximum!=null && a.maximum>0 && a.active!=null &&
    a.active-(if(released)1 else 0)>=a.maximum
/** Known to have room and to work. Null, so not known, is never a reason to leave an account or to move to one. */
internal fun accountUsable(a:Account,now:Long,released:Boolean=false):Boolean=!accountFull(a,released) && accountBlock(a.copy(active=null),now)==null
/** The newest place in one stream, whichever account it was watched through. */
internal fun newestWatch(own:WatchProgress?,copies:List<WatchProgress>):WatchProgress? =(listOfNotNull(own)+copies).maxByOrNull{it.revision}

internal data class AccountSwitch(val from:Media,val target:Media,val parent:Media?,val episodes:List<Media>,val position:Long)
/** One line of the choice in the player. [media] is null when the stream does not stand in the catalog of that account. */
internal data class AccountOption(val source:Source,val media:Media?,val account:Account?,val current:Boolean)
internal fun accountState(o:AccountOption):String=when{
    o.current->tr("Hier kijk je nu mee")
    o.media==null->tr("Deze stream staat niet in deze bron")
    o.account==null->tr("Status onbekend")
    accountBlock(o.account.copy(active=null),System.currentTimeMillis())!=null->tr("Account niet actief")
    accountFull(o.account)->tr("Bezet")+" · "+o.account.active+"/"+o.account.maximum
    o.account.active!=null && (o.account.maximum ?: 0)>0->tr("Vrij")+" · "+o.account.active+"/"+o.account.maximum
    else->tr("Vrij")
}
@Composable internal fun AccountDialog(load:suspend ()->List<AccountOption>,choose:(Media)->Unit,close:()->Unit){
    var options by remember{mutableStateOf<List<AccountOption>?>(null)}
    LaunchedEffect(Unit){options=load()}
    AlertDialog(onDismissRequest=close,title={Text(tr("Kijken via"))},text={
        Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
            val list=options
            if(list==null)LinearProgressIndicator(Modifier.fillMaxWidth())
            else list.forEach{o->
                val open=!o.current && o.media!=null
                Row(Modifier.fillMaxWidth().testTag("account-"+o.source.id).clickable(enabled=open){o.media?.let(choose)}.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                    RadioButton(selected=o.current,onClick=null,enabled=o.current || open)
                    Column(Modifier.padding(start=12.dp)){
                        Text(o.source.name)
                        Text(accountState(o),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Text(tr("Dezelfde stream via een ander account van je provider. Je gaat verder waar je bent."),style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick=close){Text(tr("Sluiten"))}})
}
