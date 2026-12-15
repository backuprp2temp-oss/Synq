package org.sonora.app.core

/** A stable failure surfaced by the native bridge or its JSON envelope. */
class SonoraCoreException(
    message: String,
    cause: Throwable? = null,
    /** The stable machine-readable failure category. */
    val code: String = "unknown",
    /** Whether trying the same operation again may succeed. */
    val retryable: Boolean = false,
) : Exception(message, cause)
