package extensions

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.json.*
import java.io.File

class JvmSharedPreferences(private val file: File) : SharedPreferences {
    private var data = mutableMapOf<String, String>()

    init {
        load()
    }

    private fun load() {
        try {
            if (file.exists()) {
                val json = Json.parseToJsonElement(file.readText()).jsonObject
                json.forEach { (k, v) ->
                    data[k] = v.jsonPrimitive.content
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @Synchronized
    private fun save() {
        try {
            file.parentFile.mkdirs()
            val json = buildJsonObject {
                data.forEach { (k, v) -> put(k, v) }
            }
            file.writeText(Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), json))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun getAll(): Map<String, *>? = data

    override fun getString(key: String?, defValue: String?): String? =
        data[key] ?: defValue

    override fun getStringSet(key: String?, defValues: Set<String>?): Set<String>? =
        data[key]?.split(",")?.toSet() ?: defValues

    override fun getInt(key: String?, defValue: Int): Int =
        data[key]?.toIntOrNull() ?: defValue

    override fun getLong(key: String?, defValue: Long): Long =
        data[key]?.toLongOrNull() ?: defValue

    override fun getFloat(key: String?, defValue: Float): Float =
        data[key]?.toFloatOrNull() ?: defValue

    override fun getBoolean(key: String?, defValue: Boolean): Boolean =
        data[key]?.toBooleanStrictOrNull() ?: defValue

    override fun contains(key: String?): Boolean = data.containsKey(key)

    override fun edit(): SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    inner class Editor : SharedPreferences.Editor {
        private val temp = mutableMapOf<String, String>()
        private var shouldClear = false

        init {
            temp.putAll(data)
        }

        override fun putString(key: String?, value: String?): SharedPreferences.Editor {
            if (key != null && value != null) temp[key] = value
            return this
        }

        override fun putStringSet(key: String?, values: Set<String>?): SharedPreferences.Editor {
            if (key != null && values != null) temp[key] = values.joinToString(",")
            return this
        }

        override fun putInt(key: String?, value: Int): SharedPreferences.Editor {
            if (key != null) temp[key] = value.toString()
            return this
        }

        override fun putLong(key: String?, value: Long): SharedPreferences.Editor {
            if (key != null) temp[key] = value.toString()
            return this
        }

        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor {
            if (key != null) temp[key] = value.toString()
            return this
        }

        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor {
            if (key != null) temp[key] = value.toString()
            return this
        }

        override fun remove(key: String?): SharedPreferences.Editor {
            if (key != null) temp.remove(key)
            return this
        }

        override fun clear(): SharedPreferences.Editor {
            shouldClear = true
            temp.clear()
            return this
        }

        override fun commit(): Boolean {
            synchronized(this@JvmSharedPreferences) {
                if (shouldClear) {
                    data.clear()
                }
                data.putAll(temp)
                save()
            }
            return true
        }

        override fun apply() {
            commit()
        }
    }
}

class JvmApplication : Application() {
    private val prefsDir = File(System.getProperty("user.home"), ".local/share/kitsu-x/shared_prefs")

    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
        val fileName = "${name ?: "default"}.json"
        return JvmSharedPreferences(File(prefsDir, fileName))
    }

    override val cacheDir: File
        get() = File(System.getProperty("user.home"), ".local/share/kitsu-x/cache").also { it.mkdirs() }

    override val filesDir: File
        get() = File(System.getProperty("user.home"), ".local/share/kitsu-x/files").also { it.mkdirs() }
}
