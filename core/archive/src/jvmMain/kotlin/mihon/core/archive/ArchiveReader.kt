package mihon.core.archive

import java.io.Closeable
import java.io.InputStream

actual class ArchiveReader : Closeable {
    actual fun <T> useEntries(block: (Sequence<ArchiveEntry>) -> T): T {
        return block(emptySequence())
    }

    actual fun getInputStream(entryName: String): InputStream? {
        return null
    }

    actual override fun close() {}
}
