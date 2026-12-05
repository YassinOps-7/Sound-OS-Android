package com.soundos.dave.executor

sealed class ExecutionResult(
    open val success: Boolean,
    open val message: String
) {
    data class Success(
        override val message: String
    ) : ExecutionResult(true, message)

    data class NeedsPermission(
        val permission: PermissionType,
        override val message: String
    ) : ExecutionResult(false, message)

    data class Unsupported(
        override val message: String
    ) : ExecutionResult(false, message)

    data class Failed(
        override val message: String
    ) : ExecutionResult(false, message)
}

enum class PermissionType {
    RECORD_AUDIO,
    POST_NOTIFICATIONS,
    WRITE_SETTINGS,
    ACCESSIBILITY_SERVICE,
    SYSTEM_ALERT_WINDOW
}
