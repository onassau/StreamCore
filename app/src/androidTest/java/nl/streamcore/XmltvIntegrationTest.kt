package nl.streamcore

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

@RunWith(AndroidJUnit4::class)
class XmltvIntegrationTest {
    private val provider=Provider()
    private fun guide(declaration:String=""):String {
        val format=DateTimeFormatter.ofPattern("yyyyMMddHHmmss xx")
        val start=OffsetDateTime.now().plusHours(1)
        val stop=start.plusHours(1)
        val a=start.format(format)
        val b=stop.format(format)
        return """<?xml version="1.0" encoding="UTF-8"?>
$declaration
<tv><channel id="demo"><display-name>Demo</display-name></channel>
<programme channel="demo" start="$a" stop="$b"><title>News &amp; Weather</title><desc>Test</desc></programme>
<programme channel="other" start="$a" stop="$b"><title>Other</title></programme></tv>"""
    }
    @Test fun plainAndInertExternalDtdAreAccepted() {
        for(decl in listOf("", """<!DOCTYPE tv SYSTEM "xmltv.dtd">""", """<!DOCTYPE tv SYSTEM "https://example.invalid/xmltv.dtd">""")) {
            val result=provider.xmltv(guide(decl).byteInputStream(),setOf("demo"))
            assertEquals(1,result.size)
            assertEquals("News & Weather",result.single().title)
            assertEquals("Test",result.single().description)
        }
    }
    @Test fun gzipIsAccepted() {
        val bytes=ByteArrayOutputStream()
        GZIPOutputStream(bytes).use{it.write(guide("""<!DOCTYPE tv SYSTEM "xmltv.dtd">""").toByteArray())}
        assertEquals(1,provider.xmltv(bytes.toByteArray().inputStream(),setOf("demo")).size)
    }
    @Test fun internalEntitiesAreRejected() {
        val xml=guide("""<!DOCTYPE tv [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>""")
        assertTrue(runCatching{provider.xmltv(xml.byteInputStream(),setOf("demo"))}.isFailure)
    }
    @Test fun nonXmltvResponseRejected() {
        assertTrue(runCatching{provider.xmltv("<html>error</html>".byteInputStream(),setOf("demo"))}.isFailure)
    }
}
