// DataStore.kt

package com.mochyy.mochymusic.utils

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.mochyy.mochymusic.extensions.toEnum
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.properties.ReadOnlyProperty

private val Context.settingsFile: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Volatile private var sealedSettings: SecretPreferences? = null

// the settings store everyone reads and writes, with the secrets in it sealed on disk by the vault
val Context.dataStore: DataStore<Preferences>
    get() = sealedSettings ?: synchronized(SecretPreferences) {
        sealedSettings ?: SecretPreferences(applicationContext.settingsFile).also { sealedSettings = it }
    }

object PreferencesCache {

    private val snapshotState = mutableStateOf(emptyPreferences())
    private val lock = Any()

    // raw prefs last heard from disk plus any local writes still flushing so toggles move on the very next frame
    private var diskPrefs: Preferences = emptyPreferences()
    private val pending = HashMap<Preferences.Key<*>, Pair<Any?, Long>>()
    private var writeSeq = 0L

    @Volatile
    private var plain: Preferences = emptyPreferences()

    @Volatile
    private var warm: Boolean = false

    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val snapshot: State<Preferences> get() = snapshotState

    @Suppress("UNCHECKED_CAST")
    private fun applyPendingLocked(base: Preferences): Preferences {
        if (pending.isEmpty()) return base
        val mutable = base.toMutablePreferences()
        for ((key, entry) in pending) {
            val typedKey = key as Preferences.Key<Any>
            val value = entry.first
            if (value == null) mutable.remove(typedKey) else mutable[typedKey] = value
        }
        return mutable.toPreferences()
    }

    private fun publishLocked(merged: Preferences) {
        plain = merged
        snapshotState.value = merged
    }

    fun start(context: Context, scope: CoroutineScope) {
        val store = context.applicationContext.dataStore
        scope.launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
            store.data.collect { prefs ->
                synchronized(lock) {
                    diskPrefs = prefs
                    warm = true
                    publishLocked(applyPendingLocked(prefs))
                }
            }
        }
    }

    fun current(store: DataStore<Preferences>): Preferences {
        if (warm) return plain
        val prefs = runBlocking(Dispatchers.IO) { store.data.first() }
        synchronized(lock) {
            diskPrefs = prefs
            warm = true
            val merged = applyPendingLocked(prefs)
            publishLocked(merged)
            return merged
        }
    }

    fun <T> set(store: DataStore<Preferences>, key: Preferences.Key<T>, value: T) {
        val ticket = synchronized(lock) {
            if (warm && plain[key] == value) return
            val next = ++writeSeq
            pending[key] = value to next
            publishLocked(applyPendingLocked(if (warm) diskPrefs else plain))
            next
        }
        writeScope.launch {
            // drop intermediate slider writes that a newer drag step already replaced before disk ran
            val stillLatest = synchronized(lock) { pending[key]?.second == ticket }
            if (!stillLatest) return@launch
            var updated: Preferences? = null
            try {
                updated = store.edit { it[key] = value }
            } finally {
                synchronized(lock) {
                    if (pending[key]?.second == ticket) {
                        if (updated != null) {
                            // patch diskPrefs with this committed key so snapshotState cannot
                            // transiently revert before store.data delivers the matching emission
                            val patched = (if (warm) diskPrefs else updated).toMutablePreferences()
                            patched[key] = value
                            diskPrefs = patched.toPreferences()
                            warm = true
                        }
                        pending.remove(key)
                        if (warm) publishLocked(applyPendingLocked(diskPrefs))
                    }
                }
            }
        }
    }
}

operator fun <T> DataStore<Preferences>.get(key: Preferences.Key<T>): T? =
    PreferencesCache.current(this)[key]

fun <T> DataStore<Preferences>.get(
    key: Preferences.Key<T>,
    defaultValue: T,
): T = PreferencesCache.current(this)[key] ?: defaultValue

fun <T> preference(
    context: Context,
    key: Preferences.Key<T>,
    defaultValue: T,
) = ReadOnlyProperty<Any?, T> { _, _ -> context.dataStore[key] ?: defaultValue }

inline fun <reified T : Enum<T>> enumPreference(
    context: Context,
    key: Preferences.Key<String>,
    defaultValue: T,
) = ReadOnlyProperty<Any?, T> { _, _ -> context.dataStore[key].toEnum(defaultValue) }

@Composable
fun <T> rememberPreference(
    key: Preferences.Key<T>,
    defaultValue: T,
): MutableState<T> {
    val store = LocalContext.current.applicationContext.dataStore

    PreferencesCache.current(store)

    val valueState = remember(key, defaultValue) {
        derivedStateOf { PreferencesCache.snapshot.value[key] ?: defaultValue }
    }

    return remember(key, store, valueState) {
        object : MutableState<T> {
            override var value: T
                get() = valueState.value
                set(value) = PreferencesCache.set(store, key, value)

            override fun component1() = value

            override fun component2(): (T) -> Unit = { value = it }
        }
    }
}

@Composable
inline fun <reified T : Enum<T>> rememberEnumPreference(
    key: Preferences.Key<String>,
    defaultValue: T,
): MutableState<T> {
    val store = LocalContext.current.applicationContext.dataStore
    PreferencesCache.current(store)

    val valueState = remember(key, defaultValue) {
        derivedStateOf { PreferencesCache.snapshot.value[key].toEnum(defaultValue) }
    }

    return remember(key, store, valueState) {
        object : MutableState<T> {
            override var value: T
                get() = valueState.value
                set(value) = PreferencesCache.set(store, key, value.name)

            override fun component1() = value

            override fun component2(): (T) -> Unit = { value = it }
        }
    }
}
