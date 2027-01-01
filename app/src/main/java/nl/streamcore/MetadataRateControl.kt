package nl.streamcore

import android.content.Context
import android.os.SystemClock
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

/** A finite work budget excludes only explicit provider cooldown, not IPC, spacing or local processing. */
internal class MetadataWorkBudget(duration:Long,private val clock:()->Long){
    private var deadline=clock()+duration
    fun remaining()=(deadline-clock()).coerceAtLeast(0L)
    fun creditWait(duration:Long){deadline+=duration.coerceAtLeast(0L)}
}

/** Generic local request spacing, also works with legacy companions. */
internal object MetadataRateControl {
    val revision=MutableStateFlow(0)
    private val gate=Mutex()
    private var last=0L
    private var successes=0
    fun observed(context:Context,reported:Int,rateLimited:Boolean,metered:Boolean){
        if(reported in 100..10_000){MetadataPreferences(context).learnInterval(reported);return}
        if(!metered)return
        val prefs=MetadataPreferences(context)
        val current=prefs.learnedInterval()
        if(rateLimited){successes=0;prefs.learnInterval((current+maxOf(100,current/2)/100*100).coerceAtMost(10_000))}
        else if(prefs.manualInterval()==0 && ++successes>=30){successes=0;prefs.learnInterval((current-100).coerceAtLeast(MetadataPreferences.DEFAULT_INTERVAL))}
    }
    /** The caller parks its metadata turn only during provider cooldown. No lock is held during either delay. */
    suspend fun await(context:Context,choice:ExtensionChoice,trace:String?,metered:Boolean,remainingWork:()->Long,waitForQuota:suspend (Long)->Unit){
        while(true){
            val cooldown=DetailLookupGate.remaining(DetailLookupGate.rateKey(choice))
            if(cooldown>0){
                trace?.let{ProcessTrace.phase(it,tr("Rate limit · nieuwe poging over {0} s",(cooldown+999)/1000))}
                waitForQuota(cooldown)
                continue
            }
            if(remainingWork()<=0L)withTimeout(0L){Unit}
            if(!metered)return
            val remaining=gate.withLock{
                val prefs=MetadataPreferences(context)
                val interval=prefs.manualInterval().takeIf{it>0} ?: prefs.learnedInterval()
                val now=SystemClock.elapsedRealtime()
                (last+interval-now).also{if(it<=0)last=now}
            }
            if(remaining<=0)return
            trace?.let{ProcessTrace.phase(it,tr("Aanvraaglimiet · wachten"))}
            delay(minOf(remaining.coerceIn(1L,500L),remainingWork().coerceAtLeast(1L)))
        }
    }
}
@Composable internal fun MetadataRateSettings(){
    val context=LocalContext.current
    val revision by MetadataRateControl.revision.collectAsState()
    val prefs=remember(context,revision){MetadataPreferences(context)}
    val manual=prefs.manualInterval()
    val learned=prefs.learnedInterval()
    Text(tr("Metadata · aanvraaginterval"),style=MaterialTheme.typography.titleSmall)
    Row{
        Text(if(manual==0)"Auto · $learned ms" else tr("Handmatig · {0} ms",manual),Modifier.weight(1f))
        TextButton(onClick={prefs.setManualInterval(0)},enabled=manual!=0){Text(tr("Auto"))}
    }
    Slider(value=(if(manual==0)learned else manual)/100f,onValueChange={prefs.setManualInterval(it.roundToInt()*100)},valueRange=1f..100f,steps=98)
    Text(tr("Auto begint op {0} ms. De gekoppelde app kan het interval aanpassen; providerwachttijden blijven altijd gelden.",MetadataPreferences.DEFAULT_INTERVAL),style=MaterialTheme.typography.bodySmall)
}
