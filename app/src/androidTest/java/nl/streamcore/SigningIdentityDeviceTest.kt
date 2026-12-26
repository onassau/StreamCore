package nl.streamcore

import android.os.Process
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import nl.streamcore.ipc.SigningIdentity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Shared by every add-on connection: a caller is one package, with its own user id and current certificate. */
@RunWith(AndroidJUnit4::class)
class SigningIdentityDeviceTest{
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context=instrumentation.targetContext
    /** The test APK is a separate app with its own package and user id. */
    private val other=instrumentation.context.packageName

    @Test fun aUserIdBelongsToExactlyOnePackage(){
        val uid=requireNotNull(SigningIdentity.uid(context,other))
        assertNotEquals(Process.myUid(),uid)
        assertTrue(SigningIdentity.ownsUid(context,other,uid))
        for(wrong in listOf(Process.myUid(),Process.SYSTEM_UID,0,-1,uid+1))assertFalse("uid $wrong",SigningIdentity.ownsUid(context,other,wrong))
        assertFalse(SigningIdentity.ownsUid(context,context.packageName,uid))
        // Several system packages share this user id, so a message cannot be traced to one app.
        assertFalse(SigningIdentity.ownsUid(context,"android",Process.SYSTEM_UID))
    }
    @Test fun aCertificateComesFromTheInstalledAppOnly(){
        assertTrue(requireNotNull(SigningIdentity.fingerprint(context,other)).matches(Regex("[0-9a-f]{64}")))
        assertNotEquals(SigningIdentity.fingerprint(context,other),SigningIdentity.fingerprint(context,"android"))
        assertNull(SigningIdentity.fingerprint(context,"nl.streamcore.not.installed"))
        assertNull(SigningIdentity.uid(context,"nl.streamcore.not.installed"))
    }
}
