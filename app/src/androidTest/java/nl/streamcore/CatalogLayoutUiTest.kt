package nl.streamcore

import androidx.compose.foundation.layout.Column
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
        compose.onNodeWithText("Lijst").assertIsSelected()
        compose.onNodeWithText("Grid").performClick().assertIsSelected()
        compose.onNodeWithText("Normaal").assertIsSelected()
        compose.onNodeWithText("Compact").performClick().assertIsSelected()
        compose.onNodeWithText("Lijst").performClick().assertIsSelected()
        compose.onNodeWithText("Compact").assertDoesNotExist()
        compose.onNodeWithText("Grid").performClick()
        compose.onNodeWithText("Compact").assertIsSelected()
    }
    @Test fun gridCardKeepsPlaybackAndFavoriteActionsSeparateWithoutArtwork(){
        var plays=0
        var toggles=0
        compose.setContent {
            MaterialTheme {
                MediaGridCard(Media("id","source","Testfilm",MediaKind.MOVIE),null,false,0L,{plays++},{toggles++})
            }
        }
        compose.onNodeWithContentDescription("Favoriet toevoegen").performClick()
        compose.runOnIdle{check(toggles==1 && plays==0)}
        compose.onNodeWithText("Testfilm").performClick()
        compose.runOnIdle{check(plays==1 && toggles==1)}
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
        compose.onNodeWithText("Toegevoegd ↓").assertDoesNotExist()
        compose.onNodeWithContentDescription("Zoekfilters uitklappen").performClick()
        compose.onNodeWithText("Alle groepen").performClick()
        compose.runOnIdle{check(groupOpens==1)}
        compose.onNodeWithText("Toegevoegd ↓").performClick()
        compose.onNodeWithText(BrowseSort.MANUAL.label).performClick()
        compose.onNodeWithText("Handmatig").assertExists()
        compose.onNodeWithContentDescription("Zoekfilters inklappen").performClick()
        compose.onNodeWithText("Alle groepen").assertDoesNotExist()
        compose.onNodeWithText("Handmatig").assertExists()
        compose.onNodeWithContentDescription("Zoekfilters uitklappen").performClick()
        compose.onNodeWithText("Handmatig").performClick()
        compose.onNodeWithText(BrowseSort.MANUAL.label).assertExists()
    }
}
