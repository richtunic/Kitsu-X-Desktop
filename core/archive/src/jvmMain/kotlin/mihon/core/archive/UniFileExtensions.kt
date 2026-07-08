package mihon.core.archive

import android.content.Context
import com.hippo.unifile.UniFile

fun UniFile.archiveReader(context: Context): ArchiveReader {
    return ArchiveReader()
}

fun UniFile.epubReader(context: Context): EpubReader {
    return EpubReader(archiveReader(context))
}
