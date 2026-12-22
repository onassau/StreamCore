package nl.streamcore

import nl.streamcore.ipc.ExtrasProviderDescriptor
import org.junit.Assert.*
import org.junit.Test

class TrailerPreferencesTest {
    @Test fun orderingIsStableAndDoesNotInventMissingProviders(){
        val a=ExtrasProviderDescriptor("a","A",true,true)
        val b=ExtrasProviderDescriptor("b","B",false,false)
        val c=ExtrasProviderDescriptor("c","C",true,false)
        assertEquals(listOf(b,a,c),orderedTrailerProviders(listOf("b","uninstalled","a","b"),listOf(a,b,c)))
        assertEquals(listOf(a,b,c),orderedTrailerProviders(emptyList(),listOf(a,b,c)))
    }
}
