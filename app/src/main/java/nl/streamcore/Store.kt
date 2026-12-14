package nl.streamcore

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class Store(context: Context) {
    private val directory = File(context.noBackupFilesDir,"streamcore").apply { mkdirs() }
    private val alias = "streamcore-v1"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias,null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply { init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()) }.generateKey()
    }
    @Synchronized private fun write(name: String,value: String) {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE,key()); c.updateAAD(name.toByteArray()); val bytes=c.doFinal(value.toByteArray(Charsets.UTF_8)); val f=AtomicFile(File(directory,name)); val out=f.startWrite()
        try { out.write(c.iv.size); out.write(c.iv); out.write(bytes); f.finishWrite(out) } catch(t: Throwable) { f.failWrite(out); throw t }
    }
    @Synchronized private fun read(name: String): String? {
        val f=AtomicFile(File(directory,name)); if(!f.baseFile.exists()) return null
        val b=f.readFully(); require(b.isNotEmpty()); val n=b[0].toInt() and 255; require(n in 12..16 && b.size>n+16)
        val c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,b.copyOfRange(1,n+1))); c.updateAAD(name.toByteArray()); return c.doFinal(b.copyOfRange(n+1,b.size)).toString(Charsets.UTF_8)
    }
    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.s(k:String) = if(isNull(k)) "" else optString(k,"")
    private fun JSONObject.i(k:String) = if(isNull(k)) null else optInt(k)
    private fun JSONObject.l(k:String) = if(isNull(k)) null else optLong(k)
    fun sources(): List<Source> = read("sources")?.let { JSONArray(it).objects().map { j -> Source(j.getString("id"),j.getString("name"),j.getString("url"),SourceKind.valueOf(j.getString("kind")),j.s("user"),j.s("password"),j.s("epg"),j.optBoolean("http"),j.optBoolean("enabled",true)) } }.orEmpty()
    fun saveSources(values: List<Source>) = write("sources",JSONArray(values.map { s -> JSONObject().put("id",s.id).put("name",s.name).put("url",s.url).put("kind",s.kind.name).put("user",s.user).put("password",s.password).put("epg",s.epg).put("http",s.allowHttp).put("enabled",s.enabled) }).toString())
    private fun media(m: Media) = JSONObject().put("id",m.id).put("source",m.source).put("title",m.title).put("kind",m.kind.name).put("url",m.url).put("group",m.group).put("epg",m.epgId).put("logo",m.logo).put("series",m.seriesId).put("desc",m.description).put("season",m.season).put("episode",m.episode).put("hls",m.hls)
    private fun media(j: JSONObject) = Media(j.getString("id"),j.getString("source"),j.getString("title"),MediaKind.valueOf(j.getString("kind")),j.s("url"),j.s("group"),j.s("epg"),j.s("logo"),j.s("series"),j.s("desc"),j.optInt("season"),j.optInt("episode"),j.optBoolean("hls"))
    fun saveSnapshot(id: String,s: Snapshot) {
        val a=s.account?.let { JSONObject().put("status",it.status).put("active",it.active ?: JSONObject.NULL).put("max",it.maximum ?: JSONObject.NULL).put("expiry",it.expiry ?: JSONObject.NULL).put("checked",it.checked).put("formats",JSONArray(it.formats)) }
        write("snapshot-$id",JSONObject().put("items",JSONArray(s.items.map(::media))).put("programmes",JSONArray(s.programmes.map { JSONObject().put("channel",it.channel).put("title",it.title).put("start",it.start).put("end",it.end).put("desc",it.description) })).put("account",a ?: JSONObject.NULL).put("synced",s.synced).put("warning",s.warning ?: JSONObject.NULL).toString())
    }
    fun snapshot(id: String): Snapshot = read("snapshot-$id")?.let { raw -> val j=JSONObject(raw); Snapshot(j.getJSONArray("items").objects().map(::media),j.getJSONArray("programmes").objects().map { Programme(it.s("channel"),it.s("title"),it.getLong("start"),it.getLong("end"),it.s("desc")) },j.optJSONObject("account")?.let { Account(it.s("status"),it.i("active"),it.i("max"),it.l("expiry"),it.getLong("checked"),it.optJSONArray("formats")?.let { f -> (0 until f.length()).map { n -> f.optString(n) } }.orEmpty()) },j.optLong("synced"),j.s("warning").ifBlank { null }) } ?: Snapshot()
    fun remove(id: String) = AtomicFile(File(directory,"snapshot-$id")).delete()
    fun positions(): Map<String,Long> = read("positions")?.let { raw -> val j=JSONObject(raw); j.keys().asSequence().associateWith { j.getLong(it) } }.orEmpty()
    fun savePositions(p: Map<String,Long>) = write("positions",JSONObject(p).toString())
    fun favorites(): Set<String> = read("favorites")?.let { val a=JSONArray(it); (0 until a.length()).map { i -> a.getString(i) }.toSet() }.orEmpty()
    fun saveFavorites(f: Set<String>) = write("favorites",JSONArray(f.toList()).toString())
}
