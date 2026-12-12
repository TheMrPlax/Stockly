package com.example.stockly.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent inventory history (SharedPreferences JSON, like [ProductStore]). Newest first.
 * Live-shelf events and local product events are capped separately so a busy server simulator
 * can't push product edits out of the history.
 */
class ActivityStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("stockly_activity", Context.MODE_PRIVATE)
    private val _entries = MutableStateFlow(read())
    val entries: StateFlow<List<ActivityEntry>> = _entries.asStateFlow()

    @Synchronized
    fun add(entry: ActivityEntry) = addAll(listOf(entry))

    /** Adds entries not already present (by id), keeping the list sorted newest first. */
    @Synchronized
    fun addAll(newEntries: List<ActivityEntry>) {
        val known = _entries.value.mapTo(HashSet()) { it.id }
        val fresh = newEntries.filter { it.id !in known }
        if (fresh.isEmpty()) return
        _entries.value = trim((fresh + _entries.value).sortedByDescending { it.timeMillis })
        persist()
    }

    @Synchronized
    fun clear() {
        _entries.value = emptyList()
        persist()
    }

    private fun trim(list: List<ActivityEntry>): List<ActivityEntry> {
        var live = 0
        var local = 0
        return list.filter {
            if (it.source == ActivitySource.LIVE) ++live <= MAX_LIVE else ++local <= MAX_LOCAL
        }
    }

    private fun persist() {
        val array = JSONArray()
        _entries.value.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private fun read(): List<ActivityEntry> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i -> runCatching { array.getJSONObject(i).toEntry() }.getOrNull() }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val KEY = "activity_v1"
        private const val MAX_LIVE = 60
        private const val MAX_LOCAL = 120

        @Volatile private var instance: ActivityStore? = null

        fun getInstance(context: Context): ActivityStore =
            instance ?: synchronized(this) { instance ?: ActivityStore(context).also { instance = it } }
    }
}

private fun ActivityEntry.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("time", timeMillis)
    put("kind", kind.name)
    put("productId", productId ?: JSONObject.NULL)
    put("productName", productName)
    put("message", message)
    put("status", status)
    put("quantity", quantity ?: JSONObject.NULL)
    put("source", source.name)
}

private fun JSONObject.toEntry(): ActivityEntry = ActivityEntry(
    id = getString("id"),
    timeMillis = optLong("time", 0L),
    kind = ActivityKind.valueOf(getString("kind")),
    productId = if (isNull("productId")) null else optString("productId"),
    productName = optString("productName", ""),
    message = optString("message", ""),
    status = optString("status", ""),
    quantity = if (!has("quantity") || isNull("quantity")) null else optInt("quantity"),
    source = runCatching { ActivitySource.valueOf(optString("source")) }.getOrDefault(ActivitySource.MANUAL),
)
