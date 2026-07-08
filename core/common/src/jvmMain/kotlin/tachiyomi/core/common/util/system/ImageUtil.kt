package tachiyomi.core.common.util.system

import java.io.InputStream

object ImageUtil {
    fun isImage(name: String?, openStream: (() -> InputStream)? = null): Boolean {
        if (name == null) return false
        val extension = name.substringAfterLast('.').lowercase()
        return extension in listOf("jpg", "jpeg", "png", "gif", "webp", "heif", "heic", "avif")
    }
}
