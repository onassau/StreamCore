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
    /** Optional parts are kept as they are sent; markup inside them or an icon of something else changes nothing. */
    @Test fun optionalPartsAreKeptAndNeverStopTheImport() {
        val extra="""<sub-title>De <b>storm</b></sub-title><category lang="nl">Drama</category><category>Drama</category><date>20241103</date><icon src="https://example.invalid/a.jpg"/><episode-num system="xmltv_ns">1.3.0/1</episode-num><episode-num system="onscreen">S02E04</episode-num><rating><icon src="https://example.invalid/kijkwijzer.png"/></rating></programme>"""
        val p=provider.xmltv(guide().replaceFirst("</programme>",extra).byteInputStream(),setOf("demo")).single()
        assertEquals("News & Weather",p.title);assertEquals("Test",p.details.description)
        assertEquals("De storm",p.details.subTitle);assertEquals(listOf("Drama"),p.details.categories);assertEquals("20241103",p.details.date)
        assertEquals("https://example.invalid/a.jpg",p.details.icon);assertEquals(listOf(GuideNumber("xmltv_ns","1.3.0/1"),GuideNumber("onscreen","S02E04")),p.details.episodes)
        assertEquals(ProgrammeDetails("Test"),provider.xmltv(guide().byteInputStream(),setOf("demo")).single().details)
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
