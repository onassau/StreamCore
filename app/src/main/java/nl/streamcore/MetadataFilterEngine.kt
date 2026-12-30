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

/** null keys = ordinary catalog; empty list = active filter with no approved matches. */
internal data class MetadataFilterState(val keys:KeyList?=null,val loading:Boolean=false,val failed:Boolean=false)

internal suspend fun resolveMetadataTokens(titles:Collection<KnownTitle>,dao:CatalogDao,generations:List<ActiveCatalog>,kind:String,
    language:String,filter:MetadataFilterChoice,ratings:RatingState=RatingState()):KeyList {
    require(filter.active() && filter.valid())
    val sources=generations.map{it.source}.toSet()
    val tokens=linkedSetOf<String>()
    val legacy=mutableSetOf<String>()
    for((n,title) in titles.withIndex()){
        if(n%1000==0)currentCoroutineContext().ensureActive()
        if(title.kind!=kind || !ratings.score(title.key,title.rating,title.votes).let{filter.matches(title,it.rating,it.votes)})continue
        val identity=title.identity
        if(identity==null)legacy.add(title.key)
        else if(title.language==language && identity.source in sources)tokens.add(identity.token())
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
    return KeyList.of(tokens)
}

@Composable internal fun rememberMetadataFilterState(vm:MainModel,ids:List<String>,kind:MediaKind,
    filter:MetadataFilterChoice,retry:Int):MetadataFilterState {
    if(!filter.active())return MetadataFilterState()
    val context=LocalContext.current.applicationContext
    val revision by MetadataPreferences.changes.collectAsState()
    val language=remember(context,revision){MetadataPreferences(context).language()}
    var state by remember(ids,kind,filter,language,retry){mutableStateOf(MetadataFilterState(KeyList.NONE,loading=true))}
    LaunchedEffect(ids,kind,filter,language,retry){
        try{
            val cache=withContext(Dispatchers.IO){MetadataCache(MetadataCacheDb.get(context),vm.engine.crypto)}
            combine(cache.knownChanges(),vm.dao.metadataGenerations(ids,kind.name),if(filter.minRating==null && filter.minVotes==null)flowOf(RatingState()) else TitleRatings.state,::Triple)
                .collectLatest{(known,generations,ratings)->
                        // Keep the last successfully computed filter while metadata is refreshed.
                        val tokens=withContext(Dispatchers.IO){
                            resolveMetadataTokens(known.rows.values,vm.dao,generations,kind.name,language,filter,ratings)
                        }
                        state=MetadataFilterState(tokens)
                        // Retained last-known approved metadata remains eligible until eviction or replacement.
                }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){if(state.loading)state=MetadataFilterState(KeyList.NONE,failed=true)}
    }
    return state
}
