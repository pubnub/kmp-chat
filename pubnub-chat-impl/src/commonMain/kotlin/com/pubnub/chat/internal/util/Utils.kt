package com.pubnub.chat.internal.util

import co.touchlab.kermit.Logger
import com.pubnub.api.PubNubException
import com.pubnub.api.models.consumer.history.PNFetchMessageItem
import com.pubnub.api.models.consumer.history.PNFetchMessagesResult
import com.pubnub.api.v2.callbacks.Result
import com.pubnub.chat.internal.HTTP_ERROR_404
import com.pubnub.kmp.PNFuture
import com.pubnub.kmp.catch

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

/**
 * Like [catch], but recovers from a failure with another future, e.g. a retry request.
 */
@Suppress("TooGenericExceptionCaught")
internal fun <T> PNFuture<T>.catchAsync(action: (Exception) -> PNFuture<T>): PNFuture<T> = PNFuture { callback ->
    async { result: Result<T> ->
        result.onSuccess {
            callback.accept(result)
        }.onFailure {
            try {
                action(it).async(callback)
            } catch (e: Exception) {
                callback.accept(Result.failure(e))
            }
        }
    }
}

internal fun <T> PNFuture<T>.nullOn404() = catch {
    if (it is PubNubException && it.statusCode == HTTP_ERROR_404) {
        Result.success(null)
    } else {
        Result.failure(it)
    }
}

/**
 * Builds an App Context equality filter (e.g. `channel.id == 'abc'`) with [value] safely escaped.
 */
internal fun appContextEqualsFilter(field: String, value: String): String =
    "$field == '${escapeAppContextFilterValue(value)}'"
