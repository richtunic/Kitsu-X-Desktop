package logcat

enum class LogPriority {
    VERBOSE, DEBUG, INFO, WARN, ERROR, ASSERT
}

inline fun logcat(
    priority: LogPriority = LogPriority.DEBUG,
    message: () -> String
) {
    println("[$priority] ${message()}")
}

inline fun logcat(
    tag: String,
    priority: LogPriority = LogPriority.DEBUG,
    message: () -> String
) {
    println("[$priority] $tag: ${message()}")
}

fun Throwable.asLog(): String {
    return this.stackTraceToString()
}
