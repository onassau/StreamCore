package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class IdentityGroupingTest{
    private fun e(key:String,year:Int?=2026,id:String?=null,namespace:String?=id,
        approvedYear:Int?=year,uncertain:Boolean=false)=IdentityEvidence(key,year,id,namespace,approvedYear,uncertain)
    @Test fun exactKnownYearIsProvisionalAndRemakesStaySeparate(){
        val groups=identityGroups(listOf(e("nl"),e("multi"),e("old",2012),e("unknown",null)))
        assertEquals(listOf(IdentityGroup(listOf("multi","nl"),"PROVISIONAL","year:2026")),groups)
    }
    @Test fun verifiedIdentityAllowsUnknownSourceYearWithoutTransitiveBridge(){
        val groups=identityGroups(listOf(e("a",null,"id",approvedYear=2026),e("b",null,"id",approvedYear=2026),
            e("unknown",null),e("other",null,"other",approvedYear=2026)))
        assertEquals(1,groups.size);assertEquals("CONFIRMED",groups.single().confidence)
        assertEquals(listOf("a","b"),groups.single().keys)
    }
    @Test fun conflictingEvidenceBlocksUnapprovedBridge(){
        assertTrue(identityGroups(listOf(e("a",id="id1"),e("b",id="id2"),e("unapproved"))).isEmpty())
        assertTrue(identityGroups(listOf(e("a"),e("b"),e("bad",uncertain=true))).isEmpty())
        assertTrue(identityGroups(listOf(e("a",id="same",namespace="a"),e("b",id="same",namespace="b"),e("c"))).isEmpty())
    }
    @Test fun verifiedSameIdentityButDifferentYearsNeverMerge(){
        assertTrue(identityGroups(listOf(e("a",2012,"id"),e("b",2025,"id"))).isEmpty())
        assertTrue(identityGroups(listOf(e("a",2025,"id",approvedYear=2012),e("b",2025,"id"))).isEmpty())
    }
    @Test fun verifiedPairSurvivesConflictButUnapprovedMemberRemainsSeparate(){
        val groups=identityGroups(listOf(e("a",id="id1"),e("b",id="id1"),e("c",id="id2"),e("u")))
        assertEquals(listOf("a","b"),groups.single().keys);assertEquals("CONFIRMED",groups.single().confidence)
    }
}
