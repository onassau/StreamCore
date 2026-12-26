package nl.streamcore

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Keeps the remote reachable while the TV plays and this screen is off. Ends with the session. */
class StreamToService:Service(){
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
    private var latest=0
    private val locks=ArrayList<()->Unit>()
    /** With the screen off, following and passing on a stream must not fall asleep. Bounded, and gone with the session. */
    @Suppress("DEPRECATION") private fun stayAwake(){
        runCatching{getSystemService(android.os.PowerManager::class.java).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK,"StreamCore:stream-to").apply{setReferenceCounted(false);acquire(8L*60*60*1000)}.let{l->locks+={if(l.isHeld)l.release()}}}
        runCatching{applicationContext.getSystemService(android.net.wifi.WifiManager::class.java).createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF,"StreamCore:stream-to").apply{setReferenceCounted(false);acquire()}.let{l->locks+={if(l.isHeld)l.release()}}}
    }
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onCreate(){
        super.onCreate()
        stayAwake()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL,tr("Streamen naar TV"),NotificationManager.IMPORTANCE_LOW))
        scope.launch{
            StreamTo.session.map{it?.let{s->listOf(s.item.title,s.device.name,s.stage,s.playing)}}.distinctUntilChanged().collect{
                val s=StreamTo.session.value
                if(s==null){stopForeground(STOP_FOREGROUND_REMOVE);stopSelf(latest)}
                else getSystemService(NotificationManager::class.java).notify(NUMBER,notification(s))
            }
        }
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
        // Every start has to be answered, also when a former session is just ending.
        latest=startId
        startForeground(NUMBER,notification(StreamTo.session.value),ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        when(intent?.action){TOGGLE->StreamTo.toggle();STOP->StreamTo.stop()}
        if(StreamTo.session.value==null){stopForeground(STOP_FOREGROUND_REMOVE);stopSelf(startId)}
        return START_NOT_STICKY
    }
    override fun onDestroy(){locks.forEach{runCatching(it)};scope.cancel();super.onDestroy()}
    private fun action(name:String,label:String)=Notification.Action.Builder(null,label,PendingIntent.getService(this,name.hashCode(),Intent(this,StreamToService::class.java).setAction(name),PendingIntent.FLAG_IMMUTABLE)).build()
    private fun notification(s:StreamToSession?):Notification=Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_media_play)
        .setContentTitle(s?.item?.title ?: "StreamCore").setContentText(s?.let{if(it.stage==StreamToStage.ACTIVE)tr("Speelt op {0}",it.device.name) else tr("Verbinden met {0}",it.device.name)} ?: tr("Streamen naar TV"))
        .setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
        .setContentIntent(PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE))
        .apply{if(s?.stage==StreamToStage.ACTIVE)addAction(action(TOGGLE,if(s.playing)tr("Pauze") else tr("Afspelen")));addAction(action(STOP,tr("Stoppen")))}.build()
    companion object{
        private const val CHANNEL="stream-to";private const val NUMBER=0x54000001
        private const val TOGGLE="nl.streamcore.streamto.TOGGLE";private const val STOP="nl.streamcore.streamto.STOP"
        fun start(context:Context){context.startForegroundService(Intent(context,StreamToService::class.java))}
    }
}
