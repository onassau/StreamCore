package nl.streamcore

import java.util.Locale

internal fun frameOutputRate(previous:Int,current:Int,elapsedMs:Long):Double? =
    if(previous<0 || current<previous || elapsedMs<1000L) null
    else (current.toLong()-previous.toLong())*1000.0/elapsedMs

internal fun transferRate(bytes:Long,elapsedMs:Long):Double? =
    if(bytes<=0L || elapsedMs<=0L) null else bytes.toDouble()*8000.0/elapsedMs

internal fun formatFps(value:Double):String =
    String.format(Locale.forLanguageTag("nl"),"%.1f fps",value)

internal fun formatBitrate(value:Double?):String {
    if(value==null || !value.isFinite() || value<=0.0)return "Niet gemeld"
    return if(value>=1_000_000.0) String.format(Locale.forLanguageTag("nl"),"%.2f Mbit/s",value/1_000_000.0)
    else String.format(Locale.forLanguageTag("nl"),"%.0f kbit/s",value/1000.0)
}
