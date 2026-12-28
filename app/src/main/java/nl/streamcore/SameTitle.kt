package nl.streamcore

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

/** What is known of one item of the catalog beside the title that somebody came from. [others]: more items that may be that title, from here on, so that looking at the next one passes them all. */
internal data class SameTitleState(val title:ExternalTitleInfo,val answer:Answer,val others:List<VisibleCatalog>){
    enum class Answer{OPEN,CONFIRMED,RECOGNISED,DIFFERENT}
}
internal object SameTitle{
    suspend fun read(titles:CollectionEngine,ref:String,source:String,id:String):SameTitleState?{
        val title=titles.title(ref) ?: return null
        titles.resolve(listOf(ref))
        val links=titles.links(ref);val at=links.indexOfFirst{it.row.source==source && it.row.id==id};val own=links.getOrNull(at)
        return SameTitleState(title,when{
            own==null->SameTitleState.Answer.DIFFERENT
            own.byUser->SameTitleState.Answer.CONFIRMED
            own.confirmed->SameTitleState.Answer.RECOGNISED
            else->SameTitleState.Answer.OPEN
        },(links.drop(at+1)+links.take(at.coerceAtLeast(0))).filter{!it.confirmed}.map{it.row})
    }
    /** The word of the user counts at once and without a network. The details follow from the identity that is known already, so nothing is searched. */
    suspend fun confirm(context:Context,titles:CollectionEngine,ref:String,media:Media,language:String,sources:List<String>){
        val engine=MetadataEngine.open(context)
        withContext(Dispatchers.IO){engine.catalog.catalog().playableRow(media.source,media.kind.name,media.id)?.let{titles.decide(ref,it,true)}}
        val item=withContext(Dispatchers.IO){titles.title(ref)}?.item ?: return
        val choice=withContext(Dispatchers.IO){ExtensionPreference(context).read()} ?: return
        val learned=TitleRulePreferences(context).read()
        // Without a year: the user already said that it is this title.
        val match=RememberedMetadataMatch(choice.component.flattenToString(),choice.fingerprint,item.namespace,item.externalId,item.title,item.kind,null,media.identity().year,"MANUAL")
        if(!match.valid())return
        MetadataEngine.session(context,choice,ProcessTrace.media(media,"P0",language),0,tr("Bevestigde titel ophalen")){
            enter()
            val subject=engine.subject(media,language,choice,learned,sources);val row=engine.row(subject)
            if(row!=null && !(subject.match?.origin=="MANUAL" && subject.match.externalId==item.externalId && subject.match.provider==item.namespace)){
                open();engine.commit(subject,MetadataAnswer.Found(refresh(match,language),"MANUAL"),row)
            }
            done(tr("Metadata verwerkt"))
        }
    }
    /** Another title after all: details that were stored because they seemed the same go as well. */
    suspend fun reject(context:Context,titles:CollectionEngine,ref:String,media:Media,language:String)=withContext(Dispatchers.IO){
        val engine=MetadataEngine.open(context)
        engine.catalog.catalog().playableRow(media.source,media.kind.name,media.id)?.let{titles.decide(ref,it,false)}
        val item=titles.title(ref)?.item ?: return@withContext
        val key=metadataCacheKey(media,language);val match=engine.cache.match(key)
        if(match?.provider==item.namespace && match.externalId==item.externalId)engine.cache.remove(key,MetadataFilterIdentity.from(media),language)
        titles.resolve(listOf(ref))
    }
}

/**
 * Lies above the regular details of an item that may be the title of [ref], for example one from the page of an actor.
 * [settled]: an answer changed what is stored. [next]: look at another item that may be the title.
 */
@Composable internal fun SameTitlePanel(ref:String,media:Media,vm:MainModel,language:String,sources:List<String>,known:Any?,settled:()->Unit,next:(Media)->Unit){
    val context=LocalContext.current.applicationContext
    val titles=remember(context){Collections.engine(context)}
    val coroutine=rememberCoroutineScope()
    var state by remember(ref,media.source,media.id){mutableStateOf<SameTitleState?>(null)}
    var busy by remember(ref,media.source,media.id){mutableStateOf(false)}
    var problem by remember(ref,media.source,media.id){mutableStateOf<String?>(null)}
    var revision by remember{mutableIntStateOf(0)}
    // [known]: the regular matching below may prove it in the meantime.
    LaunchedEffect(ref,media.source,media.id,known,revision){
        try{state=withContext(Dispatchers.IO){SameTitle.read(titles,ref,media.source,media.id)}}catch(e:CancellationException){throw e}catch(_:Exception){}
    }
    val now=state ?: return
    fun answer(same:Boolean){
        if(busy)return
        busy=true;problem=null
        coroutine.launch{
            try{if(same)SameTitle.confirm(context,titles,ref,media,language,sources) else SameTitle.reject(context,titles,ref,media,language)}
            catch(e:TimeoutCancellationException){problem=extensionError(e)}catch(e:CancellationException){throw e}
            catch(e:Exception){problem=extensionError(e)}
            finally{busy=false;revision++;settled()}
        }
    }
    val item=now.title.item;val name=item.title+(item.year?.let{" ($it)"} ?: "")
    val open=now.answer==SameTitleState.Answer.OPEN
    Surface(Modifier.fillMaxWidth().testTag("same-title"),shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceVariant,contentColor=MaterialTheme.colorScheme.onSurface,
        border=if(open)BorderStroke(1.dp,Availability.POSSIBLE.color()) else null){
        Row(Modifier.padding(12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)){
            ExternalPoster(ref,item.title,Modifier.width(64.dp).aspectRatio(2f/3f),path=item.poster)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text(when(now.answer){
                    SameTitleState.Answer.OPEN->tr("Is dit {0}?",name)
                    SameTitleState.Answer.CONFIRMED->tr("Door jou bevestigd: {0}",name)
                    SameTitleState.Answer.RECOGNISED->tr("Herkend als {0}",name)
                    SameTitleState.Answer.DIFFERENT->tr("Dit is niet {0}",name)
                },Modifier.semantics{heading()},style=MaterialTheme.typography.titleMedium)
                val year=media.identity().year
                Text(when(now.answer){
                    SameTitleState.Answer.OPEN->when{
                        year==null->tr("Je bron noemt geen jaar. Daarom is het niet zeker.")
                        year!=item.year->tr("Je bron noemt {0}. Daarom is het niet zeker.",year)
                        else->tr("Er zijn meer titels met deze naam. Daarom is het niet zeker.")
                    }
                    SameTitleState.Answer.DIFFERENT->tr("Deze titel telt niet mee als dezelfde.")
                    else->tr("Deze titel telt nu mee in je catalogus.")
                },style=MaterialTheme.typography.bodyMedium)
                if(busy)Row(Modifier.heightIn(min=40.dp),verticalAlignment=Alignment.CenterVertically){LinearProgressIndicator(Modifier.fillMaxWidth())}
                else{
                    if(open){
                        Button(onClick={answer(true)},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Check,null);Spacer(Modifier.width(8.dp));Text(tr("Ja, dezelfde titel"))}
                        OutlinedButton(onClick={answer(false)},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Close,null);Spacer(Modifier.width(8.dp));Text(tr("Nee, een andere titel"))}
                    }else if(now.answer==SameTitleState.Answer.DIFFERENT)TextButton(onClick={answer(true)}){Text(tr("Toch dezelfde titel"))}
                    else TextButton(onClick={answer(false)}){Text(tr("Toch een andere titel"))}
                    // Somebody who found the title is done.
                    if(now.others.isNotEmpty() && (open || now.answer==SameTitleState.Answer.DIFFERENT))TextButton(onClick={runCatching{vm.engine.crypto.media(now.others.first())}.getOrNull()?.let(next)}){
                        Text(if(now.others.size==1)tr("Bekijk een andere mogelijkheid") else tr("Bekijk {0} andere mogelijkheden",now.others.size))
                    }
                }
                problem?.let{Text(tr("Je keuze is bewaard. De informatie kon nog niet worden opgehaald: {0}",it),style=MaterialTheme.typography.bodySmall)}
            }
        }
    }
}
