package nl.streamcore

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class FullScreenDialogTest{
    /** A page that opens its own full window loses its bottom strip on Android 15 and later; the shared one does not. */
    @Test fun everyFullScreenPageUsesTheSharedWindow(){
        // Cards that float on the page and are as tall as their content, and the video that hides the system bars itself.
        val floating=mapOf("FullScreenDialog.kt" to 1,"MediaDetailsDialog.kt" to 2,"TrailerLocal.kt" to 1)
        val own=File("src/main/java/nl/streamcore").walk().filter{it.extension=="kt"}
            .associate{it.name to Regex("usePlatformDefaultWidth\\s*=\\s*false").findAll(it.readText()).count()}.filterValues{it>0}
        assertEquals("Use FullScreenDialog for a page over the whole screen",floating,own)
    }
    @Test fun theWindowTakesTheWholeScreenFromAndroid15(){
        assertFalse(wholeScreenWindow(29));assertFalse(wholeScreenWindow(34))
        assertTrue(wholeScreenWindow(35));assertTrue(wholeScreenWindow(37))
    }
}
