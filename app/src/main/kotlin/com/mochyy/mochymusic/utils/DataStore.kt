package com.mochyy.mochymusic.utils

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.mochyy.mochymusic.extensions.toEnum
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap
import kotlin.properties.ReadOnlyProperty

private val Context.settingsFile: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Volatile private var sealedSettings: SecretPreferences? = null

// global settings store with secrets encrypted on disk and decrypted once in memory
val Context.dataStore: DataStore<Preferences>
    get() = sealedSettings ?: synchronized(SecretPreferences) {
        sealedSettings ?: SecretPreferences(applicationContext.settingsFile).also { sealedSettings = it }
    }

object PreferencesCache {

    // per-key states isolate preference writes so changing one key never invalidates unrelated readers
    private val keyStates = ConcurrentHashMap<Preferences.Key<*>, MutableState<Any?>>()
    private val snapshotState = mutableStateOf(emptyPreferences())
    private val lock = Any()

    private var diskPrefs: Preferences = emptyPreferences()
    private val pending = HashMap<Preferences.Key<*>, Pair<Any?, Long>>()
    private var writeSeq = 0L

    @Volatile
    private var plain: Preferences = emptyPreferences()

    @Volatile
    private var warm: Boolean = false

    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val snapshot: State<Preferences> get() = snapshotState

    @PublishedApi
    @Suppress("UNCHECKED_CAST")
    internal fun <T> stateFor(key: Preferences.Key<T>): State<T?> {
        val state = keyStates.computeIfAbsent(key) { mutableStateOf(plain[key]) }
        return state as State<T?>
    }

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

    // apply only changed key values inside a coordinated snapshot so compose readers stay thread-safe and narrow
    private fun publishLocked(merged: Preferences) {
        val prev = plain
        plain = merged
        val changed = ArrayList<Pair<MutableState<Any?>, Any?>>()
        if (keyStates.isNotEmpty()) {
            for ((key, state) in keyStates) {
                val next = merged[key]
                if (prev[key] != next || state.value != next) {
                    changed.add(state to next)
                }
            }
        }
        val snapshotChanged = prev != merged
        if (changed.isEmpty() && !snapshotChanged) return
        Snapshot.withMutableSnapshot {
            for (i in 0 until changed.size) {
                changed[i].first.value = changed[i].second
            }
            if (snapshotChanged) {
                snapshotState.value = merged
            }
        }
    }

    fun start(context: Context, scope: CoroutineScope) {
        val store = context.applicationContext.dataStore
        scope.launch(Dispatchers.IO) {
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
            val stillLatest = synchronized(lock) { pending[key]?.second == ticket }
            if (!stillLatest) return@launch
            var updated: Preferences? = null
            try {
                updated = store.edit { it[key] = value }
            } finally {
                synchronized(lock) {
                    if (pending[key]?.second == ticket) {
                        if (updated != null) {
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

    val rawState = remember(key) { PreferencesCache.stateFor(key) }

    return remember(key, store, rawState, defaultValue) {
        // cache setter lambda once so destructured callbacks keep stable identity across recompositions
        val setter: (T) -> Unit = { PreferencesCache.set(store, key, it) }
        object : MutableState<T> {
            override var value: T
                get() = rawState.value ?: defaultValue
                set(value) = PreferencesCache.set(store, key, value)

            override fun component1() = value

            override fun component2(): (T) -> Unit = setter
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

    val rawState = remember(key) { PreferencesCache.stateFor(key) }
    val valueState = remember(rawState, defaultValue) {
        derivedStateOf { rawState.value.toEnum(defaultValue) }
    }

    return remember(key, store, valueState) {
        val setter: (T) -> Unit = { PreferencesCache.set(store, key, it.name) }
        object : MutableState<T> {
            override var value: T
                get() = valueState.value
                set(value) = PreferencesCache.set(store, key, value.name)

            override fun component1() = value

            override fun component2(): (T) -> Unit = setter
        }
    }
}
