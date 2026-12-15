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
}
