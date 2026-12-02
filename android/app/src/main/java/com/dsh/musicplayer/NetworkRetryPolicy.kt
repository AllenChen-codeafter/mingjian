package com.dsh.musicplayer

import androidx.media3.common.PlaybackException
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

internal object NetworkRetryPolicy {
    const val MAX_ATTEMPTS = 8
    const val STABLE_PLAYBACK_RESET_MS = 60_000L
    private val delaysMillis = longArrayOf(2_000, 4_000, 8_000, 15_000, 30_000, 60_000, 60_000, 60_000)

    fun shouldRetry(
        scheme: String?,
        playWhenReady: Boolean,
        hasCurrentMedia: Boolean,
        errorCode: Int,
        retryCount: Int,
        hasPendingRetry: Boolean,
        httpStatus: Int? = null,
        cause: Throwable? = null,
    ): Boolean {
        if (!playWhenReady || !hasCurrentMedia || hasPendingRetry || retryCount >= MAX_ATTEMPTS) {
            return false
        }
        if (!scheme.equals("http", ignoreCase = true) &&
            !scheme.equals("https", ignoreCase = true)
        ) return false
        return when (errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> {
                generateSequence(cause) { it.cause }.take(16).none(::isPermanentTlsFailure)
            }
            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> true
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> {
                httpStatus?.let(::isRetryableHttpStatus) ?: hasRecoverableNetworkCause(cause)
            }
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> {
                httpStatus?.let(::isRetryableHttpStatus) == true
            }
            else -> false
        }
    }

    fun hasRecoverableNetworkCause(error: Throwable?): Boolean {
        val causes = generateSequence(error) { it.cause }.take(16).toList()
        if (causes.any(::isPermanentTlsFailure)) return false
        return causes.any { cause ->
            when (cause) {
                is EOFException,
                is SocketTimeoutException,
                is ConnectException,
                is NoRouteToHostException,
                is UnknownHostException,
                is SocketException -> true
                is IOException -> cause.message?.lowercase().let { message ->
                    message != null && listOf(
                        "unexpected end of stream",
                        "connection reset",
                        "connection refused",
                        "broken pipe",
                        "network is unreachable",
                        "failed to connect",
                        "connection timed out",
                    ).any { message.contains(it) }
                }
                else -> false
            }
        }
    }

    fun shouldResetAfterStablePlayback(
        isPlaying: Boolean,
        sameMedia: Boolean,
        startedAtMs: Long,
        nowMs: Long,
    ): Boolean = isPlaying && sameMedia && nowMs - startedAtMs >= STABLE_PLAYBACK_RESET_MS

    fun delayMillis(attempt: Int): Long = delaysMillis[attempt.coerceIn(1, MAX_ATTEMPTS) - 1]

    private fun isRetryableHttpStatus(status: Int): Boolean =
        status == 408 || status == 429 || status in 500..599

    private fun isPermanentTlsFailure(cause: Throwable): Boolean {
        if (cause is SSLHandshakeException ||
            cause is SSLPeerUnverifiedException ||
            cause is CertificateException
        ) return true
        if (cause !is SSLException) return false
        val message = cause.message?.lowercase().orEmpty()
        return listOf("hostname", "certificate", "certpath", "trust anchor").any(message::contains)
    }
}
