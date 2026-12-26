package nl.streamcore

import android.content.Context
import android.os.SystemClock
import java.util.Locale

/** Opt-in aggregate timings. No provider data, URL, title, credential or remote logging. */
internal object ImportDiagnostics {
    private fun prefs(context:Context)=context.applicationContext.getSharedPreferences("import-diagnostics",Context.MODE_PRIVATE)
    fun enabled(context:Context)=prefs(context).getBoolean("enabled",false)
    fun setEnabled(context:Context,value:Boolean){
        prefs(context).edit().putBoolean("enabled",value).apply()
    }
    fun last(context:Context):String{
        val p=prefs(context)
        val report=p.getString("last",tr("Nog geen gemeten synchronisatie.")).orEmpty()
        val prune=p.getLong("pruneMs",-1)
        return report+if(prune>=0)tr("\nLaatste PMII-opschoning (losse meting): {0} ms",prune) else ""
    }
    fun prune(context:Context,elapsed:Long){
        if(enabled(context))prefs(context).edit().putLong("pruneMs",elapsed.coerceAtLeast(0)).apply()
    }
    fun clear(context:Context){prefs(context).edit().remove("last").remove("pruneMs").apply()}
    fun save(context:Context,report:String){
        if(enabled(context)){
            val db=context.getDatabasePath("streamcore-catalog.db")
            val wal=java.io.File(db.path+"-wal")
            val sizes=tr("\nCatalogusbestand: ")+db.length()+" bytes\nWAL: "+wal.length()+" bytes"
            prefs(context).edit().putString("last",report+sizes).apply()
        }
    }
}
class ImportMetrics {
    private val start=SystemClock.elapsedRealtimeNanos()
    private val stages=linkedMapOf<String,Long>()
    private val rows=linkedMapOf<String,Int>()
    private val movieIntegrity=linkedMapOf<String,Int>()
    @Synchronized fun add(stage:String,nanos:Long){stages[stage]=(stages[stage] ?: 0L)+nanos.coerceAtLeast(0L)}
    @Synchronized fun committed(kind:String,count:Int){rows[kind]=count}
    @Synchronized internal fun movieIntegrity(result:MovieImportIntegrity){
        fun add(label:String,n:Int){movieIntegrity[label]=(movieIntegrity[label] ?: 0)+n}
        add(tr("Bestaande URL-aliases (zelfde groep)"),result.existingAliases)
        add(tr("Geweigerde nieuwe URL-aliases (zelfde groep)"),result.incomingAliases)
        add(tr("Overgeslagen bekende film-ID's"),result.repeatedIds)
        add(tr("Films met dezelfde naam/groep, andere URL (kandidaat)"),result.differentEndpoints)
        add(tr("Film-URL niet vergelijkbaar"),result.unknownEndpoints)
    }
    inline fun <T> time(stage:String,block:()->T):T{
        val t=SystemClock.elapsedRealtimeNanos()
        try{return block()}finally{add(stage,SystemClock.elapsedRealtimeNanos()-t)}
    }
    @Synchronized fun report(outcome:String):String=buildString{
        val elapsed=(SystemClock.elapsedRealtimeNanos()-start)/1_000_000L
        append(tr("Resultaat: ")).append(outcome).append(tr("\nWorker-tijd: ")).append(elapsed).append(" ms\n")
        val media=rows.filterKeys{it!="EPG"}.values.sum()
        append(tr("Geactiveerde media: ")).append(media).append("\n")
        if(elapsed>0)append(tr("Media/s (hele worker): ")).append(String.format(Locale.ROOT,"%.1f",media*1000.0/elapsed)).append("\n")
        rows.forEach{(kind,count)->append(kind).append(": ").append(count).append("\n")}
        movieIntegrity.forEach{(label,count)->append(label).append(": ").append(count).append("\n")}
        stages.forEach{(stage,nanos)->append(stage).append(": ").append(nanos/1_000_000L).append(" ms\n")}
        append(tr("Fasetijden kunnen overlappen; providerfase omvat wachttijd door backpressure."))
    }
}
internal inline fun <T> ImportMetrics?.measure(stage:String,block:()->T):T =
    if(this==null)block() else time(stage,block)

/** Exact SQL counts are sampled, never approximated by received rows. */
internal class ImportProgressCadence(private val batches:Int=8,private val intervalMs:Long=750L){
    private var since=0
    private var last:Long?=null
    fun due(now:Long,force:Boolean=false):Boolean{
        since++
        if(force || last==null || since>=batches || now-(last ?: now)>=intervalMs){
            since=0;last=now;return true
        }
        return false
    }
}
