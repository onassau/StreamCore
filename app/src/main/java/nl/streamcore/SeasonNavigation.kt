package nl.streamcore

/** Provider numbers win. Zero in legacy metadata also means missing, so only explicit
 * season-zero labels are treated as specials. Never guess a season from a bare year. */
data class EpisodeNumber(val season:Int?,val episode:Int?)
// Word labels are matched with Unicode case folding and explicit boundaries.
// Avoid ambiguous short aliases such as T or F outside a full numbered pair.
private const val SEASON_WORD="(?:season|seizoen|staffel|saison|temporada|stagione|temporata|sezon|sesong|säsong|sasong|sæson|saeson|kausi|sezóna|sezona|sezón|sezonă|сезон|сезона|сезонът|σεζόν|σεζον|sezonu|sezonas|hooaeg|الموسم|موسم|فصل)"
private const val EPISODE_WORD="(?:episode|aflevering|folge|épisode|episodio|episódio|puntata|odcinek|odc|avsnitt|afsnit|jakso|epizoda|epizóda|epizód|epizod|episod|epizodă|capítulo|capitulo|kapitel|bölüm|bolum|серия|серія|эпизод|епізод|епизод|επεισόδιο|επεισοδιο|الحلقة|حلقة|قسمت|ep)"
private const val START="(?<![\\p{L}\\p{N}])"
private const val END="(?![\\p{L}\\p{N}])"
private const val SEP="[\\s\\p{Z}._:–—-]*"
private val episodePatterns=listOf(
    Regex("(?iu)"+START+"(\\d{1,3})\\.?"+SEP+SEASON_WORD+SEP+"(\\d{1,4})\\.?"+SEP+EPISODE_WORD+END),
    Regex("(?iu)"+START+"(\\d{1,3})\\.?"+SEP+SEASON_WORD+SEP+EPISODE_WORD+SEP+"(\\d{1,4})(?!\\d)"),
    Regex("(?iu)"+START+"S"+SEP+"(\\d{1,3})"+SEP+"E(?:P)?"+SEP+"(\\d{1,4})(?!\\d)"),
    Regex("(?iu)"+START+"(\\d{1,3})\\s*x\\s*(\\d{1,4})(?!\\d)"),
    Regex("(?iu)"+START+SEASON_WORD+SEP+"(\\d{1,3})"+SEP+EPISODE_WORD+SEP+"(\\d{1,4})(?!\\d)"),
    Regex("(?iu)"+START+"(?:T"+SEP+"(\\d{1,3})"+SEP+"(?:E|EP|C)"+SEP+"(\\d{1,4}))(?!\\d)"),
    Regex("第\\s*(\\d{1,3})\\s*[季期]\\s*第\\s*(\\d{1,4})\\s*[集話话回]"),
    Regex("시즌\\s*(\\d{1,3})"+SEP+"(\\d{1,4})\\s*[화회]")
)
private val seasonPatterns=listOf(
    Regex("(?iu)"+START+"(?:"+SEASON_WORD+"|S)"+SEP+"(\\d{1,3})"+END),
    Regex("(?iu)"+START+"(\\d{1,3})\\.?"+SEP+SEASON_WORD+END),
    Regex("第\\s*(\\d{1,3})\\s*[季期]"),
    Regex("シーズン\\s*(\\d{1,3})(?!\\d)"),
    Regex("시즌\\s*(\\d{1,3})(?!\\d)")
)
private val singleEpisodePatterns=listOf(
    Regex("(?iu)"+START+EPISODE_WORD+SEP+"(\\d{1,4})(?!\\d)"),
    Regex("(?iu)"+START+"(\\d{1,4})\\.?"+SEP+EPISODE_WORD+END),
    Regex("第\\s*(\\d{1,4})\\s*[集話话回]"),
    Regex("(\\d{1,4})\\s*[화회]")
)
fun episodeNumber(media:Media):EpisodeNumber {
    val parsed=episodePatterns.firstNotNullOfOrNull{it.find(media.title)}
    val parsedSeason=parsed?.groupValues?.get(1)?.toIntOrNull() ?: seasonPatterns.firstNotNullOfOrNull{it.find(media.title)?.groupValues?.get(1)?.toIntOrNull()}
    val parsedEpisode=parsed?.groupValues?.get(2)?.toIntOrNull() ?: singleEpisodePatterns.firstNotNullOfOrNull{it.find(media.title)?.groupValues?.get(1)?.toIntOrNull()}
    return EpisodeNumber(media.season.takeIf{it>0} ?: parsedSeason,media.episode.takeIf{it>0} ?: parsedEpisode)
}
fun orderedEpisodes(episodes:List<Media>):List<Media> =
    episodes.distinctBy{it.source to it.id}.map{it to episodeNumber(it)}
        .sortedWith(compareBy<Pair<Media,EpisodeNumber>>{it.second.season ?: Int.MAX_VALUE}
            .thenBy{it.second.episode ?: Int.MAX_VALUE}.thenBy{it.first.title}.thenBy{it.first.id})
        .map{it.first}
data class SeasonSection(val number:Int?,val episodes:List<Media>){
    val key:String get()=number?.toString() ?: "unknown"
    val label:String get()=when(number){null->tr("Onbekend seizoen");0->tr("Specials");else->tr("Seizoen ")+number}
}
fun seasonSections(episodes:List<Media>):List<SeasonSection> =
    orderedEpisodes(episodes).groupBy{episodeNumber(it).season}.map{(number,items)->SeasonSection(number,items)}
