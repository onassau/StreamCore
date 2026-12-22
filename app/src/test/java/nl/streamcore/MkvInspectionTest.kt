package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class MkvInspectionTest{
    private fun hex(raw:String)=raw.replace(" ","").chunked(2).map{it.toInt(16).toByte()}.toByteArray()
    @Test fun completeTrackHeader(){
        // EBML, unknown-sized segment, Tracks with audio (eng) and subtitle (nld).
        val fixture=hex("1A45DFA3 80 18538067 FF 1654AE6B 98 AE 8A 83 81 02 22B59C 83 656E67 AE 8A 83 81 11 22B59C 83 6E6C64")
        val tracks=parseMkvHeader(fixture,1).tracks
        assertNotNull(tracks)
        assertEquals(listOf("eng"),tracks!!.audio)
        assertEquals(listOf("nld"),tracks.subtitles)
        assertNull(parseMkvHeader(fixture.copyOf(fixture.size-1),1).tracks)
    }
    @Test fun invalidContainerOrSizeIsUnknown(){
        assertNull(parseMkvHeader(hex("00000000"),1).tracks)
        assertNull(parseMkvHeader(hex("1A45DFA3 FF"),1).tracks)
    }
}
