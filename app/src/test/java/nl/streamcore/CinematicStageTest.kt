package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class CinematicStageTest{
    private fun row(id:String,key:String=id)=CatalogRailRow("s","g",id,id,"c",null,key,1)
    @Test fun pictureFadesOutBeforeItLeavesTheScreen(){
        assertEquals(1f,stageVisibility(0f,1000f),0f)
        assertEquals(1f,stageVisibility(-50f,1000f),0f)
        assertTrue(stageVisibility(400f,1000f) in .5f..0.55f)
        assertEquals(0f,stageVisibility(1000f,1000f),0f)
        assertEquals(0f,stageVisibility(Float.MAX_VALUE/4,1000f),0f)
        assertEquals(0f,stageVisibility(0f,0f),0f)
    }
    @Test fun cropFillsTargetWithoutLeavingTheImage(){
        for((w,h) in listOf(768 to 432,342 to 513,1 to 1,768 to 2))for((tw,th) in listOf(1080f to 1350f,1600f to 700f,300f to 300f)){
            val c=stageCrop(w,h,tw,th)
            assertTrue(c.x>=0 && c.y>=0 && c.width>=1 && c.height>=1 && c.x+c.width<=w && c.y+c.height<=h)
        }
        assertEquals(StageCrop(168,0,432,432),stageCrop(768,432,500f,500f))
        // A portrait poster keeps its upper part.
        assertTrue(stageCrop(342,513,342f,342f).let{it.y>0 && it.y<(513-342)/2})
    }
    @Test fun billboardUsesEachBundleOnceInRailOrder(){
        val rails=listOf(CatalogRail("A",listOf(row("1"),row("2","g"))),CatalogRail("B",listOf(row("3","g"),row("4"))),
            CatalogRail("C",emptyList()),CatalogRail("D",(10..40).map{row("$it")}),CatalogRail("E",listOf(row("late"))))
        val picked=heroCandidates(rails).map{it.id}
        assertEquals(listOf("1","2","4"),picked.take(3))
        assertEquals(13,picked.size)
        assertFalse("late" in picked)
        assertEquals(listOf("1","2"),heroCandidates(rails,limit=2).map{it.id})
    }
    private fun hero(id:String,film:String?=null,bundle:String?=null)=HeroTitle(Media(id,"s",id,MediaKind.MOVIE,presentationKey=bundle),
        film?.let{MetadataRecord("p",it,id,"MOVIE",2025,"",null,null)},null)
    @Test fun theKeptTitleComesLastAndOnlyOnce(){
        val fresh=(1..5).map{hero("$it","f$it","g:$it")}
        assertEquals(listOf("1","2","3","4","5"),featuredOrder(fresh,null).map{it.media.id})
        assertEquals(listOf("1","2","3","4","kept"),featuredOrder(fresh,hero("kept")).map{it.media.id})
        // Another stream of the same film, a stream of the same bundle and the very same stream.
        assertEquals(listOf("1","3","4","5","kept"),featuredOrder(fresh,hero("kept","f2")).map{it.media.id})
        assertEquals(listOf("1","2","4","5","kept"),featuredOrder(fresh,hero("kept",bundle="g:3")).map{it.media.id})
        assertEquals(listOf("2","3","4","5","1"),featuredOrder(fresh,hero("1")).map{it.media.id})
        assertEquals(listOf("kept"),featuredOrder(emptyList(),hero("kept")).map{it.media.id})
    }
    @Test fun theKeptTitleIsAReferenceAndNothingElse(){
        val ref=FeaturedRef("source","id\nwith a line",3)
        assertEquals(ref,parseFeatured(formatFeatured(ref)))
        for(bad in listOf(null,"","1","1\n\nid","1\ns\n"))assertNull(parseFeatured(bad))
        assertEquals(1,parseFeatured("x\ns\nid")!!.versions)
    }
    @Test fun landscapePhoneKeepsActionsInView(){
        assertTrue(billboardHeightDp(891,411)<=160f)
        assertEquals(445.5f,billboardHeightDp(411,891),.1f)
        assertEquals(400f,billboardHeightDp(1280,800),.1f)
        assertEquals(250f,billboardHeightDp(320,480),.1f)
    }
}
