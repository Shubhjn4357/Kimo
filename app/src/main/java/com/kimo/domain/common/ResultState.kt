package com.kimo.domain.common

import kotlinx.serialization.Serializable

@Serializable
enum class DomainErrorCode {
    IO_ERROR,
    PERMISSION_DENIED,
    UNSUPPORTED_CODEC,
    CORRUPT_MEDIA,
    MODEL_NOT_INSTALLED,
    CHECKSUM_MISMATCH,
    INSUFFICIENT_STORAGE,
    LOW_MEMORY,
    THERMAL_THROTTLED,
    CANCELLED,
    VALIDATION_FAILED,
    UNKNOWN
}

@Serializable
data class DomainError(
    val code: DomainErrorCode,
    val message: String,
    val recoverable: Boolean = true
)

sealed interface OperationResult<out T> {
    data class Success<T>(val data: T) : OperationResult<T>
    data class Failure(val error: DomainError) : OperationResult<Nothing>
}
