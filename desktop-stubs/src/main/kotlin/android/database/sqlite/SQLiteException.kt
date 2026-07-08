package android.database.sqlite

import java.lang.RuntimeException

open class SQLiteException : RuntimeException {
    constructor() : super()
    constructor(message: String?) : super(message)
    constructor(message: String?, cause: Throwable?) : super(message, cause)
}
