package com.splice.app

import com.splice.app.data.db.FailureReason
import com.splice.app.engine.fallback.FallbackHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class FallbackHandlerTest {

    @Test
    fun `fromHttpStatus maps auth, private, rate limit, and server errors`() {
        assertEquals(FailureReason.LOGIN_REQUIRED, FallbackHandler.fromHttpStatus(401, "IG").reason)
        assertEquals(FailureReason.PRIVATE_CONTENT, FallbackHandler.fromHttpStatus(403, "YT").reason)
        assertEquals(FailureReason.RATE_LIMITED, FallbackHandler.fromHttpStatus(429, "TikTok").reason)
        assertEquals(FailureReason.NETWORK_ERROR, FallbackHandler.fromHttpStatus(503, "FB").reason)
        assertEquals(FailureReason.ENDPOINT_CHANGED, FallbackHandler.fromHttpStatus(418, "YT").reason)
    }

    @Test
    fun `fromThrowable handles offline, timeout, and storage full safely`() {
        assertEquals(FailureReason.OFFLINE, FallbackHandler.fromThrowable(UnknownHostException("no host")).reason)
        assertEquals(FailureReason.NETWORK_ERROR, FallbackHandler.fromThrowable(SocketTimeoutException("timeout")).reason)
        assertEquals(FailureReason.STORAGE_FULL, FallbackHandler.fromThrowable(IOException("write failed: ENOSPC")).reason)
    }

    @Test
    fun `unsupported url is non-retryable`() {
        val err = FallbackHandler.unsupported("ftp://bad.host/file")
        assertEquals(FailureReason.UNSUPPORTED_URL, err.reason)
        assertFalse(err.retryable)
    }

    @Test
    fun `storageFull includes MB hint and stays retryable`() {
        val err = FallbackHandler.storageFull(50L * 1024 * 1024, 150L * 1024 * 1024)
        assertEquals(FailureReason.STORAGE_FULL, err.reason)
        assertTrue(err.retryable)
        assertTrue(err.userMessage.contains("50 MB"))
    }
}
