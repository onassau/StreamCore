package nl.streamcore

import java.util.Locale

/** Source-local, exact endpoint evidence. Never compare a title or a URL across provider scopes. */
internal data class MovieImportKey(val id:String,val endpoint:String?,val title:String?)
internal fun movieImportKey(media:Media,token:(Array<out String>)->String):MovieImportKey {
    require(media.kind==MediaKind.MOVIE)
    val raw=media.url
    val endpoint=raw.takeIf{it.isNotBlank() && runCatching{validateUrl(it,true)}.isSuccess}
        ?.let{token(arrayOf("movie-endpoint-v1",media.source,media.group,it))}
    val title=media.title.trim().lowercase(Locale.ROOT).replace(Regex("\\s+")," ").takeIf{it.isNotBlank()}
        ?.let{token(arrayOf("movie-title-v1",media.source,media.group,it))}
    return MovieImportKey(media.id,endpoint,title)
}

/** The gate runs before quota admission; only admitted rows reserve keys. Existing aliases
 * are diagnosed, never automatically deleted by an additive import. */
internal class MovieImportIntegrity {
    private val ids=hashSetOf<String>()
    private val endpoints=hashMapOf<String,String>()
    private val titles=hashMapOf<String,String>()
    var existingAliases=0; private set
    var incomingAliases=0; private set
    var repeatedIds=0; private set
    var differentEndpoints=0; private set
    var unknownEndpoints=0; private set

    fun seed(key:MovieImportKey){
        if(!ids.add(key.id))return
        if(key.endpoint!=null && endpoints.putIfAbsent(key.endpoint,key.id)!=null)existingAliases++
        observeTitle(key)
    }
    fun isNew(key:MovieImportKey):Boolean {
        if(key.id in ids){repeatedIds++;return false}
        if(key.endpoint!=null && key.endpoint in endpoints){incomingAliases++;return false}
        return true
    }
    fun admitted(key:MovieImportKey){
        check(ids.add(key.id))
        key.endpoint?.let{check(endpoints.putIfAbsent(it,key.id)==null)}
        observeTitle(key)
    }
    private fun observeTitle(key:MovieImportKey){
        val endpoint=key.endpoint
        if(endpoint==null){unknownEndpoints++;return}
        val title=key.title ?: return
        val first=titles.putIfAbsent(title,endpoint)
        if(first!=null && first!=endpoint)differentEndpoints++
    }
}
