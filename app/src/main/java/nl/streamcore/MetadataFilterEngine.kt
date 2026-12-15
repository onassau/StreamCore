package nl.streamcore

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

/** null keys = ordinary catalog; empty string = active filter with no approved matches. */
internal data class MetadataFilterState(val keys:String?=null,val loading:Boolean=false,val failed:Boolean=false)

internal suspend fun resolveMetadataTokens(cache:MetadataCache,dao:CatalogDao,
    stamps:List<MetadataCacheStamp>,generations:List<ActiveCatalog>,kind:String,
    language:String,filter:MetadataFilterChoice,now:Long):String {
    require(filter.active() && filter.valid())
    val sources=generations.map{it.source}.toSet()
    val tokens=linkedSetOf<String>()
    val legacy=mutableSetOf<String>()
    for(stamp in stamps){
        currentCoroutineContext().ensureActive()
        if(stamp.expiresAt<=now)continue
        val entry=cache.filterEntry(stamp.key,now) ?: continue
        if(entry.record.kind!=kind || !filter.matches(entry.record))continue
        val identity=entry.identity
        if(identity==null)legacy.add(stamp.key)
        else if(entry.language==language && identity.source in sources)tokens.add(identity.token())
    }
    // Old encrypted records did not include a locator. Resolve only these against
    // committed catalog identity projections, in bounded keyset batches, no URLs or artwork.
    for(generation in generations){
        if(legacy.isEmpty())break
        var after:String?=null
        while(legacy.isNotEmpty()){
            currentCoroutineContext().ensureActive()
            val rows=dao.metadataIdentities(generation.source,generation.generation,kind,after)
            for(row in rows){
                currentCoroutineContext().ensureActive()
                if(legacy.remove(row.key(language)))tokens.add(row.token())
            }
            if(rows.size<512)break
            after=rows.last().id
        }
    }
    return if(tokens.isEmpty())"" else tokens.joinToString(",",postfix=",")
}

@Composable internal fun rememberMetadataFilterState(vm:MainModel,ids:List<String>,kind:MediaKind,
    filter:MetadataFilterChoice,retry:Int):MetadataFilterState {
    if(!filter.active())return MetadataFilterState()
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    var state by remember(ids,kind,filter,language,retry){mutableStateOf(MetadataFilterState("",loading=true))}
    LaunchedEffect(ids,kind,filter,language,retry){
        try{
            val cache=withContext(Dispatchers.IO){MetadataCache(MetadataCacheDb.get(context),vm.engine.crypto)}
            combine(cache.stamps(),vm.dao.metadataGenerations(ids,kind.name)){stamps,generations->stamps to generations}
                .collectLatest{(stamps,generations)->
                    while(true){
                        state=MetadataFilterState("",loading=true)
                        val now=System.currentTimeMillis()
                        val tokens=withContext(Dispatchers.IO){
                            resolveMetadataTokens(cache,vm.dao,stamps,generations,kind.name,language,filter,now)
                        }
                        state=MetadataFilterState(tokens)
                        val next=stamps.filter{it.expiresAt>now}.minOfOrNull{it.expiresAt} ?: break
                        delay((next-System.currentTimeMillis()).coerceAtLeast(1L))
                    }
                }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){state=MetadataFilterState("",failed=true)}
    }
    return state
}
