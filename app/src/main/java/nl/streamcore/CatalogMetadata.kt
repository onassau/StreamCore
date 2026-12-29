package nl.streamcore

import java.time.LocalDate
import java.time.ZoneOffset

/** Xtream's explicit added field is in epoch seconds. Series have last_modified instead: the date of their newest episode. Do not derive dates from IDs or titles. */
fun providerAddedMillis(value:String?):Long? =
    value?.trim()?.toLongOrNull()?.takeIf{it in 1L..7258118400L}?.let{it*1000L}

/** Only an explicit complete ISO date is accepted, not a title year or last-modified timestamp. */
fun providerReleaseMillis(value:String?):Long? {
    val date=runCatching{LocalDate.parse(value?.trim().orEmpty())}.getOrNull() ?: return null
    if(date.year !in 1800..2200)return null
    return date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}
