package nl.streamcore

import org.junit.Assert.*
import org.junit.Test

class SettingsNavigationTest {
    @Test fun everyPageIsReachableFromAGroup(){
        val listed=SettingsGroup.entries.flatMap{it.pages}.toSet()
        assertEquals(SettingsPageId.entries.toSet()-SettingsPageId.ROOT,listed)
        for(group in SettingsGroup.entries)assertEquals(group.pages.size,group.pages.distinct().size)
    }
    @Test fun otherProfilesNeverSeeDeviceSettings(){
        val visible=SettingsGroup.entries.flatMap{settingsPages(it,owner=false,canResetFilters=true)}
        assertTrue(visible.none{it.owner})
        assertTrue(SettingsPageId.TRAILERS in visible && SettingsPageId.LANGUAGES in visible)
        assertTrue(settingsPages(SettingsGroup.ADDONS,owner=false,canResetFilters=true).isEmpty())
    }
    @Test fun filterResetNeedsACatalogTab(){
        assertFalse(SettingsPageId.RESET_FILTERS in settingsPages(SettingsGroup.APPEARANCE,true,false))
        assertTrue(SettingsPageId.RESET_FILTERS in settingsPages(SettingsGroup.APPEARANCE,true,true))
    }
    @Test fun backLeavesOnePageAndThenTheSettings(){
        val nav=SettingsNavigator();nav.start()
        nav.push(SettingsPageId.ROOT,SettingsPageId.METADATA)
        nav.push(SettingsPageId.ROOT,SettingsPageId.TRAILERS) // Late tap on the page that is sliding away.
        assertEquals(listOf(SettingsPageId.ROOT,SettingsPageId.METADATA),nav.stack)
        nav.push(SettingsPageId.METADATA,SettingsPageId.ADDON_METADATA)
        nav.push(SettingsPageId.ADDON_METADATA,SettingsPageId.METADATA)
        assertEquals(listOf(SettingsPageId.ROOT,SettingsPageId.METADATA),nav.stack)
        nav.back(SettingsPageId.METADATA);nav.back(SettingsPageId.METADATA)
        assertEquals(listOf(SettingsPageId.ROOT),nav.stack)
        nav.back(SettingsPageId.ROOT);assertFalse(nav.open)
    }
    @Test fun directEntryReturnsToTheApp(){
        val nav=SettingsNavigator();nav.start(SettingsPageId.PROFILES)
        nav.back(SettingsPageId.PROFILES);assertFalse(nav.open)
    }
}
