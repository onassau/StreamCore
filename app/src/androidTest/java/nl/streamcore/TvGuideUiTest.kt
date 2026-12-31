package nl.streamcore

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** One timeline for all channels: the hours, the rows and the line of now move together. */
class TvGuideUiTest{
    @get:Rule val compose=createComposeRule()
    private val hour=3600_000L
    private val start=java.time.LocalDate.of(2026,12,27).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val channels=listOf(Media("a","s","Eén",MediaKind.TV,epgId="a"),Media("b","s","Twee",MediaKind.TV,epgId="b"))
    private fun day(id:String)=(0L until 24L).map{VisibleProgramme("s","g","$id$it",id,"$id om $it",start+it*hour,start+(it+1)*hour,ByteArray(0))}

    private fun guide(now:Long,play:(Media)->Unit={},open:(Media,VisibleProgramme)->Unit={_,_->},programmes:@Composable (Media)->List<VisibleProgramme>?={m->remember(m){day(m.id)}}){
        compose.setContent{StreamTheme{Box(Modifier.size(392.dp,400.dp)){
            GuideTimeline(channels.size,{channels[it].id},{channels[it]},programmes,start,start+24*hour,now,remember{GuideScroll()},{_,m->Box(m)},{_,_->},play,open)
        }}}
    }
    private fun left(text:String)=compose.onNodeWithText(text,useUnmergedTree=true).fetchSemanticsNode().positionInRoot.x

    @Test fun opensAtNowAndMovesAllRowsTogether(){
        guide(start+20*hour+37*60_000L)
        compose.onNodeWithTag("guide-now",useUnmergedTree=true).assertTextEquals("20:37")
        compose.onNodeWithText("a om 21").assertIsDisplayed();compose.onNodeWithText("b om 21").assertIsDisplayed()
        val before=left("a om 21");assertEquals(before,left("b om 21"),1f);assertEquals(before,left("21:00")+with(compose.density){10.dp.toPx()},2f)
        compose.onNodeWithText("b om 21").performTouchInput{down(center);repeat(10){moveBy(androidx.compose.ui.geometry.Offset(-20f,0f))};up()}
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText("a om 22").fetchSemanticsNodes().isNotEmpty())
        assertEquals(left("a om 22"),left("b om 22"),1f)
    }
    @Test fun aProgrammeOpensAndAChannelPlays(){
        var played:String?=null;var opened:String?=null
        guide(start+20*hour,{played=it.id},{m,p->opened=m.id+p.title})
        compose.onNodeWithText("b om 20").performClick();assertEquals("bb om 20",opened);assertNull(played)
        compose.onNodeWithContentDescription("Eén afspelen").performClick();assertEquals("a",played)
    }
    @Test fun aSearchKeepsTheTimelineAndGoesToTheHits(){
        var opened:String?=null;val scroll=GuideScroll()
        compose.setContent{StreamTheme{Box(Modifier.size(392.dp,400.dp)){
            GuideTimeline(channels.size,{channels[it].id},{channels[it]},{m->remember(m){day(m.id).map{if(it.id=="a15"||it.id=="b21")it.copy(title="Shopping Hours",normalizedTitle="shoppinghours") else it}}},
                start,start+24*hour,start+10*hour,scroll,{_,m->Box(m)},{_,_->},{},{m,p->opened=m.id+p.id},"shopping")
        }}}
        compose.waitUntil(5000){compose.onAllNodesWithText("Shopping Hours").fetchSemanticsNodes().isNotEmpty()};compose.waitForIdle()
        // The first of the two that still comes, on the same axis as the other channel.
        compose.onNodeWithText("Shopping Hours").assertIsDisplayed().assertIsSelected();compose.onNodeWithText("b om 15").assertIsDisplayed()
        assertEquals(left("Shopping Hours"),left("b om 15"),1f)
        compose.onNodeWithContentDescription("Ga naar Shopping Hours om 21:00").performClick();compose.waitForIdle()
        compose.onNodeWithText("Shopping Hours").performClick();assertEquals("bb21",opened)
        compose.onNodeWithContentDescription("Ga naar Shopping Hours om 15:00").assertIsDisplayed()
    }
    @Test fun aLongTimeWithoutHitsIsAFewDotsUntilYouTapThem(){
        val scroll=GuideScroll();val folds=guideFolds(listOf(GuideSpan(start+10*hour,start+11*hour),GuideSpan(start+21*hour,start+22*hour)),start,start+24*hour)
        compose.setContent{StreamTheme{Box(Modifier.size(320.dp,400.dp)){
            GuideTimeline(channels.size,{channels[it].id},{channels[it]},{m->remember(m){day(m.id).map{if(it.id=="a10"||it.id=="b21")it.copy(title="Shopping Hours",normalizedTitle="shoppinghours") else it}}},
                start,start+24*hour,start+10*hour+50*60_000L,scroll,{_,m->Box(m)},{_,_->},{},{_,_->},"shopping",folds)
        }}}
        compose.waitForIdle()
        compose.onNodeWithText("a om 15").assertDoesNotExist()
        compose.onNodeWithText("10 u",useUnmergedTree=true).assertIsDisplayed()
        val place=left("b om 10")
        // One tap in one row, and both rows are filled in from the same place.
        compose.onAllNodesWithContentDescription("Toon 11:15 tot 20:45").assertCountEquals(2)[0].performClick();compose.waitForIdle()
        compose.onAllNodesWithContentDescription("Toon 11:15 tot 20:45").assertCountEquals(0)
        assertEquals(left("a om 12"),left("b om 12"),1f)
        assertEquals("What you looked at stays put",place,left("b om 10"),1f)
    }
    @Test fun aChannelFoundByNameStaysAsItIs(){
        compose.setContent{StreamTheme{Box(Modifier.size(392.dp,400.dp)){
            GuideTimeline(1,{channels[it].id},{channels[it]},{remember{day("a")}},start,start+24*hour,start+20*hour,remember{GuideScroll()},{_,m->Box(m)},{_,_->},{},{_,_->},"een")
        }}}
        compose.onNodeWithText("a om 20").assertIsDisplayed();compose.onNodeWithContentDescription("Ga naar",substring=true).assertDoesNotExist()
    }
    @Test fun loadingAndMissingKeepTheirPlace(){
        compose.mainClock.autoAdvance=false
        guide(start+20*hour){m->if(m.id=="a")null else emptyList()}
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithContentDescription("Laden…").assertExists();compose.onNodeWithText("Geen informatie").assertHasNoClickAction()
    }
    @Test fun aProgrammeOfLaterDoesNotLookPlayable(){
        val p=day("a")[21];var now by mutableStateOf(start+20*hour);var next:String?=null
        compose.setContent{StreamTheme{GuideProgrammeContent(channels[0],p,now,ProgrammeDetails(subTitle="De storm",episodes=listOf(GuideNumber("xmltv_ns","1.3."))),listOf(day("a")[22]),{Box(it)},{_,m->Box(m)},{},{next=it.title},{})}}
        compose.onNodeWithText("Begint om 21:00").assertExists();compose.onNodeWithText("Kijk live").assertDoesNotExist();compose.onNodeWithText("Kijk nu naar Eén").assertHasClickAction()
        compose.onNodeWithText("De tv-gids van je bron geeft geen beschrijving.").assertExists()
        compose.onNodeWithText("S2 · A4 · De storm").assertExists()
        compose.onNodeWithText("a om 22").performScrollTo().performClick();assertEquals("a om 22",next)
        compose.runOnIdle{now=start+21*hour+30*60_000L}
        compose.onNodeWithText("Kijk live").assertExists();compose.onNodeWithText("Nog 30 min").assertExists()
    }
    @Test fun theSwitchChoosesAViewAndManagesGroups(){
        var view by mutableStateOf(TvView.CHANNELS);var managed:String?=null
        val sources=listOf("een","twee").map{Source(it,it,"https://example.test/$it")}
        compose.setContent{StreamTheme{TvViewToggle(view,{view=it},sources){managed=it.id}}}
        compose.onNodeWithContentDescription("Zenders").assertIsSelected();compose.onNodeWithContentDescription("Tv-gids").assertIsNotSelected().performClick()
        compose.onNodeWithContentDescription("Tv-gids").assertIsSelected();assertEquals(TvView.GUIDE,view)
        compose.onNodeWithContentDescription("Meer voor zenders en gids").performClick();compose.onNodeWithText("Groepen beheren · twee").performClick()
        compose.runOnIdle{assertEquals("twee",managed);assertEquals(TvView.GUIDE,view)}
    }
    @Test fun aFilmOfYourOwnStartsAtTheBeginning(){
        val film=Media("f","s","NL | Koraal (2021)",MediaKind.MOVIE,"https://example.test/f.mp4");var played=0;var opened=0
        compose.setContent{StreamTheme{GuideOwnTitle(GuideMatch(film,true),{Box(it)},{played++},{opened++})}}
        compose.onNodeWithText("In je catalogus").assertExists();compose.onNodeWithText("Film · 2021").assertExists()
        compose.onNodeWithText("Kijk vanaf het begin").performClick();compose.onNodeWithText("Koraal").performClick()
        compose.runOnIdle{assertEquals(1,played);assertEquals(1,opened)}
    }
    @Test fun aProgrammeOfYourOwnHasASign(){
        compose.setContent{StreamTheme{Box(Modifier.size(392.dp,400.dp)){
            GuideTimeline(1,{channels[it].id},{channels[it]},{remember{day("a")}},start,start+24*hour,start+20*hour,remember{GuideScroll()},{_,m->Box(m)},{_,_->},{},{_,_->}){mapOf("a20" to GuideMatch(channels[0],true))}
        }}}
        compose.onAllNodesWithContentDescription("Ook in je catalogus",useUnmergedTree=true).assertCountEquals(1)
    }
}
