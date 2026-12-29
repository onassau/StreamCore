package nl.streamcore

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** The few texts that Android keeps itself are in the language of the app, whatever the language of the device is. */
@RunWith(AndroidJUnit4::class)
class LanguageResourcesTest{
    private val app get()=InstrumentationRegistry.getInstrumentation().targetContext
    private var before="nl"
    @Before fun keep(){before=AppLanguage.code}
    @After fun back()=InstrumentationRegistry.getInstrumentation().runOnMainSync{AppLanguage.choose(app,before)}
    private fun text(base:Context,code:String):String{
        InstrumentationRegistry.getInstrumentation().runOnMainSync{AppLanguage.choose(app,code)}
        return AppLanguage.context(base).getString(R.string.knowledge_action)
    }
    private fun check(where:String,base:Context){
        assertEquals("$where, Dutch","Synchroniseren met apparaten",text(base,"nl"))
        assertEquals("$where, English","Synchronize with devices",text(base,"en"))
    }
    private fun device(language:String)=app.createConfigurationContext(Configuration(app.resources.configuration).apply{setLocale(Locale.forLanguageTag(language))})
    @Test fun theLanguageOfTheAppWinsOnAnEnglishDevice()=check("device en",device("en-US"))
    @Test fun theLanguageOfTheAppWinsOnADutchDevice()=check("device nl",device("nl-NL"))
    @Test fun theLanguageOfTheAppWinsOnThisDevice(){
        check("app",app)
        ActivityScenario.launch(MainActivity::class.java).use{s->var a:MainActivity?=null;s.onActivity{a=it};check("screen",a!!)}
    }
}
