package nl.streamcore

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID

enum class SourceKind { AUTO, XTREAM, M3U, DIRECT }
enum class MediaKind { MOVIE, SERIES, TV, EPISODE }
data class Source(val id: String = UUID.randomUUID().toString(), val name: String, val url: String, val kind: SourceKind = SourceKind.AUTO, val user: String = "", val password: String = "", val epg: String = "", val allowHttp: Boolean = false, val enabled: Boolean = true)
data class Account(val status: String, val active: Int?, val maximum: Int?, val expiry: Long?, val checked: Long = System.currentTimeMillis(), val formats: List<String> = emptyList())
data class Media(val id: String, val source: String, val title: String, val kind: MediaKind, val url: String = "", val group: String = "", val epgId: String = "", val logo: String = "", val seriesId: String = "", val description: String = "", val season: Int = 0, val episode: Int = 0, val hls: Boolean = false, val providerOrder:Long?=null, val providerAdded:Long?=null, val releaseDate:Long?=null, val firstSeen:Long?=null, val artworkAlternatives:List<String> = emptyList(),val providerYear:Int?=null,val presentationKey:String?=null,val variantCount:Int=1,val variantLanguages:List<String> = emptyList(),val physicalLibraryActions:Boolean=false)
/** Everything besides the times that a guide may send; a source can leave out each of these. */
data class ProgrammeDetails(val description:String="",val subTitle:String="",val episodes:List<GuideNumber> = emptyList(),val icon:String="",val categories:List<String> = emptyList(),val date:String="")
/** The number as the guide wrote it, with the name of its notation, such as xmltv_ns or onscreen. */
data class GuideNumber(val system:String,val value:String)
data class Programme(val channel: String, val title: String, val start: Long, val end: Long, val description: String = "", val details: ProgrammeDetails = ProgrammeDetails(description))
data class Snapshot(val items: List<Media> = emptyList(), val programmes: List<Programme> = emptyList(), val account: Account? = null, val synced: Long = 0, val warning: String? = null, val guideUrl: String = "")
data class Xtream(val base: String, val user: String, val password: String) {
    fun api(action: String = "", extra: Map<String,String> = emptyMap()): String = base + "/player_api.php?" + (mapOf("username" to user, "password" to password) + (if(action.isNotEmpty()) mapOf("action" to action) else emptyMap()) + extra).entries.joinToString("&") { enc(it.key) + "=" + enc(it.value) }
    fun epg(): String = "$base/xmltv.php?username=${enc(user)}&password=${enc(password)}"
    fun stream(type: String, id: String, ext: String): String = "$base/$type/${encPath(user)}/${encPath(password)}/${encPath(id)}.${ext.takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) } ?: "ts"}"
    fun accountKey(): String = stableId(base.lowercase(), user, password)
}
fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
fun encPath(s: String) = enc(s).replace("+", "%20")
fun stableId(vararg values: String): String = MessageDigest.getInstance("SHA-256").digest(values.joinToString("\u0000").toByteArray()).let { bytes ->
    val hex = "0123456789abcdef"
    buildString(bytes.size*2) { for(b in bytes) { val n=b.toInt() and 255; append(hex[n ushr 4]); append(hex[n and 15]) } }
}
fun query(url: URI): Map<String,String> = url.rawQuery.orEmpty().split('&').filter { '=' in it }.associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
fun validateUrl(raw: String, allowHttp: Boolean): URI {
    val uri = URI(raw.trim())
    require(uri.host != null && uri.userInfo == null && uri.fragment == null && (uri.scheme.equals("https", true) || allowHttp && uri.scheme.equals("http",true))) { tr("URL ongeldig of HTTP niet toegestaan") }
    return uri
}
fun xtream(source: Source): Xtream? {
    if(source.kind == SourceKind.DIRECT) return null
    val uri = validateUrl(source.url, source.allowHttp)
    val q = query(uri)
    val path = uri.path.orEmpty().trimEnd('/')
    val endpoint = path.substringAfterLast('/') in setOf("get.php", "player_api.php", "xmltv.php")
    val u = source.user.ifBlank { if(endpoint) q["username"].orEmpty() else "" }
    val p = source.password.ifBlank { if(endpoint) q["password"].orEmpty() else "" }
    if(u.isBlank() || p.isBlank()) return null
    if(source.kind != SourceKind.XTREAM && !endpoint && source.user.isBlank()) return null
    val basePath = if(endpoint) uri.rawPath.substringBeforeLast('/') else uri.rawPath.orEmpty().trimEnd('/')
    return Xtream("${uri.scheme}://${uri.rawAuthority}$basePath", u, p)
}
fun expiryMillis(raw: String?): Long? = raw?.toLongOrNull()?.takeIf { it > 0 }?.let { runCatching { Math.multiplyExact(it,1000L) }.getOrNull() }
fun displayExpiry(value: Long?): String = value?.let { Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy")) } ?: tr("Onbekend")

fun mergeCategory(old: List<Media>, kind: MediaKind, imported: List<Media>): List<Media> =
    (old.filterNot { it.kind==kind || kind==MediaKind.SERIES && it.kind==MediaKind.EPISODE } + imported).distinctBy { it.id }

class GuideImportException(val safeReason:String):Exception()

fun syncError(stage: String,e: Exception): String = "$stage: ${when(e) {
    is GuideImportException -> e.safeReason
    is java.net.SocketTimeoutException -> tr("time-out")
    is java.net.UnknownHostException -> tr("server niet gevonden")
    is java.io.IOException -> tr("netwerk- of opslagfout")
    is IllegalArgumentException -> tr("ongeldige response of limiet bereikt")
    else -> tr("onverwachte fout ({0})",e.javaClass.simpleName.take(60))
}}"

/** Parse explicit Xtream playlist/API links without interpreting arbitrary URL tokens. */
fun parseXtreamLink(raw: String): Xtream? = try {
    val uri = validateUrl(raw.trim(), true)
    val path = uri.path.orEmpty().trimEnd('/')
    if(path.substringAfterLast('/') !in setOf("get.php","player_api.php","xmltv.php")) null
    else {
        val pairs=uri.rawQuery.orEmpty().split('&').filter{'=' in it}.map {
            URLDecoder.decode(it.substringBefore('='),"UTF-8") to URLDecoder.decode(it.substringAfter('='),"UTF-8")
        }
        val users=pairs.filter{it.first=="username"}
        val passwords=pairs.filter{it.first=="password"}
        if(users.size!=1 || passwords.size!=1 || users.single().second.isBlank() || passwords.single().second.isBlank()) null
        else Xtream(uri.scheme+"://"+uri.rawAuthority+uri.rawPath.substringBeforeLast('/'),users.single().second,passwords.single().second)
    }
} catch(e: Exception) { null }
