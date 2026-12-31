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
    private fun key(): SecretKey = synchronized(keyLock) {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias,null) as? SecretKey)?.let { return@synchronized it }
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply { init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()) }.generateKey()
    }
    /**
     * One at a time in the whole app, not per [Store]: every screen, engine and background task has its own one, and opening an
     * [AtomicFile] while another one writes takes it for a write that broke off. It then puts the previous content back, or removes
     * the new one, and the change is lost without a sign.
     */
    private fun write(name: String,value: String) {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE,key()); c.updateAAD(name.toByteArray()); val bytes=c.doFinal(value.toByteArray(Charsets.UTF_8))
        synchronized(fileLock){
            val f=AtomicFile(File(directory,name)); val out=f.startWrite()
            try { out.write(c.iv.size); out.write(c.iv); out.write(bytes); f.finishWrite(out) } catch(t: Throwable) { f.failWrite(out); throw t }
        }
    }
    private fun read(name: String): String? {
        // Without looking first whether the file is there: after a write that broke off, only opening it brings the previous content back.
        val bytes=synchronized(fileLock){try{AtomicFile(File(directory,name)).readFully()}catch(_:java.io.FileNotFoundException){return null}}
        return decode(name,bytes)
    }
    private fun drop(name:String)=synchronized(fileLock){AtomicFile(File(directory,name)).delete()}
    /** For the second process of the app. Opening an [AtomicFile] there could undo a write that is going on here, so it only looks. */
    fun sourcesElsewhere():List<Source>{
        val b=File(directory,"sources").takeIf{it.exists()}?.readBytes() ?: return emptyList();return sources(decode("sources",b))
    }
    private fun decode(name:String,b:ByteArray):String {
        require(b.isNotEmpty()); val n=b[0].toInt() and 255; require(n in 12..16 && b.size>n+16)
        val c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,b.copyOfRange(1,n+1))); c.updateAAD(name.toByteArray()); return c.doFinal(b.copyOfRange(n+1,b.size)).toString(Charsets.UTF_8)
    }
    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.s(k:String) = if(isNull(k)) "" else optString(k,"")
    private fun JSONObject.i(k:String) = if(isNull(k)) null else optInt(k)
    private fun JSONObject.l(k:String) = if(isNull(k)) null else optLong(k)
    fun sources(): List<Source> = read("sources")?.let(::sources).orEmpty()
    private fun sources(raw:String): List<Source> = raw.let { JSONArray(it).objects().map { j -> Source(j.getString("id"),j.getString("name"),j.getString("url"),SourceKind.valueOf(j.getString("kind")),j.s("user"),j.s("password"),j.s("epg"),j.optBoolean("http"),j.optBoolean("enabled",true)) } }
    fun saveSources(values: List<Source>) = write("sources",JSONArray(values.map { s -> JSONObject().put("id",s.id).put("name",s.name).put("url",s.url).put("kind",s.kind.name).put("user",s.user).put("password",s.password).put("epg",s.epg).put("http",s.allowHttp).put("enabled",s.enabled) }).toString())
    private fun media(m: Media) = JSONObject().put("id",m.id).put("source",m.source).put("title",m.title).put("kind",m.kind.name).put("url",m.url).put("group",m.group).put("epg",m.epgId).put("logo",m.logo).put("series",m.seriesId).put("desc",m.description).put("season",m.season).put("episode",m.episode).put("hls",m.hls)
    private fun media(j: JSONObject) = Media(j.getString("id"),j.getString("source"),j.getString("title"),MediaKind.valueOf(j.getString("kind")),j.s("url"),j.s("group"),j.s("epg"),j.s("logo"),j.s("series"),j.s("desc"),j.optInt("season"),j.optInt("episode"),j.optBoolean("hls"))
    private fun accountJson(a: Account?)=a?.let { JSONObject().put("status",it.status).put("active",it.active ?: JSONObject.NULL).put("max",it.maximum ?: JSONObject.NULL).put("expiry",it.expiry ?: JSONObject.NULL).put("checked",it.checked).put("formats",JSONArray(it.formats)) }
    private fun accountFrom(j: JSONObject)=j.optJSONObject("account")?.let { Account(it.s("status"),it.i("active"),it.i("max"),it.l("expiry"),it.getLong("checked"),it.optJSONArray("formats")?.let { f -> (0 until f.length()).map{n->f.optString(n)} }.orEmpty()) }
    private fun programme(p: Programme)=JSONObject().put("channel",p.channel).put("title",p.title).put("start",p.start).put("end",p.end).put("desc",p.description)
    private fun programme(j: JSONObject)=Programme(j.s("channel"),j.s("title"),j.getLong("start"),j.getLong("end"),j.s("desc"))
    private fun names(j: JSONObject?, key:String): List<String> {
        val a=j?.optJSONArray(key) ?: return emptyList()
        return (0 until a.length()).map{a.getString(it)}
    }
    @Synchronized fun saveSnapshot(id: String,s: Snapshot,previous: Snapshot?=null) {
        val prefix="snapshot-$id"
        val manifest=read(prefix)?.let{JSONObject(it)}
        val chunked=manifest?.optInt("schema")==2
        val generation=java.util.UUID.randomUUID().toString()
        val created=ArrayList<String>()
        fun <T> chunks(values: List<T>,type: String,encode:(T)->JSONObject): List<String> {
            val result=ArrayList<String>()
            var from=0
            while(from<values.size) {
                val to=minOf(from+256,values.size)
                val name="$prefix-$generation-$type-${result.size}"
                created+=name
                write(name,JSONArray(values.subList(from,to).map(encode)).toString())
                result+=name
                from=to
            }
            return result
        }
        val itemNames: List<String>
        val programmeNames: List<String>
        try {
            itemNames=if(chunked && previous?.items===s.items) names(manifest,"itemsChunks") else chunks(s.items,"m",::media)
            programmeNames=if(chunked && previous?.programmes===s.programmes) names(manifest,"programmeChunks") else chunks(s.programmes,"p",::programme)
            write(prefix,JSONObject().put("schema",2).put("itemsChunks",JSONArray(itemNames)).put("programmeChunks",JSONArray(programmeNames)).put("account",accountJson(s.account) ?: JSONObject.NULL).put("synced",s.synced).put("warning",s.warning ?: JSONObject.NULL).put("guide",s.guideUrl).toString())
        } catch(e: Exception) {
            created.forEach(::drop)
            throw e
        }
        val keep=(itemNames+programmeNames).toHashSet()
        directory.listFiles()?.filter{it.name.startsWith("$prefix-") && it.name !in keep}?.forEach{it.delete()}
    }
    @Synchronized fun snapshot(id: String): Snapshot {
        val prefix="snapshot-$id"
        val j=JSONObject(read(prefix) ?: return Snapshot())
        fun <T> loadChunks(key:String,decode:(JSONObject)->T): List<T> {
            val out=ArrayList<T>()
            for(name in names(j,key)) {
                require(name.startsWith("$prefix-") && '/' !in name && '\\' !in name)
                val a=JSONArray(read(name) ?: error(tr("Catalogusdeel ontbreekt")))
                for(i in 0 until a.length()) out+=decode(a.getJSONObject(i))
            }
            return out
        }
        val items=if(j.optInt("schema")==2) loadChunks("itemsChunks",::media) else j.getJSONArray("items").objects().map(::media)
        val programmes=if(j.optInt("schema")==2) loadChunks("programmeChunks",::programme) else j.getJSONArray("programmes").objects().map(::programme)
        return Snapshot(items,programmes,accountFrom(j),j.optLong("synced"),j.s("warning").ifBlank{null},j.s("guide"))
    }
    @Synchronized fun remove(id: String) {
        val prefix="snapshot-$id"
        drop(prefix)
        directory.listFiles()?.filter{it.name.startsWith("$prefix-")}?.forEach{it.delete()}
    }
    fun positions(): Map<String,Long> = read("positions")?.let { raw -> val j=JSONObject(raw); j.keys().asSequence().associateWith { j.getLong(it) } }.orEmpty()
    fun savePositions(p: Map<String,Long>) = write("positions",JSONObject(p).toString())
    internal fun seriesObservations(profile:ProfileContext=ProfileContext.LOCAL):Map<String,SeriesObservation> = read(profileStorageName("series-observations-v1",profile))?.let(::decodeSeriesObservations).orEmpty()
    internal fun saveSeriesObservations(entries:Map<String,SeriesObservation>,profile:ProfileContext=ProfileContext.LOCAL) = write(profileStorageName("series-observations-v1",profile),encodeSeriesObservations(entries))
    fun favorites(): Set<String> = read("favorites")?.let { val a=JSONArray(it); (0 until a.length()).map { i -> a.getString(i) }.toSet() }.orEmpty()
    fun saveFavorites(f: Set<String>) = write("favorites",JSONArray(f.toList()).toString())

    companion object { private val keyLock=Any(); private val fileLock=Any(); private val catalogKeyLock=Any(); private val streamTrackLock=Any() }
    internal fun readStreamTracks(media:List<Media>,now:Long=System.currentTimeMillis()):Map<String,StreamTrackSnapshot> = synchronized(streamTrackLock){
        val j=runCatching{JSONObject(read("observed-stream-tracks") ?: "{}")}.getOrElse{JSONObject()}
        media.mapNotNull{m->
            val k=streamTrackKey(m)
            j.optJSONObject(k)?.let{StreamTrackSnapshot.decode(it)}?.takeIf{it.fresh(now)}?.let{k to it}
        }.toMap()
    }
    internal fun saveStreamTracks(media:Media,snapshot:StreamTrackSnapshot)=synchronized(streamTrackLock){
        val j=runCatching{JSONObject(read("observed-stream-tracks") ?: "{}")}.getOrElse{JSONObject()}
        val key=streamTrackKey(media)
        val old=j.optJSONObject(key)?.let{StreamTrackSnapshot.decode(it)}
        if(old!=null && old.copy(observedAt=snapshot.observedAt)==snapshot &&
            snapshot.observedAt-old.observedAt in 0L..3600000L)return@synchronized
        j.put(key,snapshot.json())
        val retained=j.keys().asSequence().mapNotNull{k->j.optJSONObject(k)?.let{StreamTrackSnapshot.decode(it)}?.takeIf{it.fresh(snapshot.observedAt)}?.let{k to it}}
            .sortedByDescending{it.second.observedAt}.take(256).toList()
        val out=JSONObject()
        retained.forEach{(k,v)->out.put(k,v.json())}
        write("observed-stream-tracks",out.toString())
    }
    // One result per real playback session. A later stall or failure replaces that session's start.
    private fun samples(now:Long):List<Pair<Long,PlaybackSample>> = runCatching{
        val raw=JSONArray(read("playback-experience") ?: "[]")
        require(raw.length()<=256)
        raw.objects().mapNotNull{j->
            val at=j.getLong("at")
            if(now-at !in 0L until 7*86_400_000L)return@mapNotNull null
            j.getLong("start") to PlaybackSample(j.getString("key"),j.getString("provider"),at,
                PlaybackOutcome.valueOf(j.getString("result")),j.optLong("bps").coerceIn(0,10_000_000_000L))
        }
    }.getOrDefault(emptyList())

    internal fun recordExperience(start:Long,result:PlaybackSample)=synchronized(streamTrackLock){
        val rows=listOf(start to result)+samples(result.time).filterNot{it.first==start && it.second.key==result.key}.take(255)
        write("playback-experience",JSONArray(rows.map{(id,r)->JSONObject().put("start",id).put("at",r.time)
            .put("key",r.key).put("provider",r.provider).put("result",r.outcome.name).put("bps",r.bandwidth)}).toString())
    }

    internal fun playbackEvidence(media:List<Media>,now:Long=System.currentTimeMillis()):PlaybackEvidence =
        synchronized(streamTrackLock){PlaybackEvidence(readStreamTracks(media,now),samples(now).map{it.second})}

    internal fun clearPlaybackEvidence()=synchronized(streamTrackLock){
        for(name in listOf("observed-stream-tracks","playback-experience"))drop(name)
    }
    fun catalogCrypto():CatalogCrypto = synchronized(catalogKeyLock) {
        val raw=read("catalog-key")?.let { android.util.Base64.decode(it,android.util.Base64.NO_WRAP) } ?: ByteArray(32).also {
            java.security.SecureRandom().nextBytes(it)
            write("catalog-key",android.util.Base64.encodeToString(it,android.util.Base64.NO_WRAP))
        }
        CatalogCrypto(javax.crypto.spec.SecretKeySpec(raw,"AES"))
    }
    fun metadata(id:String):Snapshot {
        val j=JSONObject(read("metadata-$id") ?: read("snapshot-$id") ?: return Snapshot())
        return Snapshot(account=accountFrom(j),synced=j.optLong("synced"),warning=j.s("warning").ifBlank{null},guideUrl=j.s("guide"))
    }
    fun saveMetadata(id:String,s:Snapshot) {
        write("metadata-$id",JSONObject().put("account",accountJson(s.account) ?: JSONObject.NULL).put("synced",s.synced).put("warning",s.warning ?: JSONObject.NULL).put("guide",s.guideUrl).toString())
    }
    fun visitLegacy(id:String,onMedia:(Media)->Unit,onProgramme:(Programme)->Unit) {
        val prefix="snapshot-$id"
        val j=JSONObject(read(prefix) ?: return)
        fun visit(array:JSONArray,consume:(JSONObject)->Unit) { for(i in 0 until array.length()) consume(array.getJSONObject(i)) }
        if(j.optInt("schema")==2) {
            for(n in names(j,"itemsChunks")) { require(n.startsWith("$prefix-") && '/' !in n && '\\' !in n); visit(JSONArray(read(n) ?: error("Missing catalog chunk"))) { onMedia(media(it)) } }
            for(n in names(j,"programmeChunks")) { require(n.startsWith("$prefix-") && '/' !in n && '\\' !in n); visit(JSONArray(read(n) ?: error("Missing EPG chunk"))) { onProgramme(programme(it)) } }
        } else {
            visit(j.getJSONArray("items")) { onMedia(media(it)) }
            visit(j.getJSONArray("programmes")) { onProgramme(programme(it)) }
        }
    }
    fun removeMetadata(id:String) = drop("metadata-$id")
}
