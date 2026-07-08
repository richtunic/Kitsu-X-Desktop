package androidx.preference

import android.content.Context
import android.content.SharedPreferences

open class Preference(val context: Context) {
    open var key: String? = null
    open var title: CharSequence? = null
    open var summary: CharSequence? = null
    open var onPreferenceChangeListener: OnPreferenceChangeListener? = null
    open var onPreferenceClickListener: OnPreferenceClickListener? = null
    open var isPersistent: Boolean = true

    // Backing field to avoid JVM clash between Kotlin property setter and setDefaultValue()
    private var mDefaultValue: Any? = null
    open fun getDefaultValue(): Any? = mDefaultValue
    open fun setDefaultValue(defaultValue: Any?) { this.mDefaultValue = defaultValue }

    interface OnPreferenceChangeListener {
        fun onPreferenceChange(preference: Preference, newValue: Any): Boolean
    }

    interface OnPreferenceClickListener {
        fun onPreferenceClick(preference: Preference): Boolean
    }
}

open class PreferenceGroup(context: Context) : Preference(context) {
    private val preferences = mutableListOf<Preference>()

    open fun addPreference(preference: Preference): Boolean {
        preferences.add(preference)
        return true
    }

    open fun removePreference(preference: Preference): Boolean {
        preferences.remove(preference)
        return true
    }

    open fun findPreference(key: CharSequence): Preference? {
        if (this.key == key) return this
        for (pref in preferences) {
            if (pref.key == key) return pref
            if (pref is PreferenceGroup) {
                val found = pref.findPreference(key)
                if (found != null) return found
            }
        }
        return null
    }

    open fun getPreferenceCount(): Int = preferences.size
    open fun getPreference(index: Int): Preference = preferences[index]
    open fun getPreferences(): List<Preference> = preferences
}

open class PreferenceScreen(context: Context) : PreferenceGroup(context)

open class PreferenceCategory(context: Context) : PreferenceGroup(context)

// ── ListPreference ────────────────────────────────────────────────────────
// Use private backing fields for all properties that extensions also set
// via explicit setX() calls, to prevent JVM signature clash.
open class ListPreference(context: Context) : Preference(context) {
    open var entries: Array<CharSequence>? = null
    open var entryValues: Array<CharSequence>? = null

    private var mDialogTitle: CharSequence? = null
    open fun getDialogTitle(): CharSequence? = mDialogTitle
    open fun setDialogTitle(v: CharSequence?) { mDialogTitle = v }

    private var mDialogMessage: CharSequence? = null
    open fun getDialogMessage(): CharSequence? = mDialogMessage
    open fun setDialogMessage(v: CharSequence?) { mDialogMessage = v }

    private var mValue: String? = null
    open fun getValue(): String? = mValue
    open fun setValue(value: String?) { mValue = value }

    open fun findIndexOfValue(v: String?): Int =
        entryValues?.indexOfFirst { it.toString() == v } ?: -1
}

// ── MultiSelectListPreference ─────────────────────────────────────────────
open class MultiSelectListPreference(context: Context) : Preference(context) {
    open var entries: Array<CharSequence>? = null
    open var entryValues: Array<CharSequence>? = null
    // `var values` generates setValues()/getValues() at JVM level — no explicit methods needed
    open var values: Set<String>? = null
}

// ── EditTextPreference ────────────────────────────────────────────────────
open class EditTextPreference(context: Context) : Preference(context) {
    open var text: String? = null

    private var mDialogTitle: CharSequence? = null
    open fun getDialogTitle(): CharSequence? = mDialogTitle
    open fun setDialogTitle(v: CharSequence?) { mDialogTitle = v }

    private var mDialogMessage: CharSequence? = null
    open fun getDialogMessage(): CharSequence? = mDialogMessage
    open fun setDialogMessage(v: CharSequence?) { mDialogMessage = v }

    private var mDialogIcon: Any? = null
    open fun getDialogIcon(): Any? = mDialogIcon
    open fun setDialogIcon(v: Any?) { mDialogIcon = v }

    private var mBindEditTextListener: OnBindEditTextListener? = null
    open fun getOnBindEditTextListener(): OnBindEditTextListener? = mBindEditTextListener
    open fun setOnBindEditTextListener(listener: OnBindEditTextListener?) { mBindEditTextListener = listener }

    open fun setInputType(inputType: Int) { /* no-op on JVM */ }

    interface OnBindEditTextListener {
        fun onBindEditText(editText: Any)
    }
}

// ── TwoStatePreference / CheckBox / Switch ────────────────────────────────
open class TwoStatePreference(context: Context) : Preference(context) {
    open var isChecked: Boolean = false
}

open class CheckBoxPreference(context: Context) : TwoStatePreference(context)

open class SwitchPreferenceCompat(context: Context) : TwoStatePreference(context)

// ── PreferenceManager ─────────────────────────────────────────────────────
open class PreferenceManager(context: Context) {
    open var preferenceDataStore: Any? = null
    open val sharedPreferences: SharedPreferences? = null

    companion object {
        fun setDefaultValues(context: Context, resId: Int, readAgain: Boolean) {}
        fun setDefaultValues(
            context: Context,
            sharedPreferencesName: String,
            sharedPreferencesMode: Int,
            resId: Int,
            readAgain: Boolean
        ) {}
    }
}
