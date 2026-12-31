package nl.streamcore

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StoreDeviceTest{
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    /** Every screen and task has a [Store] of its own. One that reads must not undo what another one is writing. */
    @Test fun aChangeOfTheSourcesStaysWhileOthersRead(){
        val store=Store(context);val before=store.sources()
        val source=Source("store-test","Test","https://example.test/list.m3u",SourceKind.M3U)
        val done=AtomicBoolean();val wrong=AtomicReference<Throwable>()
        store.saveSources(listOf(source))
        val readers=List(3){thread{val own=Store(context);try{while(!done.get())assertEquals("The list is never gone",1,own.sources().size)}catch(e:Throwable){wrong.set(e)}}}
        try{
            for(i in 0 until 150){
                val next=listOf(source.copy(enabled=i%2==0));store.saveSources(next)
                assertEquals("Change $i",next,Store(context).sources())
            }
        }finally{done.set(true);readers.forEach{it.join()};store.saveSources(before)}
        wrong.get()?.let{throw it}
    }
}
