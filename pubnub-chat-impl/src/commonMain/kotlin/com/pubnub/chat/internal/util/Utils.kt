package com.pubnub.chat.internal.util

import co.touchlab.kermit.Logger
import com.pubnub.api.PubNubException
import com.pubnub.api.models.consumer.history.PNFetchMessageItem
import com.pubnub.api.models.consumer.history.PNFetchMessagesResult
import com.pubnub.api.v2.callbacks.Result
import com.pubnub.api.v2.subscriptions.Subscription
import com.pubnub.chat.internal.HTTP_ERROR_404
import com.pubnub.kmp.PNFuture
import com.pubnub.kmp.catch
import com.pubnub.kmp.remember
import com.pubnub.kmp.then
import kotlinx.atomicfu.atomic

internal expect fun urlDecode(encoded: String): String

internal val PNFetchMessagesResult.channelsUrlDecoded: Map<String, List<PNFetchMessageItem>>
    get() = channels.mapKeys {
        urlDecode(
            it.key
        )
    }

inline fun PubNubException.logErrorAndReturnException(log: Logger): PubNubException = this.apply {
    log.e(throwable = this) { this.message.orEmpty() }
}

inline fun PubNubException.logWarnAndReturnException(log: Logger): PubNubException = this.apply {
    log.w(throwable = this) { this.message.orEmpty() }
}

inline fun Logger.pnError(message: String): Nothing = throw PubNubException(message).logErrorAndReturnException(this)

inline fun Logger.logErrorAndReturnException(message: String): PubNubException {
    return PubNubException(message).logErrorAndReturnException(this)
}

/**
 * Escapes a raw value for safe embedding inside a single-quoted App Context filter string literal,
 * e.g. `name LIKE '<value>*'`.
 *
 * Escapes backslash (`\` -> `\\`) first, then single quote (`'` -> `\'`), so user-supplied text cannot
 * break out of the quoted literal and inject arbitrary filter syntax. The LIKE wildcard `*` is intentionally
 * left untouched so a `*` typed by the user still acts as a wildcard.
 *
 * Note: PubNub's filter language uses backslash-escaping (not SQL-style `''` doubling). The `\'` escape is
 * confirmed against a live App Context endpoint by ChatIntegrationTest.
 */
internal fun escapeAppContextFilterValue(value: String): String =
    value
        .replace("\\", "\\\\")
        .replace("'", "\\'")

internal fun <T> PNFuture<T>.nullOn404() = catch {
    if (it is PubNubException && it.statusCode == HTTP_ERROR_404) {
        Result.success(null)
    } else {
        Result.failure(it)
    }
}

internal fun <T> PNFuture<T>.subscribeToPresence(
    onSnapshot: (T) -> Unit,
    subscribe: () -> Subscription
): AutoCloseable {
    val closed = atomic(false)
    val pending = then { snapshot ->
        if (!closed.value) {
            onSnapshot(snapshot)
        }
        if (closed.value) {
            null
        } else {
            subscribe()
        }
    }.remember()

    return AutoCloseable {
        if (!closed.getAndSet(true)) {
            pending.async { result -> result.onSuccess { it?.close() } }
        }
    }
}
