package mihon.core.archive

import java.io.Closeable
import java.io.InputStream

expect class ArchiveReader : Closeable {
    fun <T> useEntries(block: (Sequence<ArchiveEntry>) -> T): T
    fun getInputStream(entryName: String): InputStream?
    override fun close()
}
