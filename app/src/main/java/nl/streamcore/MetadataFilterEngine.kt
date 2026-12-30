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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

/** null keys = ordinary catalog; empty string = active filter with no approved matches. */
internal data class MetadataFilterState(val keys:String?=null,val loading:Boolean=false,val failed:Boolean=false)

internal suspend fun resolveMetadataTokens(cache:MetadataCache,dao:CatalogDao,
    stamps:List<MetadataCacheStamp>,generations:List<ActiveCatalog>,kind:String,
    language:String,filter:MetadataFilterChoice,now:Long,ratings:RatingState=RatingState()):String {
    require(filter.active() && filter.valid())
    val sources=generations.map{it.source}.toSet()
    val tokens=linkedSetOf<String>()
    val legacy=mutableSetOf<String>()
    val entries=cache.digests(stamps)
    for(stamp in stamps){
        currentCoroutineContext().ensureActive()
        val entry=entries[stamp.key] ?: continue
        if(entry.record.kind!=kind || !filter.matches(ratings.apply(stamp.key,entry.record)))continue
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
            combine(cache.stamps(),vm.dao.metadataGenerations(ids,kind.name),if(filter.minRating==null && filter.minVotes==null)flowOf(RatingState()) else TitleRatings.state,::Triple)
                .collectLatest{(stamps,generations,ratings)->
                    run{
                        // Keep the last successfully computed filter while metadata is refreshed.
                        val now=System.currentTimeMillis()
                        val tokens=withContext(Dispatchers.IO){
                            resolveMetadataTokens(cache,vm.dao,stamps,generations,kind.name,language,filter,now,ratings)
                        }
                        state=MetadataFilterState(tokens)
                        // Retained last-known approved metadata remains eligible until eviction or replacement.
                    }
                }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){if(state.loading)state=MetadataFilterState("",failed=true)}
    }
    return state
}
