package nl.streamcore

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProcessDockUiTest{
    @get:Rule val compose=createComposeRule()
    private val context get()=ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun presentation(actions:List<QueueAction> = emptyList(),selected:Set<String> = emptySet(),level:Int=5)=ProcessPresentation(level,actions,selected,1f/3f,.5f)
    private fun bounds(tag:String)=compose.onNodeWithTag(tag,useUnmergedTree=true).fetchSemanticsNode().boundsInRoot

    @Test fun fullScreenDockReservesSpaceAndTerminalCannotMoveIt(){
        var state by mutableStateOf(presentation())
        var clicked=false
        compose.setContent{StreamTheme{
            ProcessDock(state,Modifier.size(280.dp,400.dp)){
                TextButton(onClick={clicked=true},modifier=Modifier.align(Alignment.BottomCenter).testTag("last-result")){Text("Final result")}
            }
        }}
        val strip=bounds("process-strip")
        val result=bounds("last-result")
        assertTrue(result.bottom<=strip.top+1)
        compose.onNodeWithTag("last-result").assertIsDisplayed().performTouchInput{click(center)}
        assertTrue(clicked)
        compose.runOnIdle{state=presentation(listOf(QueueAction("P1",1,true)),setOf("P1"))}
        compose.onNodeWithTag("process-terminal").assertExists()
        val active=bounds("terminal-active")
        assertEquals(strip,bounds("process-strip"))
        assertEquals(result,bounds("last-result"))
        assertTrue(bounds("process-terminal").bottom<=strip.top+1)
        val owner="fixed-slot-test"
        val task=TraceTask("synthetic-slot","P1",TraceType.METADATA,"Synthetic title")
        var id=""
        try{
            compose.runOnIdle{ProcessTrace.plan(owner,listOf(task));id=ProcessTrace.begin(task,"Synthetic phase")}
            assertEquals(active,bounds("terminal-active"))
            compose.runOnIdle{ProcessTrace.finish(id,TraceResult.FAILED,"Synthetic failure")}
            assertEquals(active,bounds("terminal-active"))
            assertEquals(strip,bounds("process-strip"))
        }finally{compose.runOnIdle{ProcessTrace.plan(owner,emptyList());if(id.isNotBlank())ProcessTrace.finish(id,TraceResult.CANCELLED,"Done")}}
    }

    @Test fun scaffoldKeepsFinalActionAboveStripAndNavigationInPortraitAndLandscape(){
        var landscape by mutableStateOf(false)
        var state by mutableStateOf(presentation())
        compose.setContent{StreamTheme{
            Scaffold(Modifier.size(if(landscape)400.dp else 280.dp,if(landscape)220.dp else 400.dp),
                bottomBar={Column{ProcessQueueStrip(state);Box(Modifier.fillMaxWidth().height(40.dp).testTag("navigation"))}}){padding->
                Box(Modifier.fillMaxSize().padding(padding)){
                    TextButton(onClick={},modifier=Modifier.align(Alignment.BottomCenter).testTag("last-result")){Text("Final result")}
                    ProcessTerminalOverlay(state,Modifier.align(Alignment.BottomCenter))
                }
            }
        }}
        for(wide in listOf(false,true)){
            compose.runOnIdle{landscape=wide;state=presentation()}
            val strip=bounds("process-strip");val result=bounds("last-result")
            assertTrue(result.bottom<=strip.top+1)
            assertTrue(strip.bottom<=bounds("navigation").top+1)
            compose.runOnIdle{state=presentation(listOf(QueueAction("P0",12,true),QueueAction("P1",2,false)),setOf("P0"))}
            assertEquals(strip,bounds("process-strip"))
            assertEquals(result,bounds("last-result"))
            compose.runOnIdle{state=presentation(level=0)}
            compose.onNodeWithTag("process-strip").assertDoesNotExist()
            compose.onNodeWithTag("process-terminal").assertDoesNotExist()
        }
    }

    @Test fun hideAndRestorePreservesTheEarlierLevelWithoutPausingWork(){
        val prefs=context.getSharedPreferences("process_queue",android.content.Context.MODE_PRIVATE)
        val before=prefs.all.filterKeys{it in setOf("priority_level","last_visible_level","bar_text_scale")}
        val paused=ProcessTrace.executionPaused.value
        try{
            prefs.edit().remove("bar_text_scale").apply()
            assertEquals(.5f,ProcessQueuePreference.scale(context),.001f)
            ProcessQueuePreference.write(context,5)
            ProcessQueuePreference.scale(context,.8f)
            ProcessQueuePreference.write(context,0)
            assertEquals(0,ProcessQueuePreference.read(context))
            ProcessQueuePreference.restore(context)
            assertEquals(5,ProcessQueuePreference.read(context))
            assertEquals(.8f,ProcessQueuePreference.scale(context),.001f)
            assertEquals(paused,ProcessTrace.executionPaused.value)
        }finally{
            prefs.edit().apply{
                remove("priority_level");remove("last_visible_level");remove("bar_text_scale")
                before.forEach{(key,value)->when(value){is Int->putInt(key,value);is Float->putFloat(key,value);else->Unit}}
            }.apply()
            ProcessQueuePreference.revision.value++
        }
    }
}
