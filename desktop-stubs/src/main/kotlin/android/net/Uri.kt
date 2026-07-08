package android.net

class Uri private constructor(private val uriString: String) {
    override fun toString(): String = uriString

    companion object {
        fun parse(uriString: String): Uri = Uri(uriString)
    }
}
