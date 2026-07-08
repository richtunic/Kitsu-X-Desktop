package android.os

open class Message {
    var obj: Any? = null

    companion object {
        fun obtain(): Message = Message()
    }
}
