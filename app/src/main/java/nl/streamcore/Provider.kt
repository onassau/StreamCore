package nl.streamcore

import android.util.Xml
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

class Provider {
    private val http = OkHttpClient.Builder().connectTimeout(15,TimeUnit.SECONDS).readTimeout(40,TimeUnit.SECONDS).callTimeout(90,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
    private fun fetch(url: String, source: Source, limit: Int = 64*1024*1024): ByteArray {
        var target = validateUrl(url,source.allowHttp)
        repeat(5) {
            http.newCall(Request.Builder().url(target.toString()).header("User-Agent","StreamCore/0.1").build()).execute().use { r ->
                if(r.code in listOf(301,302,303,307,308)) {
                    val next = validateUrl(target.resolve(r.header("Location") ?: error("Redirect zonder locatie")).toString(),source.allowHttp)
                    require(!(target.scheme.equals("https",true) && next.scheme.equals("http",true))) { "Onveilige redirect geweigerd" }
                    require(next.host.equals(target.host,true) && next.port == target.port) { "Redirect naar andere server geweigerd" }
                    target = next
                } else {
                    require(r.isSuccessful) { "HTTP ${r.code}" }
                    val body = r.body ?: error("Lege response")
                    require(body.contentLength() <= limit) { "Response te groot" }
                    val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(16384)
                    body.byteStream().use { input -> while(true) { val n = input.read(buf); if(n < 0) break; require(out.size()+n <= limit) { "Response te groot" }; out.write(buf,0,n) } }
                    return out.toByteArray()
                }
            }
        }
        error("Te veel redirects")
    }
    private fun json(url: String,s: Source) = JSONObject(fetch(url,s).toString(Charsets.UTF_8))
    private fun array(url: String,s: Source) = JSONArray(fetch(url,s).toString(Charsets.UTF_8))
    private fun JSONArray.objects() = (0 until length()).asSequence().mapNotNull { optJSONObject(it) }
    private fun JSONObject.str(key: String) = if(isNull(key)) "" else optString(key,"")
    private fun JSONObject.count(key: String) = str(key).toIntOrNull()?.takeIf { it >= 0 }
    fun account(s: Source): Account? {
        val x = xtream(s) ?: return null
        val u = json(x.api(),s).optJSONObject("user_info") ?: error("Geen Xtream-accountgegevens")
        val status = u.str("status").ifBlank { if(u.str("auth") == "1") "Active" else "Unknown" }
        return Account(status,u.count("active_cons"),u.count("max_connections"),expiryMillis(u.str("exp_date")),formats=u.optJSONArray("allowed_output_formats")?.let { f -> (0 until f.length()).map { f.optString(it) } }.orEmpty())
    }
    private fun categories(x: Xtream,s: Source,action: String) = array(x.api(action),s).objects().associate { it.str("category_id") to it.str("category_name") }
    private fun catalog(x: Xtream,s: Source,kind: MediaKind, liveFormat: String = "ts"): List<Media> {
        val (action, catAction, key) = when(kind) { MediaKind.TV -> Triple("get_live_streams","get_live_categories","stream_id"); MediaKind.MOVIE -> Triple("get_vod_streams","get_vod_categories","stream_id"); else -> Triple("get_series","get_series_categories","series_id") }
        val cats = runCatching { categories(x,s,catAction) }.getOrDefault(emptyMap())
        return array(x.api(action),s).objects().mapNotNull { j ->
            val id = j.str(key); if(id.isBlank()) return@mapNotNull null
            val ext = j.str("container_extension").ifBlank { if(kind == MediaKind.TV) "ts" else "mp4" }
            val url = when(kind) { MediaKind.TV -> x.stream("live",id,liveFormat); MediaKind.MOVIE -> x.stream("movie",id,ext); else -> "" }
            Media(stableId(s.id,kind.name,id),s.id,j.str("name").ifBlank { id },kind,url,cats[j.str("category_id")].orEmpty(),j.str("epg_channel_id"),j.str("stream_icon").ifBlank { j.str("cover") },if(kind == MediaKind.SERIES) id else "",j.str("plot"),hls=url.endsWith(".m3u8"))
        }.toList()
    }
    fun sync(s: Source, old: Snapshot): Snapshot {
        val x = xtream(s)
        val warnings = mutableListOf<String>()
        val a = if(x != null) runCatching { account(s) }.getOrElse { warnings += "Accountstatus niet beschikbaar"; old.account } else null
        var guide = s.epg.ifBlank { x?.epg().orEmpty() }
        val path = validateUrl(s.url,s.allowHttp).path.orEmpty().lowercase()
        val direct = s.kind == SourceKind.DIRECT || (s.kind == SourceKind.AUTO && x == null && path.substringAfterLast('.') in setOf("ts","mp4","mkv","mpd","aac","mp3"))
        val items = when {
            direct -> listOf(Media(stableId(s.id,s.url),s.id,s.name,if(path.substringAfterLast('.') in setOf("mp4","mkv")) MediaKind.MOVIE else MediaKind.TV,s.url,hls=path.endsWith(".m3u8")))
            x != null && s.kind != SourceKind.M3U -> {
                val results = listOf(MediaKind.TV,MediaKind.MOVIE,MediaKind.SERIES).map { kind -> runCatching { catalog(x,s,kind,if(a?.formats?.contains("ts")==false && a.formats.contains("m3u8")) "m3u8" else "ts") }.getOrElse { warnings += "${kind.name}: synchronisatie mislukt"; old.items.filter { it.kind == kind } } }
                if(results.all { it.isEmpty() } && warnings.isNotEmpty() && old.items.isEmpty() && path.endsWith("get.php")) {
                    val p = M3u.parse(fetch(s.url,s).toString(Charsets.UTF_8),s); if(s.epg.isBlank()) guide = p.epgUrl ?: guide; p.media
                } else results.flatten()
            }
            else -> {
                val p = M3u.parse(fetch(s.url,s).toString(Charsets.UTF_8),s); if(s.epg.isBlank()) guide = p.epgUrl ?: guide; p.media
            }
        }
        val programmes = if(guide.isBlank()) emptyList() else runCatching { xmltv(fetch(guide,s)) }.getOrElse { warnings += "EPG niet beschikbaar"; old.programmes }
        return Snapshot(items.distinctBy { it.id },programmes,a,System.currentTimeMillis(),warnings.joinToString(" · ").ifBlank { null })
    }
    fun episodes(s: Source, series: Media, snapshot: Snapshot): List<Media> {
        if(series.url.isNotBlank()) return emptyList()
        val local = snapshot.items.filter { it.kind == MediaKind.EPISODE && it.seriesId == series.id }
        if(local.isNotEmpty()) return local.sortedWith(compareBy({it.season},{it.episode},{it.title}))
        val x = xtream(s) ?: return emptyList()
        val response = json(x.api("get_series_info",mapOf("series_id" to series.seriesId)),s)
        val eps = response.optJSONObject("episodes") ?: return emptyList()
        return eps.keys().asSequence().flatMap { season -> (eps.optJSONArray(season) ?: JSONArray()).objects().mapNotNull { j ->
            val id = j.str("id"); if(id.isBlank()) return@mapNotNull null
            val url = x.stream("series",id,j.str("container_extension").ifBlank { "mp4" })
            Media(stableId(s.id,"episode",id),s.id,j.str("title").ifBlank { "Aflevering ${j.str("episode_num")}" },MediaKind.EPISODE,url,series.group,seriesId=series.id,season=j.str("season").toIntOrNull() ?: season.toIntOrNull() ?: 0,episode=j.str("episode_num").toIntOrNull() ?: 0)
        } }.sortedWith(compareBy({it.season},{it.episode},{it.title})).toList()
    }
    private fun xmltv(bytes: ByteArray): List<Programme> {
        val stream = ByteArrayInputStream(bytes)
        val input = if(bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) GZIPInputStream(stream) else stream
        val bounded = object: java.io.FilterInputStream(input) {
            var total = 0L
            override fun read(): Int { val n = super.read(); if(n >= 0) total++; require(total <= 128L*1024*1024); return n }
            override fun read(b: ByteArray, off: Int, len: Int): Int { val n = super.read(b,off,len); if(n > 0) total+=n; require(total <= 128L*1024*1024); return n }
        }
        fun timestamp(raw: String?): Long? = runCatching { val v = raw.orEmpty().trim(); val normalized = if(v.length == 14) "$v +0000" else v; OffsetDateTime.parse(normalized,DateTimeFormatter.ofPattern("yyyyMMddHHmmss xx")).toInstant().toEpochMilli() }.getOrNull()
        val now = System.currentTimeMillis(); val from = now-24*3600000L; val until = now+7*24*3600000L
        val out = mutableListOf<Programme>()
        bounded.use { b ->
            val p = Xml.newPullParser(); p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false); p.setInput(b,null)
            var channel = ""; var start: Long? = null; var end: Long? = null; var title = ""; var desc = ""; var inside = false
            while(p.eventType != XmlPullParser.END_DOCUMENT) {
                when(p.eventType) {
                    XmlPullParser.DOCDECL -> error("DOCTYPE niet toegestaan")
                    XmlPullParser.START_TAG -> when(p.name) {
                        "programme" -> { inside=true; channel=p.getAttributeValue(null,"channel").orEmpty(); start=timestamp(p.getAttributeValue(null,"start")); end=timestamp(p.getAttributeValue(null,"stop")); title=""; desc="" }
                        "title" -> if(inside) { val value=p.nextText(); if(title.isEmpty()) title=value }
                        "desc" -> if(inside) { val value=p.nextText(); if(desc.isEmpty()) desc=value }
                    }
                    XmlPullParser.END_TAG -> if(p.name == "programme") { val a=start; val z=end; if(a != null && z != null && z>a && z>from && a<until && title.isNotBlank() && channel.isNotBlank()) { require(out.size<500000) { "EPG te groot" }; out+=Programme(channel,title,a,z,desc) }; inside=false }
                }
                p.nextToken()
            }
        }
        return out
    }
}
