package nl.streamcore

import nl.streamcore.ipc.OfflineState
import org.junit.Assert.*
import org.junit.Test

class OfflineExtrasTest{
    private val show=Media("show","s","Serie",MediaKind.SERIES,"")
    private fun part(n:Int,season:Int=1,version:String="",hls:Boolean=false)=Media("e$season-$n$version","s","Deel $n",MediaKind.EPISODE,if(hls)"https://a.invalid/$n.m3u8" else "https://a.invalid/$season/$n$version.mkv",seriesId="show",season=season,episode=n,hls=hls)
    private fun seen(m:Media,at:Long,share:Double=1.0,done:Boolean=share==1.0)=watchKey(m) to WatchProgress(m.source,m.id,m.kind,watchLocator(m),(share*1_000).toLong(),1_000,at,"t",seriesId="show",seen=done)
    private val all=(1..6).map{part(it)}+part(1,2)
    private fun rule(clear:Boolean=false,put:Set<String> = emptySet())=AheadSeries("p","s","show","Serie",clear,100,put)
    private fun numbers(w:List<List<Media>>)=w.map{episodeCode(it.first())}
    private fun film(id:String,minutes:Int,why:FillWhy=FillWhy.WATCHLIST,title:String="Film $id")=FillTitle(Media(id,"s",title,MediaKind.MOVIE,"https://a.invalid/$id.mkv"),null,why,minutes,true)

    @Test fun rulesComeBackAsTheyWere(){
        val list=listOf(rule(true,setOf("a")),AheadSeries("q","t","x","Ander",false,1));assertEquals(list,decodeAhead(encodeAhead(list)))
    }
    @Test fun theNextThreeFollowTheOneWhoWatches(){
        assertEquals(all.take(3).map(::episodeCode),numbers(aheadWindow(show,all,emptyMap())))
        assertEquals("Half seen comes first",all.subList(2,5).map(::episodeCode),numbers(aheadWindow(show,all,mapOf(seen(all[1],5),seen(all[2],9,.4)))))
        assertEquals("Over the end of a season, and not beyond the last",listOf(all[5],all[6]).map(::episodeCode),numbers(aheadWindow(show,all,mapOf(seen(all[4],9)))))
        assertEquals("Only the credits were left",episodeCode(all[1]),numbers(aheadWindow(show,all,mapOf(seen(all[0],9,.97)))).first())
        assertEquals("Watched later counts, not further",episodeCode(all[1]),numbers(aheadWindow(show,all,mapOf(seen(all[4],3),seen(all[0],9)))).first())
    }
    @Test fun whatIsHereOrWasRemovedByHandIsNotFetchedAgain(){
        val here=mapOf(offlineId(all[0]) to OfflineState.LOADING)
        assertEquals(listOf(all[2]),aheadStep(rule(put=setOf(offlineId(all[1]))),show,all,emptyMap(),here).add)
        val other=part(1,version="b");assertEquals("Another version of it is here",listOf(all[1],all[2]),aheadStep(rule(),show,all+other,emptyMap(),mapOf(offlineId(other) to OfflineState.READY)).add)
        assertEquals("Segmented streams cannot be kept",2,aheadWindow(show,listOf(part(1),part(2),part(3,hls=true)),emptyMap()).size)
    }
    @Test fun watchedGoesOnlyWhenAskedAndOnlyWhatWasWatchedSince(){
        val here=all.take(4).associate{offlineId(it) to OfflineState.READY};val watch=mapOf(seen(all[0],50),seen(all[1],150),seen(all[2],160,.5))
        assertTrue(aheadStep(rule(),show,all,watch,here).remove.isEmpty())
        assertEquals("Watched before it was switched on stays",setOf(offlineId(all[1])),aheadStep(rule(true),show,all,watch,here).remove)
    }
    @Test fun aTripIsFilledInTurnsUntilItIsCovered(){
        val lists=listOf(listOf(film("here",60,FillWhy.HERE)),listOf(film("n1",30,FillWhy.NEXT),film("n2",30,FillWhy.NEXT)),listOf(film("w1",100),film("w2",100)),emptyList())
        assertEquals(listOf("here","n1","w1","n2"),fillTrip(lists,215).map{it.media.id})
        assertEquals("What does not fit makes room for what does",listOf("b"),fillTrip(listOf(listOf(film("a",200),film("b",40))),45).map{it.media.id})
        assertEquals("Rather too long than nothing",listOf("a"),fillTrip(listOf(listOf(film("a",200))),45).map{it.media.id})
        assertEquals("One film from two sources goes along once",1,fillTrip(listOf(listOf(film("a",60,title="Zelfde (2020)")),listOf(film("b",60,title="Zelfde (2020)"))),200).size)
        assertTrue(fillTrip(emptyList(),200).isEmpty())
    }
    @Test fun aLanguageIsOnlyMissingWhenAllOthersAreKnown(){
        assertEquals(true,offlineSpeaks(null,""));assertEquals(true,offlineSpeaks(listOf("eng","dut"),"nl"));assertEquals(false,offlineSpeaks(listOf("en","de"),"nl"))
        assertNull(offlineSpeaks(listOf("en","und"),"nl"));assertNull(offlineSpeaks(emptyList(),"nl"));assertNull(offlineSpeaks(null,"nl"))
    }
    @Test fun aTripKeepsItsLanguageAndAnOlderOneHasNone(){
        val trip=OfflineTrip("Reis",1,240,setOf("a"),"nl");assertEquals(trip,OfflineTrip.decode(trip.encode()))
        assertEquals("",OfflineTrip.decode(trip.encode().apply{remove("language")}).language)
    }
}
