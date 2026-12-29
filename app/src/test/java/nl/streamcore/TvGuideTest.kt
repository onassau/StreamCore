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
        scroll.bounds(1000f,200f,900f);assertEquals(800f,scroll.offset,0f)
        scroll.bounds(1000f,400f,0f);assertEquals(600f,scroll.offset,0f)
        scroll.bounds(300f,400f,0f);assertEquals(0f,scroll.offset,0f)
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
