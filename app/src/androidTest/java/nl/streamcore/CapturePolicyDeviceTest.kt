package nl.streamcore

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CapturePolicyDeviceTest {
    @Test fun secureDefaultOwnerOptInAndProfileIsolation(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val policyId="capture-test-"+UUID.randomUUID()
        val profileId="profiles-test-"+UUID.randomUUID()
        try{
            val profiles=LocalProfiles(context,profileId)
            val policy=CapturePolicy(context,policyId,profileId)
            assertFalse(policy.allowed())
            policy.setAllowed(true)
            assertTrue(CapturePolicy(context,policyId,profileId).allowed())
            val guest=profiles.save(ProfileContext.LOCAL,null,"Guest",false).profiles.first{!it.owner}
            profiles.select(ProfileContext.LOCAL,guest.context)
            assertFalse(policy.allowed())
            assertTrue(runCatching{policy.setAllowed(true)}.isFailure)
            profiles.select(guest.context,ProfileContext.LOCAL)
            assertTrue(policy.allowed())
            policy.setAllowed(false)
            assertFalse(policy.allowed())
        }finally{
            context.deleteSharedPreferences(policyId)
            context.deleteSharedPreferences(profileId)
        }
    }
}
