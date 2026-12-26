package nl.streamcore

import java.net.URI

data class Playlist(val media: List<Media>, val epgUrl: String? = null, val isHls: Boolean = false)
object M3u {
    private val attr = Regex("([\\w-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s,]+))")
    private fun attributes(s: String) = attr.findAll(s).associate { it.groupValues[1].lowercase() to it.groupValues.drop(2).firstOrNull { v -> v.isNotEmpty() }.orEmpty() }
    private fun commaOutsideQuotes(s: String): Int { var quote: Char? = null; s.forEachIndexed { i,c -> if(c == '"' || c == '\'') { if(quote == c) quote = null else if(quote == null) quote = c } else if(c == ',' && quote == null) return i }; return -1 }
    fun parse(text: String, source: Source): Playlist = parseLines(text.lineSequence(),source)
    fun parseLines(input: Sequence<String>,source: Source): Playlist {
        val items=ArrayList<Media>()
        val result=stream(input,source) { items.add(it) }
        return if(result.isHls) result else result.copy(media=items.distinctBy{it.id})
    }
    fun stream(input: Sequence<String>,source: Source,emit:(Media)->Unit): Playlist {
        val lines=input.mapIndexed { i,line -> if(i==0) line.trimStart('\uFEFF').trim() else line.trim() }
        var count=0; var header = false; var hls = false; var pending = false; var info = emptyMap<String,String>(); var title = ""; var guide: String? = null; var extGroup = ""
        val base = validateUrl(source.url, source.allowHttp)
        for(line in lines) {
            when {
                line.startsWith("#EXTM3U", true) -> { header = true; val a = attributes(line); guide = (a["x-tvg-url"] ?: a["url-tvg"] ?: a["tvg-url"])?.substringBefore(',')?.let { runCatching { base.resolve(it).toString() }.getOrNull() } }
                line.startsWith("#EXT-X-", true) -> hls = true
                line.startsWith("#EXTINF:",true) -> { pending = true; val comma = commaOutsideQuotes(line); info = attributes(if(comma >= 0) line.substring(0,comma) else line); title = if(comma >= 0) line.substring(comma+1).trim() else ""; extGroup = "" }
                line.startsWith("#EXTGRP:",true) -> extGroup = line.substringAfter(':').trim()
                line.isBlank() || line.startsWith('#') -> Unit
                pending -> {
                    val resolved = runCatching { validateUrl(base.resolve(line).toString(),source.allowHttp) }.getOrNull()
                    if(resolved != null) {
                        val group = info["group-title"].orEmpty().ifBlank { extGroup }
                        val name = title.ifBlank { info["tvg-name"].orEmpty() }.ifBlank { tr("Stream {0}",count+1) }
                        val path = resolved.path.orEmpty().lowercase()
                        val groupLower = group.lowercase()
                        val kind = when { "/series/" in path || Regex("(?i)\\bS\\d{1,2}E\\d{1,3}\\b").containsMatchIn(name) || Regex("\\b(series|shows|tv series)\\b").containsMatchIn(groupLower) -> MediaKind.EPISODE; "/movie/" in path || path.substringAfterLast('.') in setOf("mp4","mkv","avi","mov") || Regex("\\b(movies|films|vod)\\b").containsMatchIn(groupLower) -> MediaKind.MOVIE; else -> MediaKind.TV }
                        val match = Regex("(?i)\\bS(\\d{1,2})E(\\d{1,3})\\b").find(name)
                        val seriesTitle = match?.let { name.substring(0,it.range.first).trim(' ','-','.') }?.ifBlank { name } ?: name
                        val seriesId = if(kind == MediaKind.EPISODE) stableId(source.id,"series",seriesTitle.lowercase()) else ""
                        if(!hls) { require(count<200000); count++; val item=Media(stableId(source.id,resolved.toString(),name),source.id,name,kind,resolved.toString(),group,info["tvg-id"].orEmpty(),info["tvg-logo"].orEmpty(),seriesId,season=match?.groupValues?.get(1)?.toIntOrNull() ?: 0,episode=match?.groupValues?.get(2)?.toIntOrNull() ?: 0,hls=path.endsWith(".m3u8")); emit(item); if(kind==MediaKind.EPISODE) emit(Media(seriesId,source.id,seriesTitle,MediaKind.SERIES,group=group,logo=item.logo)) }
                    }
                    pending = false; info = emptyMap(); extGroup = ""
                }
            }
        }
        require(header || count>0) { tr("Geen geldige M3U-playlist") }
        if(hls) return Playlist(listOf(Media(stableId(source.id,source.url),source.id,source.name,MediaKind.TV,source.url,hls=true)),isHls=true)
        return Playlist(emptyList(),guide)
    }
}
