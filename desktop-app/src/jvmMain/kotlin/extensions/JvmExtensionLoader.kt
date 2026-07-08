package extensions

import android.app.Application
import android.content.Context
import com.googlecode.dex2jar.tools.Dex2jarCmd
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.AnimeSourceFactory
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.SourceFactory
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.lang.reflect.Modifier
import java.net.URLClassLoader
import java.util.jar.JarFile

object JvmExtensionLoader {

    private val baseDir = File(System.getProperty("user.home"), ".local/share/kitsu-x")
    private val jarDir = File(baseDir, "extensions-jar").also { it.mkdirs() }

    // In-memory cache of loaded sources
    private val loadedAnimeSources = mutableMapOf<String, List<AnimeSource>>()
    private val loadedMangaSources = mutableMapOf<String, List<MangaSource>>()

    val isLoaded = kotlinx.coroutines.flow.MutableStateFlow(false)

    fun getAnimeSources(pkg: String): List<AnimeSource> = loadedAnimeSources[pkg] ?: emptyList()
    fun getMangaSources(pkg: String): List<MangaSource> = loadedMangaSources[pkg] ?: emptyList()

    fun getAllAnimeSources(): List<AnimeSource> = loadedAnimeSources.values.flatten()
    fun getAllMangaSources(): List<MangaSource> = loadedMangaSources.values.flatten()

    @Synchronized
    fun unloadExtension(pkg: String) {
        loadedAnimeSources.remove(pkg)
        loadedMangaSources.remove(pkg)
        isLoaded.value = !isLoaded.value
    }

    fun getAnimeSourcePackage(sourceId: Long): String? {
        return loadedAnimeSources.entries.firstOrNull { (_, sources) ->
            sources.any { it.id == sourceId }
        }?.key
    }

    fun getMangaSourcePackage(sourceId: Long): String? {
        return loadedMangaSources.entries.firstOrNull { (_, sources) ->
            sources.any { it.id == sourceId }
        }?.key
    }

    /**
     * Loads the APK extension by converting it to a JAR first, scanning for source/factory classes,
     * and instantiating them.
     */
    @Synchronized
    fun loadExtension(pkg: String, apkFile: File): Boolean {
        try {
            val jarFile = File(jarDir, "$pkg.jar")

            // Convert APK to JAR if not exists or if APK is newer
            if (!jarFile.exists() || apkFile.lastModified() > jarFile.lastModified()) {
                println("Converting APK to JAR for $pkg...")
                jarFile.delete()
                
                // Run dex2jar programmatically via reflection on BaseCmd.doMain
                val cmd = Dex2jarCmd()
                val method = com.googlecode.dex2jar.tools.BaseCmd::class.java.getDeclaredMethod("doMain", Array<String>::class.java)
                method.isAccessible = true
                method.invoke(cmd, arrayOf("-f", "-o", jarFile.absolutePath, apkFile.absolutePath))
                
                if (!jarFile.exists()) {
                    println("Failed to convert APK to JAR for $pkg: output JAR not created.")
                    return false
                }
            }

            // Load classes from JAR with custom bytecode rewriter to fix getZERO_UwyO8pc -> getZERO-UwyO8pc signature mismatch
            val urls = arrayOf(jarFile.toURI().toURL())
            val parentLoader = this::class.java.classLoader
            val classLoader = object : URLClassLoader(urls, parentLoader) {
                override fun findClass(name: String): Class<*> {
                    try {
                        val path = name.replace('.', '/') + ".class"
                        val res = findResource(path)
                        if (res != null) {
                            val bytes = res.openStream().use { it.readBytes() }
                            val modifiedBytes = rewriteBytes(bytes)
                            return defineClass(name, modifiedBytes, 0, modifiedBytes.size)
                        }
                    } catch (e: Throwable) {
                        // Ignored: fallback to standard URLClassLoader findClass
                    }
                    return super.findClass(name)
                }
            }

            val animeSources = mutableListOf<AnimeSource>()
            val mangaSources = mutableListOf<MangaSource>()

            val appContext = Injekt.get<Application>()

            JarFile(jarFile).use { jar ->
                val entries = jar.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.name.endsWith(".class")) {
                        val className = entry.name
                            .removeSuffix(".class")
                            .replace('/', '.')
                        
                        // Avoid loading external library classes inside APK
                        if (!className.startsWith("eu.kanade") && !className.startsWith("tachiyomi")) {
                            continue
                        }

                        try {
                            val clazz = classLoader.loadClass(className)

                            // Check and instantiate
                            if (clazz.isInterface || Modifier.isAbstract(clazz.modifiers)) {
                                continue
                            }

                            if (SourceFactory::class.java.isAssignableFrom(clazz)) {
                                val factory = instantiateClass(clazz, appContext) as SourceFactory
                                mangaSources.addAll(factory.createSources())
                            } else if (AnimeSourceFactory::class.java.isAssignableFrom(clazz)) {
                                val factory = instantiateClass(clazz, appContext) as AnimeSourceFactory
                                animeSources.addAll(factory.createSources())
                            } else if (MangaSource::class.java.isAssignableFrom(clazz)) {
                                val source = instantiateClass(clazz, appContext) as MangaSource
                                mangaSources.add(source)
                            } else if (AnimeSource::class.java.isAssignableFrom(clazz)) {
                                val source = instantiateClass(clazz, appContext) as AnimeSource
                                animeSources.add(source)
                            }
                        } catch (e: Throwable) {
                            println("Error loading class $className in $pkg: ${e.message}")
                            e.printStackTrace()
                        }
                    }
                }
            }

            if (animeSources.isNotEmpty()) {
                val uniqueAnimeSources = animeSources.distinctBy { it.id }
                loadedAnimeSources[pkg] = uniqueAnimeSources
                println("Loaded ${uniqueAnimeSources.size} AnimeSource(s) from $pkg")
            }
            if (mangaSources.isNotEmpty()) {
                val uniqueMangaSources = mangaSources.distinctBy { it.id }
                loadedMangaSources[pkg] = uniqueMangaSources
                println("Loaded ${uniqueMangaSources.size} MangaSource(s) from $pkg")
            }

            return animeSources.isNotEmpty() || mangaSources.isNotEmpty()

        } catch (e: Exception) {
            println("Failed to load extension $pkg: ${e.message}")
            e.printStackTrace()
            return false
        }
    }

    private fun instantiateClass(clazz: Class<*>, context: Application): Any {
        return try {
            // Prefer constructor taking Context
            val contextCtor = clazz.constructors.firstOrNull { c ->
                c.parameterTypes.size == 1 && Context::class.java.isAssignableFrom(c.parameterTypes[0])
            }
            if (contextCtor != null) {
                contextCtor.newInstance(context)
            } else {
                clazz.getDeclaredConstructor().newInstance()
            }
        } catch (e: Exception) {
            clazz.getDeclaredConstructor().newInstance()
        }
    }

    /**
     * Scans installed extension directories and loads them all
     */
    fun loadInstalledExtensions() {
        val extensionsDir = File(baseDir, "extensions")
        if (!extensionsDir.exists()) return

        val pkgs = extensionsDir.list() ?: return
        for (pkg in pkgs) {
            val dir = File(extensionsDir, pkg)
            if (dir.isDirectory) {
                val apkFile = dir.listFiles()?.firstOrNull { it.extension == "apk" }
                if (apkFile != null) {
                    loadExtension(pkg, apkFile)
                }
            }
        }
        isLoaded.value = true
    }    private fun rewriteBytes(bytes: ByteArray): ByteArray {
        val rules = listOf(
            "_impl" to "-impl",
            "_UwyO8pc" to "-UwyO8pc",
            "_LRDsOJo" to "-LRDsOJo"
        )
        
        for ((targetStr, replacementStr) in rules) {
            val target = targetStr.toByteArray(Charsets.UTF_8)
            val replacement = replacementStr.toByteArray(Charsets.UTF_8)
            if (target.size != replacement.size) continue
            
            var i = 0
            while (i <= bytes.size - target.size) {
                var match = true
                for (j in target.indices) {
                    if (bytes[i + j] != target[j]) {
                        match = false
                        break
                    }
                }
                if (match) {
                    for (j in replacement.indices) {
                        bytes[i + j] = replacement[j]
                    }
                    i += target.size
                } else {
                    i++
                }
            }
        }
        return bytes
    }
}
