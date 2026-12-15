package nl.streamcore

/** Provider numbers win. Zero in legacy metadata also means missing, so only explicit
 * season-zero labels are treated as specials. Never guess a season from a bare year. */
data class EpisodeNumber(val season:Int?,val episode:Int?)
private val episodePatterns=listOf(
    Regex("(?i)(?<![\\p{L}\\p{N}])S\\s*(\\d{1,3})[\\s._-]*E(?:P)?\\s*(\\d{1,4})(?!\\d)"),
    Regex("(?i)(?<![\\p{L}\\p{N}])(\\d{1,3})\\s*x\\s*(\\d{1,4})(?!\\d)"),
    Regex("(?i)\\b(?:season|seizoen)\\s*(\\d{1,3})[\\s:._-]*(?:episode|aflevering|ep)\\s*(\\d{1,4})(?!\\d)")
)
private val seasonPattern=Regex("(?i)(?<![\\p{L}\\p{N}])(?:season|seizoen|S)\\s*(\\d{1,3})(?![\\p{L}\\p{N}])")
private val episodePattern=Regex("(?i)\\b(?:episode|aflevering|ep)\\s*(\\d{1,4})(?!\\d)")
fun episodeNumber(media:Media):EpisodeNumber {
    val parsed=episodePatterns.firstNotNullOfOrNull{it.find(media.title)}
    val parsedSeason=parsed?.groupValues?.get(1)?.toIntOrNull() ?: seasonPattern.find(media.title)?.groupValues?.get(1)?.toIntOrNull()
    val parsedEpisode=parsed?.groupValues?.get(2)?.toIntOrNull() ?: episodePattern.find(media.title)?.groupValues?.get(1)?.toIntOrNull()
    return EpisodeNumber(media.season.takeIf{it>0} ?: parsedSeason,media.episode.takeIf{it>0} ?: parsedEpisode)
}
fun orderedEpisodes(episodes:List<Media>):List<Media> =
    episodes.distinctBy{it.source to it.id}.map{it to episodeNumber(it)}
        .sortedWith(compareBy<Pair<Media,EpisodeNumber>>{it.second.season ?: Int.MAX_VALUE}
            .thenBy{it.second.episode ?: Int.MAX_VALUE}.thenBy{it.first.title}.thenBy{it.first.id})
        .map{it.first}
data class SeasonSection(val number:Int?,val episodes:List<Media>){
    val key:String get()=number?.toString() ?: "unknown"
    val label:String get()=when(number){null->"Onbekend seizoen";0->"Specials";else->"Seizoen "+number}
}
fun seasonSections(episodes:List<Media>):List<SeasonSection> =
    orderedEpisodes(episodes).groupBy{episodeNumber(it).season}.map{(number,items)->SeasonSection(number,items)}
