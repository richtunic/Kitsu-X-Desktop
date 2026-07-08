package app

import java.io.File

object BundledVideoEngine {
    private const val LIBVLC_DIR_PROPERTY = "kitsux.libvlc.dir"
    private const val LIBVLC_DIR_ENV = "KITSUX_LIBVLC_DIR"

    fun configure() {
        val libDir = candidateDirs().firstOrNull(::containsLibVlc) ?: return
        prependSystemPath("jna.library.path", libDir.absolutePath)

        val pluginDir = listOf(
            File(libDir, "plugins"),
            File(libDir.parentFile ?: libDir, "plugins"),
        ).firstOrNull { it.isDirectory }

        if (pluginDir != null) {
            System.setProperty("VLC_PLUGIN_PATH", pluginDir.absolutePath)
        }
    }

    private fun candidateDirs(): List<File> {
        val platform = platformKey()
        val userDir = File(System.getProperty("user.dir")).absoluteFile
        val resourcesDir = System.getProperty("compose.application.resources.dir")
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)

        return buildList {
            System.getProperty(LIBVLC_DIR_PROPERTY)?.takeIf { it.isNotBlank() }?.let { add(File(it)) }
            System.getenv(LIBVLC_DIR_ENV)?.takeIf { it.isNotBlank() }?.let { add(File(it)) }
            resourcesDir?.let { add(File(it, "libvlc/$platform")) }
            add(File(userDir, "libvlc/$platform"))
            add(File(userDir, "desktop-app/src/jvmMain/appResources/libvlc/$platform"))
            add(File(userDir, "desktop-app/src/jvmMain/resources/libvlc/$platform"))
            add(File(userDir, "../Resources/libvlc/$platform"))

            if (System.getProperty("os.name").lowercase().contains("mac")) {
                add(File("/Applications/Kitsu X Desktop.app/Contents/Resources/libvlc/$platform"))
                add(File("/Applications/VLC.app/Contents/MacOS/lib"))
            }
        }.map { runCatching { it.canonicalFile }.getOrDefault(it.absoluteFile) }
            .distinctBy { it.absolutePath }
    }

    private fun platformKey(): String {
        val os = System.getProperty("os.name").lowercase()
        val arch = System.getProperty("os.arch").lowercase()
        val normalizedArch = when {
            arch == "aarch64" || arch == "arm64" -> "aarch64"
            else -> "x64"
        }
        val normalizedOs = when {
            os.contains("mac") || os.contains("darwin") -> "macos"
            os.contains("win") -> "windows"
            else -> "linux"
        }
        return "$normalizedOs-$normalizedArch"
    }

    private fun containsLibVlc(dir: File): Boolean {
        if (!dir.isDirectory) return false
        val names = when {
            System.getProperty("os.name").lowercase().contains("win") -> listOf("libvlc.dll")
            System.getProperty("os.name").lowercase().contains("mac") -> listOf("libvlc.dylib")
            else -> listOf("libvlc.so")
        }
        return names.any { File(dir, it).isFile || File(File(dir, "lib"), it).isFile }
    }

    private fun prependSystemPath(property: String, value: String) {
        val separator = File.pathSeparator
        val existing = System.getProperty(property).orEmpty()
        val paths = existing.split(separator).filter { it.isNotBlank() }
        if (paths.any { it == value }) return
        System.setProperty(property, (listOf(value) + paths).joinToString(separator))
    }
}
