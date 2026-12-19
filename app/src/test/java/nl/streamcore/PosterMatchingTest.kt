package nl.streamcore

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class PosterMatchingTest{
    private fun image(seed:Int=0)=DoubleArray(1024){i->
        val x=i%32;val y=i/32
        (125+45*sin(x*.32+seed)+35*cos(y*.36+seed)+25*sin((x+y)*.45+seed)+20*cos((x-y)*.51+seed)).coerceIn(0.0,255.0)
    }
    private fun fp(gray:DoubleArray)=requireNotNull(PosterMatching.fingerprint(gray,67))
    @Test fun identicalAndColorShift(){
        val a=fp(image());val b=fp(image().map{it*.8+20}.toDoubleArray())
        assertTrue(PosterMatching.strong(a,a))
        assertTrue(PosterMatching.strong(a,b))
        assertEquals(a,PosterFingerprint.decode(a.encode()))
        assertNull(PosterFingerprint.decode("invalid"))
    }
    @Test fun smallBannerAndDifferentArtwork(){
        val a=fp(image())
        val b=fp(image().apply{for(i in 0 until 32*2)this[i]=if(i%5==0)200.0 else 35.0})
        assertTrue("distances: ${PosterMatching.distances(a,b)}",PosterMatching.strong(a,b))
        assertFalse(PosterMatching.strong(a,fp(image(3))))
    }
    @Test fun blankAndAspectMismatch(){
        assertNull(PosterMatching.fingerprint(DoubleArray(1024){100.0},67))
        assertFalse(PosterMatching.strong(fp(image()),requireNotNull(PosterMatching.fingerprint(image(),90))))
    }
    @Test fun groupCannotOverrideManualOrYearConflict(){
        val a=IdentityEvidence("a",2025);val b=IdentityEvidence("b",null)
        val images=mapOf("a" to fp(image()),"b" to fp(image()))
        assertEquals("POSTER_CONFIRMED",posterGroups(listOf(a,b),emptyList(),images,emptyList()).single().confidence)
        assertTrue(posterGroups(listOf(a,b.copy(year=1994)),emptyList(),images,emptyList()).isEmpty())
        assertTrue(posterGroups(listOf(a,b),listOf(ReviewEdge("a","b","REJECT")),images,emptyList()).isEmpty())
    }
    @Test fun noTransitivePosterGroups(){
        val a=PosterFingerprint(List(6){0L},67)
        val b=PosterFingerprint(List(6){15L},67)
        val c=PosterFingerprint(List(6){255L},67)
        val rows=listOf("a","b","c").map{IdentityEvidence(it,null)}
        assertTrue(PosterMatching.strong(a,b));assertTrue(PosterMatching.strong(b,c));assertFalse(PosterMatching.strong(a,c))
        assertTrue(posterGroups(rows,emptyList(),mapOf("a" to a,"b" to b,"c" to c),emptyList()).isEmpty())
    }
}
