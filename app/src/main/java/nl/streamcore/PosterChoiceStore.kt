package nl.streamcore

import android.content.Context
import android.util.Base64
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Explicit artwork choices are independent of metadata refresh and poster-match evidence.
 * Encrypted local references, never artwork URLs; revalidate current visible membership. */
internal object PosterChoiceStore {
    private val lock=Any()
    private val revision=MutableStateFlow(0L)
    val changes=revision.asStateFlow()
    private fun prefs(context:Context)=context.getSharedPreferences("selected_poster_v1",Context.MODE_PRIVATE)
    private fun token(m:Media)=stableId("poster-choice-v1",m.source,m.kind.name,m.id,m.title,m.releaseDate.toString())
    fun has(context:Context,m:Media)=prefs(context).contains(token(m))
    fun select(context:Context,members:List<Media>,selected:Media?):Boolean=synchronized(lock){
        val crypto=Store(context).catalogCrypto()
        val p=prefs(context);val e=p.edit()
        val json=if(selected==null)JSONObject().put("mode","metadata") else JSONObject().put("mode","provider")
            .put("source",selected.source).put("id",selected.id).put("token",token(selected))
        for(m in members.distinctBy(::token).take(100)){
            val key=token(m)
            e.putString(key,Base64.encodeToString(crypto.seal(key,json.toString()),Base64.NO_WRAP))
        }
        val ok=e.commit()
        if(ok)revision.update{it+1}
        ok
    }
    suspend fun provider(context:Context,reference:Media):Pair<Media,Source>?{
        val key=token(reference)
        val value=prefs(context).getString(key,null) ?: return null
        val store=Store(context);val crypto=store.catalogCrypto();val db=CatalogDb.open(context)
        val json=JSONObject(crypto.open(key,Base64.decode(value,Base64.NO_WRAP)))
        if(json.optString("mode")!="provider")return null
        val sources=store.sources().filter{it.enabled}
        val source=sources.firstOrNull{it.id==json.optString("source")} ?: return null
        if(sources.none{it.id==reference.source})return null
        val row=db.catalog().playableRow(source.id,reference.kind.name,json.optString("id")) ?: return null
        val candidate=crypto.media(row)
        if(token(candidate)!=json.optString("token"))return null
        if(token(candidate)!=key){
            val session=IdentityPublication.session.value;val scope=identitySourceScope(sources.map{it.id})
            val a=db.identityIndex().confirmedLogicalId(reference.source,reference.id,reference.kind.name,session,scope)
            val b=db.identityIndex().confirmedLogicalId(candidate.source,candidate.id,candidate.kind.name,session,scope)
            if(a==null || a!=b)return null
        }
        return candidate to source
    }
}
