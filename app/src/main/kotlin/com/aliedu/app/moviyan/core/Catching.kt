package com.aliedu.app.moviyan.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

/**
 * [runCatching] that never turns real coroutine cancellation into a failure
 * result, while still treating a request timeout as a normal failure.
 *
 * A cancelled job that swallows its [CancellationException] keeps running and
 * can write a stale "failed" state over the result of the job that replaced it
 * — for example when the viewer types quickly in search or flips episodes.
 * Cancellation must always propagate.
 *
 * A [TimeoutCancellationException] is different: it only cancels the
 * `withTimeout` child, the caller's job is still alive, and the caller wants
 * that mirror to count as "failed" so the remaining providers still answer.
 */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancellation: CancellationException) {
        if (cancellation is TimeoutCancellationException) Result.failure(cancellation)
        else throw cancellation
    } catch (throwable: Throwable) {
        Result.failure(throwable)
    }
