package nl.streamcore

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TvGuideTest{
    private fun p(title:String,start:Long,end:Long)=VisibleProgramme("s","g",title,"c",title,start,end,ByteArray(0))
    private fun spans(vararg p:VisibleProgramme)=guideBlocks(p.toList(),0,100).map{Triple(it.start,it.end,it.programme?.title)}

    @Test fun aDayWithoutHolesKeepsItsTimes(){
        assertEquals(listOf(Triple(0L,40L,"a"),Triple(40L,100L,"b")),spans(p("b",40,100),p("a",0,40)))
    }
    @Test fun whatIsMissingIsAHoleAndNotAShift(){
        assertEquals(listOf(Triple(0L,10L,null),Triple(10L,20L,"a"),Triple(20L,50L,null),Triple(50L,60L,"b"),Triple(60L,100L,null)),spans(p("a",10,20),p("b",50,60)))
        assertEquals(listOf(Triple(0L,100L,null)),spans())
    }
    @Test fun programmesOverMidnightEndAtTheDay(){
        assertEquals(listOf(Triple(0L,30L,"a"),Triple(30L,100L,"b")),spans(p("a",-50,30),p("b",30,400)))
        assertEquals(listOf(Triple(0L,100L,null)),spans(p("before",-50,0),p("after",100,120)))
    }
    @Test fun repeatedAndOverlappingProgrammesNeverCoverEachOther(){
        val blocks=spans(p("a",0,60),p("a2",0,30),p("b",40,100),p("wrong",50,50))
        assertEquals(listOf(Triple(0L,40L,"a"),Triple(40L,100L,"b")),blocks)
        assertEquals(listOf(Triple(0L,30L,"long"),Triple(30L,50L,"inside"),Triple(50L,100L,null)),spans(p("long",0,100),p("inside",30,50)))
    }
    @Test fun aChannelIsLiveFromTheFirstToTheLastMinute(){
        assertEquals(GuideMoment.LATER,guideMoment(10,20,9));assertEquals(GuideMoment.LIVE,guideMoment(10,20,10))
        assertEquals(GuideMoment.LIVE,guideMoment(10,20,19));assertEquals(GuideMoment.PAST,guideMoment(10,20,20))
        val minute=60_000L
        assertEquals("Nog 5 min",guideStatus(p("a",0,10*minute),5*minute));assertEquals("Nog 1 min",guideStatus(p("a",0,10*minute),10*minute-1))
        assertEquals("Al geweest",guideStatus(p("a",0,10*minute),10*minute))
    }
    @Test fun detailsSurviveStorageAndOldGuidesStayReadable(){
        val full=ProgrammeDetails("Tekst","De storm",listOf(GuideNumber("xmltv_ns","1.3.0/1")),"https://example.invalid/a.jpg",listOf("Drama","Serie"),"20241103")
        assertEquals(full,programmeDetails(full.encode()));assertEquals(ProgrammeDetails(),programmeDetails(ProgrammeDetails().encode()))
        val crypto=CatalogCrypto(javax.crypto.spec.SecretKeySpec(ByteArray(32){1},"AES"))
        fun seen(r:ProgrammeRow)=VisibleProgramme(r.source,r.generation,r.id,r.channel,r.title,r.start,r.end,r.sealed)
        val row=crypto.guide("s","g",Programme("c","Titel",0,10,"Tekst",full))
        assertEquals(full,crypto.programme(seen(row)))
        assertEquals(ProgrammeDetails("Oude tekst"),crypto.programme(seen(row.copy(sealed=crypto.seal("guide:s:"+row.id,"Oude tekst")))))
    }
    @Test fun episodesReadTheSameInEveryNotation(){
        fun label(system:String,value:String)=episodeLabel(listOf(GuideNumber(system,value)))
        assertEquals("S2 · A4",label("xmltv_ns","1 . 3 . 0/1"));assertEquals("A4",label("xmltv_ns",".3."));assertEquals("",label("xmltv_ns",".."));assertEquals("",label("dd_progid","EP0123"))
        assertEquals("S02E04",episodeLabel(listOf(GuideNumber("xmltv_ns","x"),GuideNumber("onscreen","S02E04"))))
        assertEquals("S2 · A4 · De storm · Drama · 2024",programmeFacts(ProgrammeDetails("","De storm",listOf(GuideNumber("xmltv_ns","1.3.")),"",listOf("Drama"),"20241103")))
    }
    @Test fun daysHaveNames(){
        val today=LocalDate.of(2026,12,27)
        assertEquals(listOf("Vandaag","Morgen","Di 29"),(0L..2L).map{guideDayLabel(today.plusDays(it),today)})
    }
    @Test fun thePositionStaysWithinTheDay(){
        val scroll=GuideScroll();assertFalse(scroll.placed)
        scroll.place(GuideAxis(0,1000,1f),200f,950);assertEquals(800f,scroll.offset,0f)
        scroll.place(GuideAxis(0,1000,1f),400f,0);assertEquals(600f,scroll.offset,0f)
        scroll.place(GuideAxis(0,300,1f),400f,0);assertEquals(0f,scroll.offset,0f)
    }
    @Test fun anotherDayAndAFoldKeepTheTime(){
        val scroll=GuideScroll();scroll.place(GuideAxis(0,1000,1f),200f,500);assertEquals(450f,scroll.offset,0f)
        scroll.place(GuideAxis(1000,2000,1f),200f,1100);assertEquals("The next day at the same hour",450f,scroll.offset,0f)
        scroll.place(GuideAxis(1000,2000,1f,listOf(GuideFold(1100,1400)),50f),200f,1100);assertEquals("What stood at 1500 is still there",200f,scroll.offset,0f)
        scroll.place(GuideAxis(1000,2000,1f),200f,1100);assertEquals(450f,scroll.offset,0f)
    }
    @Test fun onlyLongTimeWithoutAnyHitIsFolded(){
        val m=60_000L;fun at(h:Int,min:Int=0)=(h*60+min)*m
        fun folds(vararg hits:Pair<Long,Long>)=guideFolds(hits.map{GuideSpan(it.first,it.second)},0,at(24))
        assertEquals(emptyList<GuideFold>(),folds())
        assertEquals("A channel found by its name counts all day",emptyList<GuideFold>(),folds(0L to at(24),at(9) to at(10)))
        assertEquals(listOf(GuideFold(0,at(15,15)),GuideFold(at(16,10),at(22,5)),GuideFold(at(23),at(24))),folds(at(22,20) to at(22,45),at(15,30) to at(15,55)))
        assertEquals("Hits of another channel in between",listOf(GuideFold(at(20,15),at(24))),folds(at(0) to at(3),at(4) to at(20),at(1) to at(2)))
    }
    @Test fun aFoldedAxisGoesBothWays(){
        val axis=GuideAxis(100,1100,1f,listOf(GuideFold(300,700),GuideFold(900,1100)),50f)
        assertEquals(listOf(0f,200f,225f,250f,450f,500f),listOf(100L,300L,500L,700L,900L,1100L).map(axis::x))
        listOf(100L,300L,500L,700L,900L,1000L,1100L).forEach{assertEquals(it,axis.time(axis.x(it)))}
        assertNull("All of it is in the fold",axis.shown(GuideBlock(300,650,null)))
        assertEquals(GuideFold(200,300),axis.shown(GuideBlock(200,400,null)));assertEquals(GuideFold(700,800),axis.shown(GuideBlock(600,800,null)))
        val long=axis.shown(GuideBlock(200,800,null))!!;assertEquals(GuideFold(200,800),long);assertEquals(200L,axis.visible(long))
    }
    @Test fun aSearchPointsToTheClosestHitOutOfSight(){
        fun hit(from:Long,until:Long)=GuideBlock(from,until,null)
        val hits=listOf(hit(10,20),hit(50,60),hit(90,95))
        assertEquals(50L,nearestHit(hits,30)?.start);assertEquals(50L,nearestHit(hits,55)?.start);assertEquals(90L,nearestHit(hits,99)?.start);assertNull(nearestHit(emptyList(),5))
        assertNull("One in sight is enough",hiddenHit(hits,15,30));assertNull(hiddenHit(emptyList(),0,10))
        assertEquals(GuideSide.BEFORE to hits[0],hiddenHit(hits,21,40));assertEquals(GuideSide.AFTER to hits[1],hiddenHit(hits,25,49))
        assertEquals(GuideSide.BEFORE to hits[2],hiddenHit(hits,96,99));assertEquals(GuideSide.AFTER to hits[0],hiddenHit(hits,0,10))
    }
}
