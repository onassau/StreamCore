package nl.streamcore

import android.util.Xml
import android.util.JsonReader
import android.util.JsonToken
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

class Provider {
    private val http = OkHttpClient.Builder().connectTimeout(15,TimeUnit.SECONDS).readTimeout(40,TimeUnit.SECONDS).callTimeout(8,TimeUnit.MINUTES).followRedirects(false).followSslRedirects(false).withDemoProvider().build()
    internal fun cancelRequests(){http.dispatcher.cancelAll()}
    private fun <T> readResponse(url: String, source: Source, limit: Long, consume: (InputStream) -> T): T {
        var target = validateUrl(url,source.allowHttp)
        repeat(5) {
            if(Thread.currentThread().isInterrupted)throw CancellationException(tr("Import geannuleerd"))
            http.newCall(Request.Builder().url(target.toString()).header("User-Agent",PROVIDER_USER_AGENT).build()).execute().use { r ->
                if(r.code in listOf(301,302,303,307,308)) {
                    val next = validateUrl(target.resolve(r.header("Location") ?: error(tr("Redirect zonder locatie"))).toString(),source.allowHttp)
                    require(!(target.scheme.equals("https",true) && next.scheme.equals("http",true)))
                    require(next.host.equals(target.host,true) && next.port == target.port)
                    target = next
                } else {
                    if(!r.isSuccessful) throw java.io.IOException("HTTP response rejected")
                    val body = r.body ?: error(tr("Lege response"))
                    require(body.contentLength() <= limit)
                    val bounded = object: java.io.FilterInputStream(body.byteStream()) {
                        var count = 0L
                        override fun read(): Int { val v=super.read(); if(v>=0) count++; require(count<=limit); return v }
                        override fun read(b: ByteArray, off: Int, len: Int): Int { val n=super.read(b,off,len); if(n>0) count+=n; require(count<=limit); return n }
                    }
                    return bounded.use(consume)
                }
            }
        }
        error(tr("Te veel redirects"))
    }
    private fun fetch(url: String, source: Source): ByteArray = readResponse(url,source,8L*1024*1024) { it.readBytes() }
    private fun playlist(s: Source): Playlist = readResponse(s.url,s,64L*1024*1024) { input ->
        input.bufferedReader(Charsets.UTF_8).use { M3u.parseLines(it.lineSequence(),s) }
    }
    private fun <T> attempt(block: () -> T): Result<T> = try { Result.success(block()) } catch(e: CancellationException) { throw e } catch(e: Exception) { Result.failure(e) }
    private fun rows(url: String,s: Source,wanted: Set<String>,consume: (Map<String,String>)->Unit) {
        readResponse(url,s,128L*1024*1024) { input ->
            JsonReader(input.bufferedReader(Charsets.UTF_8)).use { reader ->
                reader.beginArray()
                while(reader.hasNext()) {
                    if(Thread.currentThread().isInterrupted)throw CancellationException(tr("Import geannuleerd"))
                    if(reader.peek()!=JsonToken.BEGIN_OBJECT) { reader.skipValue(); continue }
                    val row=HashMap<String,String>()
                    reader.beginObject()
                    while(reader.hasNext()) {
                        if(Thread.currentThread().isInterrupted) {
                            throw CancellationException(tr("Import geannuleerd"))
                        }
                        val key=reader.nextName()
                        if(key !in wanted) { reader.skipValue(); continue }
                        when(reader.peek()) {
                            JsonToken.STRING, JsonToken.NUMBER -> row[key]=reader.nextString()
                            JsonToken.BOOLEAN -> row[key]=reader.nextBoolean().toString()
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                    consume(row)
                }
                reader.endArray()
                require(reader.peek()==JsonToken.END_DOCUMENT)
            }
        }
    }
    private fun json(url: String,s: Source) = JSONObject(fetch(url,s).toString(Charsets.UTF_8))
    private fun array(url: String,s: Source) = JSONArray(fetch(url,s).toString(Charsets.UTF_8))
    private fun JSONArray.objects() = (0 until length()).asSequence().mapNotNull { optJSONObject(it) }
    private fun JSONObject.str(key: String) = if(isNull(key)) "" else optString(key,"")
    private fun JSONObject.count(key: String) = str(key).toIntOrNull()?.takeIf { it >= 0 }
    fun account(s: Source): Account? {
        val x = xtream(s) ?: return null
        val u = json(x.api(),s).optJSONObject("user_info") ?: error(tr("Geen Xtream-accountgegevens"))
        val status = u.str("status").ifBlank { if(u.str("auth") == "1") "Active" else "Unknown" }
        return Account(status,u.count("active_cons"),u.count("max_connections"),expiryMillis(u.str("exp_date")),formats=u.optJSONArray("allowed_output_formats")?.let { f -> (0 until f.length()).map { f.optString(it) } }.orEmpty())
    }
    private fun categories(x: Xtream,s: Source,action: String): Map<String,String> {
        val cats=HashMap<String,String>()
        rows(x.api(action),s,setOf("category_id","category_name")) { j -> j["category_id"]?.takeIf{it.isNotBlank()}?.let { cats[it]=j["category_name"].orEmpty().take(512) } }
        return cats
    }
    fun streamCatalog(x: Xtream,s: Source,kind: MediaKind,liveFormat: String="ts",emit:(Media)->Unit) {
        val (action, catAction, key)=when(kind) {
            MediaKind.TV -> Triple("get_live_streams","get_live_categories","stream_id")
            MediaKind.MOVIE -> Triple("get_vod_streams","get_vod_categories","stream_id")
            else -> Triple("get_series","get_series_categories","series_id")
        }
        val cats=attempt { categories(x,s,catAction) }.getOrDefault(emptyMap())
        var count=0
        rows(x.api(action),s,setOf(key,"name","category_id","container_extension","epg_channel_id","stream_icon","cover","plot","added","last_modified","release_date","releaseDate","year","release_year","releaseYear") + (if(kind==MediaKind.MOVIE) movieArtworkFields else emptyList())) { j ->
            val id=j[key].orEmpty()
            if(id.isNotBlank()) {
                require(count++<200000)
                val ext=j["container_extension"].orEmpty().ifBlank { if(kind==MediaKind.TV) "ts" else "mp4" }
                val url=when(kind) { MediaKind.TV -> x.stream("live",id,liveFormat); MediaKind.MOVIE -> x.stream("movie",id,ext); else -> "" }
                val artwork=if(kind==MediaKind.MOVIE) movieArtwork(j,s.allowHttp) else emptyList()
                emit(Media(stableId(s.id,kind.name,id),s.id,j["name"].orEmpty().ifBlank{id}.take(1024),kind,url,cats[j["category_id"]].orEmpty(),j["epg_channel_id"].orEmpty().take(512),if(kind==MediaKind.MOVIE) artwork.firstOrNull().orEmpty() else j["stream_icon"].orEmpty().ifBlank{j["cover"].orEmpty()}.take(4096),if(kind==MediaKind.SERIES) id else "",j["plot"].orEmpty().take(2048),hls=url.endsWith(".m3u8"),providerAdded=providerAddedMillis(j["added"]) ?: providerAddedMillis(j["last_modified"]).takeIf{kind==MediaKind.SERIES},releaseDate=providerReleaseMillis(j["release_date"]) ?: providerReleaseMillis(j["releaseDate"]),artworkAlternatives=artwork.drop(1),providerYear=explicitProviderYear(j["year"],j["release_year"],j["releaseYear"],j["release_date"],j["releaseDate"])))
            }
        }
    }
    private fun catalog(x:Xtream,s:Source,kind:MediaKind,liveFormat:String):List<Media> {
        val list=ArrayList<Media>()
        streamCatalog(x,s,kind,liveFormat){list.add(it)}
        return list.distinctBy{it.id}
    }
    fun streamPlaylist(s:Source,emit:(Media)->Unit):Playlist = readResponse(s.url,s,128L*1024*1024) { input ->
        input.bufferedReader(Charsets.UTF_8).use { M3u.stream(it.lineSequence(),s,emit) }
    }
    fun streamGuide(s:Source,guide:String,ids:Set<String>,emit:(Programme)->Unit) {
        try { readResponse(guide,s,128L*1024*1024) { xmltv(it,ids,emit) } }
        catch(ex:org.xmlpull.v1.XmlPullParserException) { throw GuideImportException(tr("Ongeldige XMLTV-structuur")) }
        catch(ex:java.util.zip.ZipException) { throw GuideImportException(tr("Ongeldig gzip-bestand")) }
    }
    suspend fun sync(s: Source,old: Snapshot,checkpoint: suspend (Snapshot,String)->Unit): Snapshot {
        val x=xtream(s)
        val warnings=mutableListOf<String>()
        var current=old.copy(synced=System.currentTimeMillis(),warning=tr("Catalogussynchronisatie gestart"))
        checkpoint(current,tr("Accountstatus"))
        val a=if(x!=null) attempt { account(s) }.getOrElse { warnings+=syncError(tr("Accountstatus"),it as Exception); old.account } else null
        var guide=s.epg.ifBlank { x?.epg() ?: old.guideUrl }
        current=current.copy(account=a,guideUrl=guide)
        val path=validateUrl(s.url,s.allowHttp).path.orEmpty().lowercase()
        val direct=s.kind==SourceKind.DIRECT || (s.kind==SourceKind.AUTO && x==null && path.substringAfterLast('.') in setOf("ts","mp4","mkv","mpd","aac","mp3"))
        suspend fun publish(stage: String) {
            current=current.copy(warning=(warnings+tr("Synchronisatie: {0}",stage)).joinToString(" · "))
            checkpoint(current,stage)
        }
        if(direct) {
            current=current.copy(items=listOf(Media(stableId(s.id,s.url),s.id,s.name,if(path.substringAfterLast('.') in setOf("mp4","mkv")) MediaKind.MOVIE else MediaKind.TV,s.url,hls=path.endsWith(".m3u8"))))
        } else if(x!=null && s.kind!=SourceKind.M3U) {
            var successes=0
            for(kind in listOf(MediaKind.TV,MediaKind.MOVIE,MediaKind.SERIES)) {
                val label=when(kind) { MediaKind.TV -> "TV"; MediaKind.MOVIE -> tr("Films"); else -> tr("Series") }
                publish(label)
                val result=attempt { catalog(x,s,kind,if(a?.formats?.contains("ts")==false && a.formats.contains("m3u8")) "m3u8" else "ts") }
                if(result.isSuccess) {
                    current=current.copy(items=mergeCategory(current.items,kind,result.getOrThrow()))
                    successes++
                    publish(tr("{0} opgeslagen",label))
                } else {
                    warnings+=syncError(label,result.exceptionOrNull() as Exception)
                    publish(tr("{0} niet bijgewerkt",label))
                }
            }
            if(successes==0 && path.endsWith("get.php")) {
                publish("M3U-fallback")
                val result=attempt { playlist(s) }
                if(result.isSuccess) {
                    val parsed=result.getOrThrow()
                    if(s.epg.isBlank()) guide=parsed.epgUrl ?: guide
                    current=current.copy(items=parsed.media,guideUrl=guide)
                } else warnings+=syncError("M3U-fallback",result.exceptionOrNull() as Exception)
            }
        } else {
            publish("M3U")
            val result=attempt { playlist(s) }
            if(result.isSuccess) {
                val parsed=result.getOrThrow()
                if(s.epg.isBlank()) guide=parsed.epgUrl ?: guide
                current=current.copy(items=parsed.media,guideUrl=guide)
            } else warnings+=syncError("M3U",result.exceptionOrNull() as Exception)
        }
        if(current.items.isEmpty() && warnings.isEmpty()) warnings+=tr("Provider retourneert een lege catalogus")
        current=current.copy(warning=warnings.joinToString(" · ").ifBlank{null},synced=System.currentTimeMillis())
        checkpoint(current,tr("Catalogus gereed"))
        return current
    }
    fun syncEpg(s: Source,old: Snapshot): Snapshot {
        val guide=s.epg.ifBlank { old.guideUrl.ifBlank { xtream(s)?.epg().orEmpty() } }
        if(guide.isBlank()) return old.copy(warning=tr("Geen EPG-URL beschikbaar"))
        val ids=old.items.asSequence().filter{it.kind==MediaKind.TV}.map{it.epgId}.filter{it.isNotBlank()}.toHashSet()
        if(ids.isEmpty()) return old.copy(warning=tr("Synchroniseer eerst TV-zenders met EPG-ID's"))
        return attempt { readResponse(guide,s,128L*1024*1024) { xmltv(it,ids) } }.fold(
            onSuccess={old.copy(programmes=it,guideUrl=guide,warning=if(it.isEmpty()) tr("Geen overeenkomende EPG-programma's gevonden") else null)},
            onFailure={old.copy(warning=syncError("EPG",it as Exception)+tr("; vorige gids behouden"))}
        )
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
            Media(stableId(s.id,"episode",id),s.id,j.str("title").ifBlank { tr("Aflevering {0}",j.str("episode_num")) },MediaKind.EPISODE,url,series.group,seriesId=series.id,season=j.str("season").toIntOrNull() ?: season.toIntOrNull() ?: 0,episode=j.str("episode_num").toIntOrNull() ?: 0)
        } }.sortedWith(compareBy({it.season},{it.episode},{it.title})).toList()
    }
    fun xmltv(raw: InputStream, channelIds: Set<String>, emit:((Programme)->Unit)?=null): List<Programme> {
        val stream=raw.buffered()
        stream.mark(2)
        val first=stream.read(); val second=stream.read(); stream.reset()
        val input=if(first==0x1f && second==0x8b) GZIPInputStream(stream) else stream
        val bounded = object: java.io.FilterInputStream(input) {
            var total = 0L
            override fun read(): Int { val n = super.read(); if(n >= 0) total++; require(total <= 128L*1024*1024); return n }
            override fun read(b: ByteArray, off: Int, len: Int): Int { val n = super.read(b,off,len); if(n > 0) total+=n; require(total <= 128L*1024*1024); return n }
        }
        fun timestamp(raw: String?): Long? = runCatching { val v = raw.orEmpty().trim(); val normalized = if(v.length == 14) "$v +0000" else v; OffsetDateTime.parse(normalized,DateTimeFormatter.ofPattern("yyyyMMddHHmmss xx")).toInstant().toEpochMilli() }.getOrNull()
        val now = System.currentTimeMillis(); val from = now-24*3600000L; val until = now+7*24*3600000L
        val out = mutableListOf<Programme>(); var count=0
        bounded.use { b ->
            val p = Xml.newPullParser(); p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false); check(!p.getFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL)); p.setInput(b,null)
            var rootSeen=false
            var channel = ""; var start: Long? = null; var end: Long? = null; var title = ""; var desc = ""; var inside = false; var level=0; var details=ProgrammeDetails()
            // Optional parts may hold markup of their own; that must never stop the import of a guide.
            fun words(limit:Int):String{val depth=p.depth;val out=StringBuilder();while(!(p.next()==XmlPullParser.END_TAG && p.depth==depth)){if(p.eventType==XmlPullParser.END_DOCUMENT)break;if(p.eventType==XmlPullParser.TEXT && out.length<limit)out.append(p.text)};return out.toString().trim().take(limit)}
            fun mine()=inside && channel in channelIds && p.depth==level+1
            while(p.eventType != XmlPullParser.END_DOCUMENT) {
                when(p.eventType) {
                    XmlPullParser.DOCDECL -> {
                        // XMLTV commonly declares an external DTD. Do not resolve or process it.
                        // Reject all internal subsets/entity declarations and non-tv declarations.
                        val declaration=p.text.orEmpty().trim()
                        val inert=Regex("""tv(?:\s+SYSTEM\s+(?:"[^"<>\[\]]*"|'[^'<>\[\]]*'))?""")
                        if(!inert.matches(declaration)) throw GuideImportException(tr("Onveilige XML-documenttypedeclaratie"))
                    }
                    XmlPullParser.START_TAG -> when(p.name) {
                        "tv" -> if(p.depth==1) rootSeen=true
                        "programme" -> { inside=true; channel=p.getAttributeValue(null,"channel").orEmpty(); start=timestamp(p.getAttributeValue(null,"start")); end=timestamp(p.getAttributeValue(null,"stop")); title=""; desc=""; level=p.depth; details=ProgrammeDetails() }
                        "title" -> if(inside) { val value=p.nextText(); if(title.isEmpty()) title=value }
                        "desc" -> if(inside) { val value=p.nextText(); if(desc.isEmpty() && channel in channelIds) desc=value.take(2048) }
                        "sub-title" -> if(mine() && details.subTitle.isEmpty()) details=details.copy(subTitle=words(300))
                        "episode-num" -> if(mine() && details.episodes.size<4) { val system=p.getAttributeValue(null,"system").orEmpty().take(40); val value=words(80); if(value.isNotEmpty()) details=details.copy(episodes=details.episodes+GuideNumber(system,value)) }
                        "category" -> if(mine() && details.categories.size<6) { val value=words(80); if(value.isNotEmpty() && value !in details.categories) details=details.copy(categories=details.categories+value) }
                        "date" -> if(mine()) details=details.copy(date=words(20))
                        "icon" -> if(mine() && details.icon.isEmpty()) details=details.copy(icon=p.getAttributeValue(null,"src").orEmpty().trim().take(2048))
                    }
                    XmlPullParser.END_TAG -> if(p.name == "programme") { val a=start; val z=end; if(a != null && z != null && z>a && z>from && a<until && title.isNotBlank() && channel in channelIds) { require(count++<200000) { tr("EPG te groot") }; val programme=Programme(channel,title.take(1024),a,z,desc,details.copy(description=desc)); if(emit==null) out+=programme else emit(programme) }; inside=false }
                }
                p.nextToken()
            }
            if(!rootSeen) throw GuideImportException(tr("Response is geen XMLTV-programmagids"))
        }
        return out
    }
}
