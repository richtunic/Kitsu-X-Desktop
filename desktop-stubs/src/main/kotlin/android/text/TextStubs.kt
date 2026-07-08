package android.text

interface TextWatcher {
    fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int)
    fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int)
    fun afterTextChanged(s: Editable?)
}

interface Editable : CharSequence

interface Spannable : CharSequence

open class SpannableString(val source: CharSequence) : Spannable {
    override val length: Int get() = source.length
    override fun get(index: Int): Char = source[index]
    override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = source.subSequence(startIndex, endIndex)
}
