package com.dsh.musicplayer

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.EOFException
import java.io.IOException
import java.net.SocketTimeoutException
import java.security.cert.CertificateException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

class NetworkRetryPolicyTest {
    @Test
    fun acceptsHttpAndHttpsConnectionFailures() {
        assertTrue(eligible(scheme = "http", errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT))
        assertTrue(eligible(scheme = "HTTPS", errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
    }

    @Test
    fun rejectsLocalFilesAndDecoderErrors() {
        assertFalse(eligible(scheme = "content", errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        assertFalse(eligible(scheme = "file", errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        assertFalse(eligible(scheme = "https", errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED))
        assertFalse(eligible(
            scheme = "https",
            errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            httpStatus = 503,
        ))
    }

    @Test
    fun rejectsPausedOrEmptyPlayback() {
        assertFalse(eligible(playWhenReady = false))
        assertFalse(eligible(hasCurrentMedia = false))
    }

    @Test
    fun rejectsDuplicateRetriesAndEnforcesEightAttemptLimit() {
        assertEquals(8, NetworkRetryPolicy.MAX_ATTEMPTS)
        assertFalse(eligible(hasPendingRetry = true))
        assertFalse(eligible(retryCount = 8))
        assertTrue(eligible(retryCount = 7))
    }

    @Test
    fun usesSpecifiedBoundedBackoffDelays() {
        val expected = listOf(2_000L, 4_000L, 8_000L, 15_000L, 30_000L, 60_000L, 60_000L, 60_000L)
        assertEquals(expected, (1..8).map(NetworkRetryPolicy::delayMillis))
        assertEquals(2_000L, NetworkRetryPolicy.delayMillis(0))
        assertEquals(60_000L, NetworkRetryPolicy.delayMillis(99))
    }

    @Test
    fun retriesTimeoutRateLimitAndServerHttpStatuses() {
        listOf(408, 429, 500, 503, 599).forEach { status ->
            assertTrue("HTTP $status", eligible(
                errorCode = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                httpStatus = status,
            ))
        }
    }

    @Test
    fun rejectsPermanentClientHttpStatusesAndUnknownBadStatus() {
        listOf(401, 403, 404, 410).forEach { status ->
            assertFalse("HTTP $status", eligible(
                errorCode = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                httpStatus = status,
            ))
        }
        assertFalse(eligible(
            errorCode = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            httpStatus = null,
        ))
    }

    @Test
    fun genericIoRequiresConcreteNetworkOrEofCause() {
        assertFalse(eligible(errorCode = PlaybackException.ERROR_CODE_IO_UNSPECIFIED))
        assertTrue(eligible(
            errorCode = PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            cause = IOException("wrapper", EOFException("eof")),
        ))
        assertTrue(eligible(
            errorCode = PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            cause = IOException("wrapper", SocketTimeoutException("timeout")),
        ))
        assertTrue(eligible(errorCode = PlaybackException.ERROR_CODE_IO_UNSPECIFIED, httpStatus = 503))
        assertFalse(eligible(errorCode = PlaybackException.ERROR_CODE_IO_UNSPECIFIED, httpStatus = 404))
    }

    @Test
    fun genericIoRejectsTlsCertificateAndHostnameFailures() {
        assertFalse(eligible(
            errorCode = PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            cause = IOException("http", SSLHandshakeException("certificate validation failed")),
        ))
        assertFalse(eligible(
            errorCode = PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            cause = IOException("http", SSLPeerUnverifiedException("hostname not verified")),
        ))
        assertFalse(eligible(
            errorCode = PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            cause = IOException("http", CertificateException("expired")),
        ))
    }

    @Test
    fun connectionFailureRejectsPermanentTlsCause() {
        assertFalse(eligible(
            errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            cause = IOException("http", SSLHandshakeException("certificate validation failed")),
        ))
        assertFalse(eligible(
            errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            cause = IOException("http", SSLPeerUnverifiedException("hostname not verified")),
        ))
    }

    @Test
    fun retriesBehindLiveWindowOnlyForNetworkMedia() {
        assertTrue(eligible(errorCode = PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW))
        assertFalse(eligible(scheme = "file", errorCode = PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW))
    }

    @Test
    fun onlyContinuousPlayingForSixtySecondsResetsRetryState() {
        assertEquals(60_000L, NetworkRetryPolicy.STABLE_PLAYBACK_RESET_MS)
        assertTrue(NetworkRetryPolicy.shouldResetAfterStablePlayback(
            isPlaying = true,
            sameMedia = true,
            startedAtMs = 10_000L,
            nowMs = 70_000L,
        ))
        assertFalse(NetworkRetryPolicy.shouldResetAfterStablePlayback(
            isPlaying = true,
            sameMedia = true,
            startedAtMs = 10_000L,
            nowMs = 69_999L,
        ))
        assertFalse(NetworkRetryPolicy.shouldResetAfterStablePlayback(
            isPlaying = false,
            sameMedia = true,
            startedAtMs = 10_000L,
            nowMs = 70_000L,
        ))
        assertFalse(NetworkRetryPolicy.shouldResetAfterStablePlayback(
            isPlaying = true,
            sameMedia = false,
            startedAtMs = 10_000L,
            nowMs = 70_000L,
        ))
    }

    private fun eligible(
        scheme: String? = "https",
        playWhenReady: Boolean = true,
        hasCurrentMedia: Boolean = true,
        errorCode: Int = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        retryCount: Int = 0,
        hasPendingRetry: Boolean = false,
        httpStatus: Int? = null,
        cause: Throwable? = null,
    ) = NetworkRetryPolicy.shouldRetry(
        scheme = scheme,
        playWhenReady = playWhenReady,
        hasCurrentMedia = hasCurrentMedia,
        errorCode = errorCode,
        retryCount = retryCount,
        hasPendingRetry = hasPendingRetry,
        httpStatus = httpStatus,
        cause = cause,
    )
}
