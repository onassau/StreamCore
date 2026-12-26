package nl.streamcore

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource

/** Skips the first start, for tests that begin in the app itself. */
class ReadyApp:ExternalResource(){
    override fun before(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        InstrumentationRegistry.getInstrumentation().runOnMainSync{FirstRun.move(context,FirstRunStage.DONE)}
    }
}
