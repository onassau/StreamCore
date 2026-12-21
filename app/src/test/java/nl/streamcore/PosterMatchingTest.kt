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
    @Test fun possibleMatchesAndStrongSharedReferenceCanGroup(){
        val a=PosterFingerprint(List(6){0L},67)
        val b=PosterFingerprint(List(6){15L},67)
        val c=PosterFingerprint(List(6){255L},67)
        val rows=listOf("a","b","c").map{IdentityEvidence(it,null)}
        assertTrue(PosterMatching.strong(a,b));assertTrue(PosterMatching.strong(b,c));assertFalse(PosterMatching.strong(a,c))
        assertEquals(listOf("a","b","c"),posterGroups(rows,emptyList(),mapOf("a" to a,"b" to b,"c" to c),emptyList()).single().keys)
        assertEquals(listOf("a","c"),posterGroups(rows.filter{it.key!="b"},emptyList(),mapOf("a" to a,"c" to c),emptyList()).single().keys)
        assertTrue(posterGroups(rows,listOf(ReviewEdge("a","c","REJECT")),mapOf("a" to a,"b" to b,"c" to c),emptyList()).isEmpty())
    }
    @Test fun arbitraryLongChainStillDoesNotGroup(){
        val rows=(0..6).map{IdentityEvidence("k"+it,null)}
        val posters=rows.mapIndexed{i,r->r.key to PosterFingerprint(List(6){(1L shl (i*4))-1L},67)}.toMap()
        assertTrue(posterGroups(rows,emptyList(),posters,emptyList()).isEmpty())
    }
    @Test fun insetResizedArtworkAndUnrelatedPoster(){
        val original=image()
        fun banner(top:Int,bottom:Int)=DoubleArray(1024){i->
            val y=i/32;val x=i%32
            if(y<top || y>=32-bottom)if(x%5==0)210.0 else 35.0
            else{
                val src=(y-top)*31.0/(31-top-bottom)
                val low=src.toInt()
                original[low*32+x]*(1-src+low)+original[min(31,low+1)*32+x]*(src-low)
            }
        }
        val a=fp(original)
        for(b in listOf(fp(banner(2,0)),fp(banner(0,3)),fp(banner(2,2)))){
            assertTrue("distances: ${PosterMatching.distances(a,b)}",PosterMatching.strong(a,b))
            assertTrue(PosterMatching.strong(b,a))
            assertFalse(PosterMatching.strong(b,fp(image(3))))
        }
    }
    @Test fun manualAndVerifiedGroupsCanExpandWithoutOverridingConflicts(){
        val a=IdentityEvidence("a",2025);val b=IdentityEvidence("b",null);val c=IdentityEvidence("c",null)
        val d=IdentityEvidence("d",2016);val e=IdentityEvidence("e",null)
        val rows=listOf(a,b,c,d,e)
        val images=mapOf("a" to fp(image()),"b" to fp(image()),"c" to fp(image()),
            "d" to fp(image(3)),"e" to fp(image(3)))
        val edges=listOf(ReviewEdge("a","b","CONFIRM"))
        val base=reviewedGroups(rows,edges)
        assertEquals(setOf(setOf("a","b","c"),setOf("d","e")),
            posterGroups(rows,edges,images,base).map{it.keys.toSet()}.toSet())
        for(blocker in listOf(ReviewEdge("a","c","REJECT"),ReviewEdge("b","c","REVIEW_REQUIRED"))){
            val rejected=edges+blocker
            val result=posterGroups(rows,rejected,images,reviewedGroups(rows,rejected))
            assertTrue(result.any{it.keys==listOf("a","b") && it.confidence=="USER_CONFIRMED"})
            assertFalse(result.any{"c" in it.keys})
        }
        val verified=listOf(a.copy(approved="id",verified="v"),b.copy(approved="id",verified="v",approvedYear=2025),c)
        // Explicit verified anchor fixture: same constraints as manual anchor.
        assertEquals(listOf("a","b","c"),posterGroups(verified,emptyList(),images,
            listOf(IdentityGroup(listOf("a","b"),"CONFIRMED","anchor"))).single().keys)
    }
    @Test fun unrelatedArtworkDoesNotBlockMatchingSubset(){
        val rows=listOf("en","multi","nl").map{IdentityEvidence(it,2025)}
        val original=PosterFingerprint(List(6){0L},67)
        val outlier=PosterFingerprint(List(6){-1L},67)
        val groups=posterGroups(rows,emptyList(),mapOf("en" to original,"multi" to original,"nl" to outlier),emptyList())
        assertEquals(listOf("en","multi"),groups.single().keys)
    }
}
