package nl.streamcore

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Device-local identities, not authentication or a cloud account. The default ID never changes. */
internal data class LocalProfile(val context:ProfileContext,val name:String,val manageSources:Boolean){
    val owner:Boolean get()=context==ProfileContext.LOCAL
}
internal data class ProfileDirectory(val active:ProfileContext,val profiles:List<LocalProfile>){
    val selected:LocalProfile get()=profiles.first{it.context==active}
}
internal fun profileStorageName(base:String,profile:ProfileContext)=
    if(profile==ProfileContext.LOCAL)base else "$base:${profile.id}"

internal fun profilePrefs(context:Context,base:String,profile:ProfileContext)=
    context.applicationContext.getSharedPreferences(profileStorageName(base,profile),Context.MODE_PRIVATE)

internal class LocalProfiles(context:Context,storage:String="local_profiles"){
    private val prefs=context.applicationContext.getSharedPreferences(storage,Context.MODE_PRIVATE)
    private fun initial()=ProfileDirectory(ProfileContext.LOCAL,listOf(LocalProfile(ProfileContext.LOCAL,tr("Eigenaar"),true)))
    fun read():ProfileDirectory=synchronized(lock){readLocked()}
    private fun readLocked():ProfileDirectory{
        val raw=prefs.getString("directory",null) ?: return initial()
        // Fail closed on corruption; never replace the directory or silently expose the owner.
        val json=JSONObject(raw)
        val rows=json.getJSONArray("profiles")
        val profiles=(0 until rows.length()).map{idx->
            val row=rows.getJSONObject(idx)
            val id=row.getString("id")
            require(id==ProfileContext.LOCAL.id || UUID.fromString(id).toString()==id)
            LocalProfile(ProfileContext(id),row.getString("name"),id==ProfileContext.LOCAL.id || row.getBoolean("manageSources"))
        }
        require(profiles.size in 1..MAX_PROFILES && profiles.map{it.context}.distinct().size==profiles.size && profiles.count{it.owner}==1)
        require(profiles.all{validName(it.name)} && profiles.map{it.name.lowercase(java.util.Locale.ROOT)}.distinct().size==profiles.size)
        val active=ProfileContext(json.getString("active"))
        require(profiles.any{it.context==active})
        return ProfileDirectory(active,profiles)
    }
    private fun write(next:ProfileDirectory):ProfileDirectory{
        val rows=JSONArray()
        next.profiles.forEach{rows.put(JSONObject().put("id",it.context.id).put("name",it.name).put("manageSources",it.manageSources))}
        check(prefs.edit().putString("directory",JSONObject().put("active",next.active.id).put("profiles",rows).toString()).commit())
        return next
    }
    fun select(actor:ProfileContext,target:ProfileContext)=synchronized(lock){
        val current=readLocked()
        require(current.active==actor && current.profiles.any{it.context==target})
        write(current.copy(active=target))
    }
    fun save(actor:ProfileContext,target:ProfileContext?,name:String,manageSources:Boolean)=synchronized(lock){
        val current=readLocked()
        require(current.active==actor && actor==ProfileContext.LOCAL)
        val clean=name.trim()
        require(validName(clean) && current.profiles.none{it.context!=target && it.name.equals(clean,true)})
        val existing=current.profiles.firstOrNull{it.context==target}
        require(target==null || existing!=null)
        require(existing!=null || current.profiles.size<MAX_PROFILES)
        val updated=LocalProfile(existing?.context ?: ProfileContext(UUID.randomUUID().toString()),clean,existing?.owner==true || manageSources)
        write(current.copy(profiles=if(existing==null)current.profiles+updated else current.profiles.map{if(it.context==target)updated else it}))
    }
    companion object{
        private val lock=Any()
        const val MAX_PROFILES=12
        fun validName(name:String)=name.isNotBlank() && name.length<=40 && name.none{it.isISOControl()}
    }
}
