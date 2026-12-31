package nl.streamcore

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One title of a provider, as a query finds it; [year]: the year that belonged to the evidence. Its name is only made for a title that is found. */
internal data class SearchAliasRow(val identity:MetadataFilterIdentity,val year:Int?){fun token()=identity.searchAliasToken(year)}
/** Search on another title than the one of the provider, such as the translated one. Never an identity/grouping or playback instruction. */
internal class SearchAliasEvidence(val row:SearchAliasRow,val component:String,val fingerprint:String,
    val provider:String,val externalId:String,val year:Int?,titles:List<String>){
    val normalized=titles.map(SearchNormalizer::normalize).filter{it.isNotBlank()}.distinct()
}
internal data class SearchAliasDocument(val row:SearchAliasRow,val normalizedTitles:List<String>)

/** Conflicting external identities never contribute a combined alias. */
internal fun searchAliasDocuments(evidence:List<SearchAliasEvidence>):List<SearchAliasDocument> =
    evidence.groupBy{it.row}.mapNotNull{(row,rows)->
        val first=rows.first()
        if(rows.any{it.component!=first.component || it.fingerprint!=first.fingerprint ||
            it.provider!=first.provider || it.externalId!=first.externalId || it.year!=first.year})return@mapNotNull null
        val all=if(rows.size==1)first.normalized else rows.flatMap{it.normalized}.distinct()
        // The catalog itself is searched on the title of the provider; only a title that says more is of use here.
        val own=SearchNormalizer.normalize(row.identity.title)
        if(all.all{it in own})null else SearchAliasDocument(row,all)
    }

internal fun searchAliasKeys(query:String,documents:List<SearchAliasDocument>):KeyList{
    val terms=SearchNormalizer.terms(query)
    if(terms.isEmpty() || terms==listOf("~"))return KeyList.NONE
    return KeyList.of(documents.filter{doc->terms.all{term->doc.normalizedTitles.any{it.contains(term)}}}.map{it.row.token()})
}

private fun searchAlias(title:KnownTitle,match:RememberedMetadataMatch):SearchAliasEvidence?{
    val identity=title.identity ?: return null
    if(identity.kind!="MOVIE" && identity.kind!="SERIES")return null
    if(!match.valid() || match.kind!=identity.kind || match.provider!=title.provider || match.externalId!=title.externalId || match.year!=title.year)return null
    // The query itself compares the year of the match with the one of the provider: see ALIAS_NAME.
    if(title.year!=null && match.sourceYear!=null && title.year!=match.sourceYear)return null
    return SearchAliasEvidence(SearchAliasRow(identity,match.sourceYear),match.component,match.fingerprint,match.provider,match.externalId,title.year,
        listOf(identity.title,title.title,match.title).distinct())
}
/** The other titles of everything that is stored. Only a title or match that changed is worked out again. */
internal class SearchAliasBook{
    private class Worked(val title:KnownTitle,val match:RememberedMetadataMatch,val evidence:SearchAliasEvidence?)
    private class Held(val titles:Long,val matches:Long,val rows:Map<String,Worked>)
    private var held=java.lang.ref.SoftReference<Held>(null)
    private val lock=kotlinx.coroutines.sync.Mutex()
    suspend fun documents(cache:MetadataCache,sources:Set<String>,kind:String):List<SearchAliasDocument>{
        val titles=cache.known();val matches=cache.db.known.matched(cache)
        val rows=lock.withLock{
            val old=held.get()
            if(old!=null && old.titles==titles.revision && old.matches==matches.revision)old.rows
            else buildMap{for(title in titles.rows.values){
                val match=matches.rows[title.key] ?: continue
                put(title.key,old?.rows?.get(title.key)?.takeIf{it.title===title && it.match===match} ?: Worked(title,match,searchAlias(title,match)))
            }}.also{held=java.lang.ref.SoftReference(Held(titles.revision,matches.revision,it))}
        }
        currentCoroutineContext().ensureActive()
        return searchAliasDocuments(rows.values.mapNotNull{w->w.evidence?.takeIf{w.title.identity!!.source in sources && (kind.isBlank() || w.title.kind==kind)}})
    }
}
internal suspend fun resolveSearchAliases(cache:MetadataCache,sources:Set<String>,kind:String)=cache.db.known.aliases.documents(cache,sources,kind)

/** Rebuild only when what is stored changes, not for each keystroke. */
@Composable internal fun rememberSearchAliasKeys(vm:MainModel,ids:List<String>,kind:String,query:String):KeyList{
    val enabled=query.isNotBlank() && ids.isNotEmpty() && kind in setOf("","MOVIE","SERIES")
    val context=LocalContext.current.applicationContext
    var documents by remember(vm,ids,kind,enabled){mutableStateOf(emptyList<SearchAliasDocument>())}
    LaunchedEffect(vm,ids,kind,enabled){
        if(!enabled)return@LaunchedEffect
        kotlinx.coroutines.delay(500)
        try{
            val cache=withContext(Dispatchers.IO){MetadataCache(MetadataCacheDb.get(context),vm.engine.crypto)}
            cache.db.known.matchChanges().collect{
                val result=withContext(Dispatchers.IO){resolveSearchAliases(cache,ids.toSet(),kind)}
                if(result!=documents)documents=result
            }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){documents=emptyList()}
    }
    // Off the main thread: a short word is in thousands of titles. Until then the list shows what the catalog itself finds.
    var keys by remember(vm,ids,kind,query){mutableStateOf(KeyList.NONE)}
    LaunchedEffect(vm,ids,kind,query,documents){keys=if(documents.isEmpty())KeyList.NONE else withContext(Dispatchers.Default){searchAliasKeys(query,documents)}}
    return keys
}
