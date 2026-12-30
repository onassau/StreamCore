package nl.streamcore

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/** A search-only projection, never an identity/grouping or playback instruction. */
data class SearchAliasLocator(val generation:String,val releaseYear:Int?)

internal fun MetadataFilterIdentity.searchAliasToken(generation:String):String{
    val hex=generation.toByteArray(Charsets.UTF_8).joinToString(""){b->
        val n=b.toInt() and 255
        "0123456789ABCDEF"[n ushr 4].toString()+"0123456789ABCDEF"[n and 15]
    }
    return kind+":"+token()+":"+hex
}

internal data class SearchAliasEvidence(val token:String,val component:String,val fingerprint:String,
    val provider:String,val externalId:String,val year:Int?,val titles:List<String>)
internal data class SearchAliasDocument(val token:String,val normalizedTitles:List<String>)

/** Conflicting external identities never contribute a combined alias. */
internal fun searchAliasDocuments(evidence:List<SearchAliasEvidence>):List<SearchAliasDocument> =
    evidence.groupBy{it.token}.mapNotNull{(token,rows)->
        val first=rows.first()
        if(rows.any{it.component!=first.component || it.fingerprint!=first.fingerprint ||
            it.provider!=first.provider || it.externalId!=first.externalId || it.year!=first.year})null
        else SearchAliasDocument(token,rows.flatMap{it.titles}.map(SearchNormalizer::normalize).filter{it.isNotBlank()}.distinct())
    }

internal fun searchAliasKeys(query:String,documents:List<SearchAliasDocument>):String{
    val terms=SearchNormalizer.terms(query)
    if(terms.isEmpty() || terms==listOf("~"))return ""
    val tokens=documents.filter{doc->terms.all{term->doc.normalizedTitles.any{it.contains(term)}}}.map{it.token}
    return if(tokens.isEmpty())"" else tokens.joinToString(",",postfix=",")
}

private suspend fun resolveSearchAlias(cache:MetadataCache,dao:CatalogDao,key:String,entry:MetadataFilterEntry?,
    sources:Set<String>,kind:String):SearchAliasEvidence?{
    currentCoroutineContext().ensureActive()
    val identity=entry?.identity ?: return null
    val record=entry.record
    if(identity.source !in sources || (kind.isNotBlank() && identity.kind!=kind) ||
        identity.kind !in setOf("MOVIE","SERIES"))return null
    val match=cache.match(key) ?: return null
    if(!match.valid() || !record.valid() || match.kind!=identity.kind || match.provider!=record.provider ||
        match.externalId!=record.externalId || match.year!=record.year)return null
    val locator=dao.searchAliasLocator(identity.source,identity.id,identity.kind,identity.title,identity.releaseDate) ?: return null
    if(match.sourceYear!=locator.releaseYear || (record.year!=null && locator.releaseYear!=null && record.year!=locator.releaseYear))return null
    return SearchAliasEvidence(identity.searchAliasToken(locator.generation),match.component,match.fingerprint,
        match.provider,match.externalId,record.year,listOf(identity.title,record.title,match.title))
}

internal suspend fun resolveSearchAliases(cache:MetadataCache,dao:CatalogDao,stamps:List<MetadataCacheStamp>,
    sources:Set<String>,kind:String):List<SearchAliasDocument> =
    stamps.take(1000).let{rows->val entries=cache.digests(rows);searchAliasDocuments(rows.mapNotNull{resolveSearchAlias(cache,dao,it.key,entries[it.key],sources,kind)})}

/** Rebuild only when cache or committed generations change, not for each keystroke. */
@Composable internal fun rememberSearchAliasKeys(vm:MainModel,ids:List<String>,kind:String,query:String):String{
    val enabled=query.isNotBlank() && ids.isNotEmpty() && kind in setOf("","MOVIE","SERIES")
    val context=LocalContext.current.applicationContext
    var documents by remember(vm,ids,kind,enabled){mutableStateOf(emptyList<SearchAliasDocument>())}
    LaunchedEffect(vm,ids,kind,enabled){
        if(!enabled)return@LaunchedEffect
        kotlinx.coroutines.delay(500)
        try{
            val db=withContext(Dispatchers.IO){MetadataCacheDb.get(context)}
            val cache=withContext(Dispatchers.IO){MetadataCache(db,vm.engine.crypto)}
            var prior=emptyMap<SearchEvidenceStamp,SearchAliasEvidence?>()
            var priorGenerations=emptyList<ActiveCatalog>()
            combine(db.cache().searchEvidenceStamps().distinctUntilChanged(),vm.dao.identityGenerations().distinctUntilChanged()){stamps,generations->stamps to generations}
                .collectLatest{(stamps,generations)->
                    // Reuse only unchanged cache+match stamps in the exact committed generation.
                    val retained=if(generations==priorGenerations)prior else emptyMap()
                    val next=withContext(Dispatchers.IO){
                        val entries=cache.digests(stamps.filter{it !in retained}.map{MetadataCacheStamp(it.key,it.expiresAt,it.savedAt)})
                        stamps.associateWith{stamp->
                            if(retained.containsKey(stamp))retained[stamp]
                            else resolveSearchAlias(cache,vm.dao,stamp.key,entries[stamp.key],ids.toSet(),kind)
                        }
                    }
                    val result=searchAliasDocuments(next.values.filterNotNull())
                    prior=next;priorGenerations=generations
                    if(result!=documents)documents=result
                }
        }catch(e:CancellationException){throw e}
        catch(_:Exception){documents=emptyList()}
    }
    return remember(query,documents){searchAliasKeys(query,documents)}
}
