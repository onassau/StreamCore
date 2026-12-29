package nl.streamcore

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogLayoutUiTest {
    @get:Rule val compose=createComposeRule()
    @Test fun layoutAndDensityControlsAreIndependentOfSortAndFilters(){
        compose.setContent {
            var choice by remember{mutableStateOf(BrowseChoice(group="NL",sort=BrowseSort.MANUAL,favorites=true))}
            MaterialTheme{Column{CatalogDisplayControls(choice,100000){next->
                check(next.group=="NL" && next.sort==BrowseSort.MANUAL && next.favorites)
                choice=next
            }}}
        }
        compose.onNodeWithContentDescription("Kleine lijst").assertIsSelected()
        compose.onNodeWithContentDescription("Grote lijst").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Groot grid").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Klein grid").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Kleine lijst").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Klein grid").assertIsNotSelected()
        compose.onNodeWithContentDescription("Grote lijst").assertIsNotSelected()
        compose.onNodeWithContentDescription("Groot grid").assertIsNotSelected()
    }
    @Test fun gridCardKeepsPlaybackAndFavoriteActionsSeparateWithoutArtwork(){
        var plays=0
        var toggles=0
        compose.setContent {
            MaterialTheme {
                MediaGridCard(Media("id","source","NL │ Testfilm (2025)",MediaKind.MOVIE,group="NL | Films"),null,false,0L,{plays++},{toggles++})
            }
        }
        compose.onNodeWithContentDescription("Favoriet toevoegen").performClick()
        compose.runOnIdle{check(toggles==1 && plays==0)}
        compose.onNodeWithText("NL │ Testfilm (2025)").assertDoesNotExist()
        compose.onNodeWithText("2025").assertExists()
        compose.onNodeWithText("NL | Films").assertDoesNotExist()
        compose.onNodeWithText("Testfilm").performClick()
        compose.runOnIdle{check(plays==1 && toggles==1)}
    }
    @Test fun streamActionsAndMetadataDisclosureAreIndependent(){
        val a=Media("a","source-a","Film (2025)",MediaKind.MOVIE,"https://example.test/a")
        val b=a.copy(id="b",source="source-b")
        var played="";var reviewed=0
        compose.setContent {
            MaterialTheme { Column {
                StreamVersionCard(LocalStreamVersion(a,LocalVersionConfidence.CURRENT),"Bron A",null,play={played="a"},expandedDetails=true)
                StreamVersionCard(LocalStreamVersion(b,LocalVersionConfidence.POSSIBLE),"Bron B",
                    StreamTrackSnapshot(System.currentTimeMillis(),listOf("en"),listOf("nl")),position=1000L,play={played="b"},review={reviewed++},expandedDetails=true)
                DetailSection("Cast"){ androidx.compose.material3.Text("Actor") }
            }}
        }
        compose.onNode(hasText("Audio: Onbekend") and hasTestTag("track-languages-Audio"),useUnmergedTree=true).assertExists()
        compose.onNode(hasText("EN") and hasAnyAncestor(hasTestTag("track-languages-Audio")),useUnmergedTree=true).assertExists()
        compose.onNode(hasText("NL") and hasAnyAncestor(hasTestTag("track-languages-Ondertiteling")),useUnmergedTree=true).assertExists()
        compose.onNodeWithText("Mogelijke match · controleer zelf",substring=true).assertExists()
        compose.onNodeWithContentDescription("Streamopties").performClick()
        compose.onNodeWithText("Match beoordelen / wijzigen").performClick()
        compose.runOnIdle{check(reviewed==1 && played.isEmpty())}
        compose.onNodeWithContentDescription("Afspelen").performClick()
        compose.runOnIdle{check(played=="a")}
        compose.onNodeWithContentDescription("Verder kijken").performClick()
        compose.runOnIdle{check(played=="b")}
        compose.onNodeWithText("Bron A").assertExists()
        compose.onNodeWithText("Bron B").assertExists()
        compose.onNodeWithText("Actor").assertDoesNotExist()
        compose.onNodeWithText("Cast").performClick()
        compose.onNodeWithText("Actor").assertExists()
    }
    @Test fun compactStreamKeepsActionsAndHidesTechnicalDisclosures(){
        val m=Media("a","source-a","Film (2025)",MediaKind.MOVIE,"https://example.test/a")
        val expanded=androidx.compose.runtime.mutableStateOf(false)
        compose.setContent {
            MaterialTheme { Column {
                androidx.compose.material3.TextButton(onClick={expanded.value=!expanded.value}){androidx.compose.material3.Text("Details")}
                StreamVersionCard(LocalStreamVersion(m,LocalVersionConfidence.POSSIBLE),"Bron A",
                    StreamTrackSnapshot(System.currentTimeMillis(),listOf("en"),listOf("nl"),videoCodec="HEVC"),
                    play={},expandedDetails=expanded.value)
            }}
        }
        compose.onNodeWithText("Bron A").assertDoesNotExist()
        compose.onNodeWithText("HEVC").assertExists()
        compose.onNodeWithText("Mogelijke match · controleer zelf",substring=true).assertExists()
        compose.onNode(hasText("EN") and hasAnyAncestor(hasTestTag("track-languages-Audio")),useUnmergedTree=true).assertExists()
        compose.onNodeWithContentDescription("Afspelen").assertExists()
        compose.onNodeWithText("Details").performClick()
        compose.onNodeWithText("Bron A").assertExists()
        compose.onNodeWithText("Mogelijke match · controleer zelf",substring=true).assertExists()
        compose.onNodeWithText("Details").performClick()
        compose.onNodeWithText("Bron A").assertDoesNotExist()
        compose.onNodeWithText("Mogelijke match · controleer zelf",substring=true).assertExists()
    }
    @Test fun audioBadgesOnlyMarkObservedOriginalLanguage(){
        compose.setContent {
            MaterialTheme { Column {
                TrackLanguageBadges("Audio",listOf("es","en","nl"),listOf("nl","en"),"es",false)
                TrackLanguageBadges("Provider",listOf("es"),listOf("es"),"es",true)
                TrackLanguageBadges("Ondertiteling",emptyList(),emptyList(),null,false)
            }}
        }
        compose.onNode(hasText("ES (Origineel)") and hasAnyAncestor(hasTestTag("track-languages-Audio")),useUnmergedTree=true).assertExists()
        compose.onNode(hasText("NL") and hasAnyAncestor(hasTestTag("track-languages-Audio")),useUnmergedTree=true).assertExists()
        compose.onNode(hasText("EN") and hasAnyAncestor(hasTestTag("track-languages-Audio")),useUnmergedTree=true).assertExists()
        compose.onNode(hasText("ES") and hasAnyAncestor(hasTestTag("track-languages-Provider")),useUnmergedTree=true).assertExists()
        compose.onNode(hasText("ES (Origineel)") and hasAnyAncestor(hasTestTag("track-languages-Provider")),useUnmergedTree=true).assertDoesNotExist()
        compose.onNode(hasText("Ondertiteling: Geen waargenomen") and hasTestTag("track-languages-Ondertiteling"),useUnmergedTree=true).assertExists()
    }
    @Test fun posterProgressDoesNotIncreaseCardDimensions(){
        compose.setContent {
            MaterialTheme{
                PosterWithProgress(Modifier.size(60.dp,90.dp).testTag("poster"),0.4f){Box(it)}
            }
        }
        compose.onNodeWithTag("poster").assertWidthIsEqualTo(60.dp).assertHeightIsEqualTo(90.dp)
    }
    @Test fun regionPickerBulkToggleAndExpansion(){
        compose.setContent {
            var choice by remember{mutableStateOf(BrowseChoice())}
            MaterialTheme {
                RegionGroupPicker(listOf(BrowseGroup("NL","NL | Films",5),BrowseGroup("DE","DE | Films",8)),choice,{choice=it},{})
            }
        }
        compose.onNodeWithText("NL | Films").assertDoesNotExist()
        compose.onNodeWithText(countryLabel("NL")).performClick()
        compose.onNodeWithText("NL | Films").assertExists()
        compose.onNodeWithContentDescription("Deselecteer "+countryLabel("NL")).performClick()
        compose.onNodeWithContentDescription("Selecteer "+countryLabel("NL")).assertExists()
        compose.onNodeWithContentDescription("Alle landen aan/uit").performClick()
        compose.onNodeWithContentDescription("Deselecteer "+countryLabel("NL")).assertExists()
        compose.onNodeWithContentDescription("Alle landen aan/uit").performClick()
        compose.onNodeWithContentDescription("Selecteer "+countryLabel("NL")).assertExists()
        compose.onNodeWithContentDescription("Selecteer "+countryLabel("DE")).assertExists()
    }
    @Test fun sourcePanelStartsCollapsedAndPreservesFilters(){
        compose.setContent {
            var selected by remember{mutableStateOf("")}
            var favorites by remember{mutableStateOf(false)}
            var query by remember{mutableStateOf("")}
            MaterialTheme {
                CatalogSearchPanel(query,{query=it},"Zoeken",
                    listOf(Source(id="s",name="Testprovider",url="https://example.test")),selected,{selected=it},
                    favorites,{favorites=it})
            }
        }
        compose.onNodeWithText("Alle bronnen").assertDoesNotExist()
        compose.onNodeWithText("Favorieten").assertDoesNotExist()
        compose.onNodeWithContentDescription("Zoekfilters uitklappen").performClick()
        compose.onNodeWithText("Testprovider").performClick().assertIsSelected()
        compose.onNodeWithText("Favorieten").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Zoekfilters inklappen").performClick()
        compose.onNodeWithText("Testprovider · Favorieten").assertExists()
        compose.onNodeWithText("Favorieten").assertDoesNotExist()
        compose.onNodeWithContentDescription("Zoekfilters uitklappen").performClick()
        compose.onNodeWithText("Testprovider").assertIsSelected()
        compose.onNodeWithText("Favorieten").assertIsSelected()
    }
    @Test fun clearSearchUsesSameStateAndPreservesSelectedSourceAndFilters(){
        compose.setContent {
            var query by remember{mutableStateOf("Potter")}
            MaterialTheme {
                CatalogSearchPanel(query,{query=it},"Zoeken",
                    listOf(Source(id="s",name="Testprovider",url="https://example.test")),"s",{},
                    favorites=true,onFavorites={})
            }
        }
        compose.onNodeWithText("Potter").assertExists()
        compose.onNodeWithContentDescription("Zoekopdracht wissen").performClick()
        compose.onNodeWithText("Potter").assertDoesNotExist()
        compose.onNodeWithContentDescription("Zoekopdracht wissen").assertDoesNotExist()
        compose.onNodeWithText("Testprovider · Favorieten").assertExists()
        compose.onNode(hasSetTextAction()).performTextInput("Conan")
        compose.onNodeWithContentDescription("Zoekopdracht wissen").assertExists()
        compose.onNodeWithContentDescription("Zoekopdracht wissen").performClick()
        compose.onNodeWithText("Conan").assertDoesNotExist()
    }
    @Test fun catalogManagerActionsAreOnlyInSettingsMenu(){
        var reset=0
        var order=0
        var help=0
        compose.setContent {
            MaterialTheme { CatalogManagerSettings({reset++},{order++},{help++}) }
        }
        compose.onNodeWithText("Zichtbaarheid en landen herstellen").assertDoesNotExist()
        compose.onNodeWithText("Handmatige volgorde herstellen").assertDoesNotExist()
        compose.onNodeWithText("Uitleg").assertDoesNotExist()
        compose.onNodeWithContentDescription("Catalogusinstellingen").performClick()
        compose.onNodeWithText("Zichtbaarheid en landen herstellen").performClick()
        compose.runOnIdle{check(reset==1&&order==0&&help==0)}
        compose.onNodeWithContentDescription("Catalogusinstellingen").performClick()
        compose.onNodeWithText("Handmatige volgorde herstellen").performClick()
        compose.runOnIdle{check(reset==1&&order==1&&help==0)}
        compose.onNodeWithContentDescription("Catalogusinstellingen").performClick()
        compose.onNodeWithText("Uitleg").performClick()
        compose.runOnIdle{check(reset==1&&order==1&&help==1)}
    }
    @Test fun fineTunePanelAlsoContainsGroupAndSortControls(){
        var groupOpens=0
        compose.setContent {
            var choice by remember{mutableStateOf(BrowseChoice())}
            MaterialTheme {
                CatalogSearchPanel("",{},"Zoeken",emptyList(),"",{},
                    additionalSummary=catalogFilterSummary(choice)){
                    CatalogGroupSortControls(choice,{groupOpens++},{choice=choice.copy(sort=it)})
                }
            }
        }
        compose.onNodeWithText("Alle groepen").assertDoesNotExist()
        compose.onNodeWithText(BrowseSort.ADDED_NEW.label).assertDoesNotExist()
        compose.onNodeWithContentDescription("Zoekfilters uitklappen").performClick()
        compose.onNodeWithText("Alle groepen").performClick()
        compose.runOnIdle{check(groupOpens==1)}
        compose.onNodeWithText(BrowseSort.ADDED_NEW.label).performClick()
        compose.onNodeWithText(BrowseSort.MANUAL.label).performClick()
        compose.onNodeWithText("Handmatig").assertExists()
        compose.onNodeWithContentDescription("Zoekfilters inklappen").performClick()
        compose.onNodeWithText("Alle groepen").assertDoesNotExist()
        compose.onNodeWithText("Handmatig").assertExists()
        compose.onNodeWithContentDescription("Zoekfilters uitklappen").performClick()
        compose.onNodeWithText("Handmatig").performClick()
        compose.onNodeWithText(BrowseSort.MANUAL.label).assertExists()
    }
    @Test fun seasonTabsShowOneSeasonAtATime(){
        val episodes=listOf(
            Media("1","source","Lost S01E01",MediaKind.EPISODE),
            Media("2","source","Lost 1x02",MediaKind.EPISODE),
            Media("3","source","Lost Season 2 Episode 1",MediaKind.EPISODE)
        )
        compose.setContent {
            MaterialTheme { SeasonEpisodeList("source:lost",episodes,false){androidx.compose.material3.Text(it.title)} }
        }
        compose.onNodeWithText("Lost S01E01").assertExists()
        compose.onNodeWithText("Lost Season 2 Episode 1").assertDoesNotExist()
        compose.onNodeWithText("2 afleveringen").assertExists()
        compose.onNodeWithText("Seizoen 2").performClick()
        compose.onNodeWithText("Lost Season 2 Episode 1").assertExists()
        compose.onNodeWithText("Lost S01E01").assertDoesNotExist()
        compose.onNodeWithText("Seizoen 1").performClick()
        compose.onNodeWithText("Lost 1x02").assertExists()
    }
    @Test fun epgGroupSelectionCanUseTheCollapsedFineTunePanel(){
        compose.setContent {
            var choice by remember{mutableStateOf(BrowseChoice())}
            var picker by remember{mutableStateOf(false)}
            MaterialTheme {
                CatalogSearchPanel("",{},"Zender of programma zoeken",emptyList(),"",{},
                    additionalSummary=catalogFilterSummary(choice)){
                    CatalogGroupControl(choice){picker=true}
                }
                if(picker)RegionGroupPicker(listOf(BrowseGroup("NL","NL | TV",5),BrowseGroup("DE","DE | TV",8)),
                    choice,{choice=it},{picker=false})
            }
        }
        compose.onNodeWithText("Alle groepen").assertDoesNotExist()
        compose.onNodeWithContentDescription("Zoekfilters uitklappen").performClick()
        compose.onNodeWithText("Alle groepen").performClick()
        compose.onNodeWithContentDescription("Deselecteer "+countryLabel("DE")).performClick()
        compose.onNodeWithText("Gereed").performClick()
        compose.onNodeWithText("Landenfilter · 1 uit").assertExists()
        compose.onNodeWithContentDescription("Zoekfilters inklappen").performClick()
        compose.onNodeWithText("1 landen uit").assertExists()
    }

    @Test fun tvMenuAndLayoutControlsAreIndependent(){
        compose.setContent {
            var choice by remember{mutableStateOf(BrowseChoice())}
            var open by remember{mutableStateOf(false)}
            MaterialTheme{Column{
                CatalogDisplayControls(choice,7,open,{open=!open}){choice=it}
                if(open)androidx.compose.material3.Text("TV menu zichtbaar")
            }}
        }
        compose.onNodeWithText("Menu").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Groot grid").performClick().assertIsSelected()
        compose.onNodeWithText("TV menu zichtbaar").assertExists()
        compose.onNodeWithText("Menu").performClick().assertIsNotSelected()
        compose.onNodeWithContentDescription("Groot grid").assertIsSelected()
    }
    @Test fun immersiveHeaderDisplaysCachedBackdropOnlyInFullMode(){
        val bitmap=android.graphics.Bitmap.createBitmap(96,54,android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.BLUE)
        val output=java.io.ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output);bitmap.recycle()
        val encoded=android.util.Base64.encodeToString(output.toByteArray(),android.util.Base64.NO_WRAP)
        val media=Media("a","s","Film (2025)",MediaKind.MOVIE)
        val visual=MetadataVisual(MetadataRecord("Example","x","Film","MOVIE",2025,"",7.3,12400,
            details=MetadataDetails(backdropBase64=encoded)),null)
        val compact=mutableStateOf(false)
        compose.setContent{MaterialTheme{ImmersiveDetailsHeader(media,null,visual,compact.value)}}
        compose.waitUntil(5000){compose.onAllNodesWithContentDescription("Achtergrondillustratie").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("/10",substring=true).assertExists()
        compose.runOnIdle{compact.value=true}
        compose.onNodeWithContentDescription("Achtergrondillustratie").assertDoesNotExist()
        compose.onNodeWithText("Film").assertExists()
    }
}
