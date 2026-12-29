package nl.streamcore

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LongRunTest{
    @Test fun aRefusalIsNoFailureAndACancellationIsNoRefusal()=runBlocking{
        assertEquals(LongRun.ALLOWED,askLongRun{})
        assertEquals(LongRun.REFUSED,askLongRun{throw IllegalStateException("not allowed")})
        // A cancellation is an IllegalStateException as well.
        try{askLongRun{throw CancellationException()};fail()}catch(_:CancellationException){}
        try{askLongRun{throw SecurityException()};fail()}catch(_:SecurityException){}
    }
}
