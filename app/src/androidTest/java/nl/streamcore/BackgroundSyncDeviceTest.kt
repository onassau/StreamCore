package nl.streamcore

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Android may refuse the notification of a synchronization that starts while StreamCore is not open. */
@RunWith(AndroidJUnit4::class)
class BackgroundSyncDeviceTest{
    private val context:Context=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val source=DemoProvider.source()
    private val store=Store(context)
    private val dao=CatalogDb.open(context).catalog()
    private lateinit var before:List<Source>
    /** Android 12 and later throw this through the future; the class itself does not exist on every test device. */
    private class NotAllowed:IllegalStateException("startForegroundService() not allowed")
    private class Refused:ListenableFuture<Void>{
        override fun get():Void=throw ExecutionException(NotAllowed())
        override fun get(timeout:Long,unit:TimeUnit):Void=get()
        override fun isDone()=true
        override fun isCancelled()=false
        override fun cancel(interrupt:Boolean)=false
        override fun addListener(listener:Runnable,executor:Executor)=executor.execute(listener)
    }
    @Before fun prepare(){before=store.sources();store.saveSources(before.filterNot(DemoProvider::matches)+source)}
    @After fun clean()=runBlocking{store.saveSources(before);if(before.none(DemoProvider::matches))CatalogEngine(context).clear(source.id)}
    private fun run(attempt:Int)=runBlocking{
        TestListenableWorkerBuilder<CatalogWorker>(context,workDataOf("source" to source.id,"selection" to SyncSelection.CATALOG),runAttemptCount=attempt)
            .setForegroundUpdater(ForegroundUpdater{_,_,_->Refused()}).build().doWork()
    }
    private fun failure()=runBlocking{dao.observeProgress().first().firstOrNull{it.source==source.id && it.kind=="IMPORT"}}
    private fun films()=runBlocking{dao.counts().first().firstOrNull{it.source==source.id && it.kind=="MOVIE"}?.count ?: 0}

    @Test fun aRefusedNotificationDoesNotStopTheImportAndAnOldFailureGoes(){
        runBlocking{dao.progress(ImportProgress(source.id,"IMPORT",0,"failed","Import: ForegroundServiceStartNotAllowedException"))}
        assertEquals(ListenableWorker.Result.success(),run(0))
        assertTrue(films()>0)
        assertNull("The message of an earlier run stayed for ever",failure())
        // Android ended it again and again: stop, say so in words, and leave the catalog as it was.
        val kept=films()
        assertEquals(ListenableWorker.Result.failure(),run(SHORT_RUNS))
        assertEquals(kept,films())
        assertFalse(failure()!!.message.contains("Exception"))
    }
}
