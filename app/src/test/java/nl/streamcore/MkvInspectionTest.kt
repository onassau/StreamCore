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
    @Test fun rangeIgnoredAndByteBudgetRemainBounded(){
        val fixture=hex("1A45DFA3 80 18538067 FF 1654AE6B 98 AE 8A 83 81 02 22B59C 83 656E67 AE 8A 83 81 11 22B59C 83 6E6C64")
        val bytes=fixture+ByteArray(100000)
        val read=readMkvPrefix(bytes.inputStream(),65536,65536)
        assertEquals(listOf("eng"),read.header.tracks?.audio)
        assertEquals(fixture.size,read.header.requiredBytes)
        assertTrue(read.data.size<=65536)
        assertEquals(65536,mkvRangeLength(200,null,0,65536))
        assertNull(mkvRangeLength(200,null,100,65536))
        assertEquals(10,mkvRangeLength(206,"bytes 0-9/*",0,65536))
        assertNull(mkvRangeLength(206,"bytes 1-9/100",0,65536))
        assertNull(readMkvPrefix(fixture.copyOf(fixture.size-1).inputStream(),fixture.size-1,fixture.size-1).header.tracks)
    }
    @Test fun observedP95IsRoundedUpAndBounded(){
        assertEquals(1024,mkvP95(emptyList()))
        assertEquals(128,mkvP95(List(95){65*1024}+List(5){4*1024*1024}))
        assertEquals(4096,mkvP95(List(95){65*1024}+List(6){4*1024*1024}))
        assertEquals(64,mkvP95(listOf(12)))
    }
    @Test fun invalidContainerOrSizeIsUnknown(){
        assertNull(parseMkvHeader(hex("00000000"),1).tracks)
        assertNull(parseMkvHeader(hex("1A45DFA3 FF"),1).tracks)
    }
}
