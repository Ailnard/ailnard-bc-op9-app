package io.github.ailnard.bikecomputer.sensors

import android.content.Context
import io.github.ailnard.bikecomputer.core.KnownSensor
import io.github.ailnard.bikecomputer.core.SensorType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Die gekoppelten Sensoren, dauerhaft in den App-Einstellungen gespeichert (SEN-1). */
object SensorStore {
    private const val PREFS = "sensors"
    private const val KEY = "known"

    private val _sensors = MutableStateFlow<List<KnownSensor>>(emptyList())
    val sensors: StateFlow<List<KnownSensor>> = _sensors
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        _sensors.value = json?.let { decode(it) } ?: emptyList()
        loaded = true
    }

    fun add(context: Context, sensor: KnownSensor) =
        save(context, _sensors.value.filterNot { it.address == sensor.address } + sensor)

    fun rename(context: Context, address: String, name: String) =
        save(context, _sensors.value.map { if (it.address == address) it.copy(name = name) else it })

    fun remove(context: Context, address: String) =
        save(context, _sensors.value.filterNot { it.address == address })

    private fun save(context: Context, list: List<KnownSensor>) {
        _sensors.value = list
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, encode(list)).apply()
    }

    private fun encode(list: List<KnownSensor>): String = JSONArray().apply {
        list.forEach { put(JSONObject().put("address", it.address).put("name", it.name).put("type", it.type.name)) }
    }.toString()

    private fun decode(json: String): List<KnownSensor> = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            val type = SensorType.entries.firstOrNull { it.name == o.optString("type") } ?: return@mapNotNull null
            KnownSensor(o.getString("address"), o.getString("name"), type)
        }
    }.getOrDefault(emptyList())
}
