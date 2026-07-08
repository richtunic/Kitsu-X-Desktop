package android.app

import android.content.ContextWrapper
import android.os.Bundle

open class Activity : ContextWrapper(null) {
    open fun onCreate(savedInstanceState: Bundle?) = Unit
    open fun onDestroy() = Unit
    open fun finish() = Unit
}
