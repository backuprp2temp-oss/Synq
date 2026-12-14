package org.sonora.app.core

/** A stable failure surfaced by the native bridge or its JSON envelope. */
class SonoraCoreException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
