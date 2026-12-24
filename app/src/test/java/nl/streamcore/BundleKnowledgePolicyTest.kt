package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class BundleKnowledgePolicyTest{
    private val entry=KnowledgeEntry("a".repeat(64),"b".repeat(64),"MOVIE",2014,KnowledgeEntry.CONFIRMED,"fixture","id-1")
    private fun match(origin:String,id:String="id-1",year:Int=2014)=RememberedMetadataMatch("c/.S","pin","fixture",id,"Film","MOVIE",year,year,origin)
    private fun decide(vararg local:RememberedMetadataMatch,e:KnowledgeEntry=entry,payloads:List<Pair<String,String>> = emptyList(),rejected:Boolean=false,stream:Boolean=false,push:Boolean=true)=
        decidePeerKnowledge(e,local.toList(),payloads,rejected,stream,push)
    @Test fun absentKnowledgeIsAppliedAndEqualKnowledgeIsNotRepeated(){
        assertEquals(PeerDecision.APPLY,decide())
        for(o in listOf("MANUAL","LEGACY","PEER"))assertEquals(o,PeerDecision.SAME,decide(match(o)))
        assertEquals(PeerDecision.UPGRADE,decide(match("AUTO_TITLE")))
        assertEquals(PeerDecision.SAME,decide(match("AUTO_TITLE"),e=entry.copy(basis=KnowledgeEntry.RELATED)))
    }
    @Test fun aPushReplacesEverythingExceptAnExplicitLocalChoice(){
        assertEquals(PeerDecision.CONFLICT,decide(match("MANUAL","other")))
        assertEquals(PeerDecision.CONFLICT,decide(match("MANUAL","other"),match("AUTO_TITLE")))
        for(o in listOf("LEGACY","AUTO_VISUAL","AUTO_TITLE","DERIVED","PEER","PEER_RELATED"))for(basis in listOf(KnowledgeEntry.CONFIRMED,KnowledgeEntry.RELATED))
            assertEquals(o,PeerDecision.REPLACE,decide(match(o,"other"),e=entry.copy(basis=basis)))
        assertEquals(PeerDecision.REPLACE,decide(payloads=listOf("fixture" to "other")))
        // The external identity decides; sources may disagree about the release year of one film.
        assertEquals(PeerDecision.SAME,decide(match("MANUAL",year=2013)))
    }
    @Test fun automaticDistributionOnlyFillsGaps(){
        for(o in listOf("MANUAL","LEGACY","AUTO_TITLE","PEER"))assertEquals(o,PeerDecision.REJECTED,decide(match(o,"other"),push=false))
        assertEquals(PeerDecision.APPLY,decide(push=false));assertEquals(PeerDecision.UPGRADE,decide(match("AUTO_TITLE"),push=false))
        assertEquals(PeerDecision.REJECTED,decide(stream=true,push=false))
    }
    @Test fun refusalsStayRefused(){
        assertEquals(PeerDecision.REJECTED,decide(rejected=true)); assertEquals(PeerDecision.REJECTED,decide(match("PEER"),rejected=true))
        assertEquals(PeerDecision.CONFLICT,decide(stream=true))
    }
    @Test fun receivedKnowledgeNeverBecomesLocalAuthority(){
        assertFalse(match("PEER").isProtected);assertFalse(match("PEER_RELATED").isProtected);assertTrue(match("MANUAL").isProtected)
        fun vote(m:String,id:String,o:String)=CanonicalVote(m,m,id,o)
        assertEquals("local",canonicalWinner(listOf(vote("1","local","MANUAL"),vote("2","peer","PEER"),vote("3","peer","PEER"))))
        assertEquals("peer",canonicalWinner(listOf(vote("1","auto","AUTO_TITLE"),vote("2","peer","PEER"))))
    }
    @Test fun wireIsStrictAndRedacted(){
        assertEquals(entry,KnowledgeEntry.decode(entry.encode()));assertFalse(entry.toString().contains("id-1"))
        for(bad in listOf("",entry.encode()+":x",entry.encode().replace("CONFIRMED","MANUAL"),entry.encode().replace("id-1","https//x"),entry.encode().replace("2014","1")))
            assertTrue(bad,runCatching{KnowledgeEntry.decode(bad)}.isFailure)
        val d=BundleWire.device("0123456789abcdef|SENT|12|Tablet Kelly");assertEquals(SyncDevice("0123456789abcdef",PeerSyncState.SENT,12,"Tablet Kelly"),d)
        for(bad in listOf("x|SENT|1|a","0123456789abcdef|OK|1|a","0123456789abcdef|SENT|z|a","0123456789abcdef|SENT|1"))assertTrue(runCatching{BundleWire.device(bad)}.isFailure)
        assertTrue(runCatching{BundleWire.devices(listOf("0123456789abcdef|SENT|1|a","0123456789abcdef|SENT|1|b"))}.isFailure)
    }
    @Test fun portableTitleKeepsVariantsAndRefusesLocators(){
        assertEquals("MOVIE|2014|nl | film",portableItem("MOVIE",2014," NL | Film "))
        assertNotEquals(portableItem("MOVIE",2014,"NL | Film"),portableItem("MOVIE",2014,"EN | Film"))
        assertNotEquals(portableItem("MOVIE",2014,"Film"),portableItem("MOVIE",1972,"Film"))
        for(bad in listOf("","http://host/a","user@host","a\u0000b","x".repeat(201)))assertNull(portableItem("MOVIE",2014,bad))
    }
    @Test fun transportAcknowledgementIsNeverShownAsSynchronized(){
        val done=setOf(R.string.knowledge_synchronized,R.string.knowledge_state_same,R.string.knowledge_partly)
        for(s in PeerSyncState.entries.filter{!it.done})assertFalse(s.name,bundleSyncText(listOf(s)) in done)
        assertEquals(R.string.knowledge_state_active,bundleSyncText(listOf(PeerSyncState.APPLIED,PeerSyncState.SENT)))
        assertEquals(R.string.knowledge_synchronized,bundleSyncText(listOf(PeerSyncState.APPLIED,PeerSyncState.SAME)))
        assertEquals(R.string.knowledge_state_attention,bundleSyncText(listOf(PeerSyncState.APPLIED,PeerSyncState.CONFLICT)))
        assertNull(bundleSyncText(emptyList()))
    }
}
