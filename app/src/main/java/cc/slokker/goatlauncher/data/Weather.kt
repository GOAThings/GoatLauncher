package cc.slokker.goatlauncher.data

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import kotlin.math.roundToInt

/**
 * O tempo agora: temperatura (°C), código WMO do Open-Meteo e se é de dia. [forecast]: hoje e os dias seguintes
 * (para o modo ambiente "tempo"); vazio se ainda não se sabe.
 */
data class WeatherNow(val temperature: Int, val code: Int, val isDay: Boolean, val forecast: List<DayForecast> = emptyList()) {
    enum class Kind { CLEAR, PARTLY, CLOUDY, FOG, RAIN, SNOW, STORM }

    val kind: Kind get() = kindOf(code)

    companion object {
        fun kindOf(code: Int): Kind = when (code) {
            0 -> Kind.CLEAR
            1, 2 -> Kind.PARTLY
            3 -> Kind.CLOUDY
            45, 48 -> Kind.FOG
            in 51..67, in 80..82 -> Kind.RAIN
            in 71..77, 85, 86 -> Kind.SNOW
            in 95..99 -> Kind.STORM
            else -> Kind.CLOUDY
        }
    }
}

/** Um dia da previsão: [date] "2026-12-10" (no fuso do sítio), código WMO, máxima e mínima (°C). */
data class DayForecast(val date: String, val code: Int, val max: Int, val min: Int) {
    val kind: WeatherNow.Kind get() = WeatherNow.kindOf(code)
}

/**
 * Meteorologia do sítio onde a box está, sem conta nem chave: a localização vem do IP (ipwho.is, guardada
 * um dia) e o tempo do Open-Meteo. Sem rede devolve o último valor guardado.
 */
class WeatherSource(context: Context, private val http: OkHttpClient) {
    private val prefs = context.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE)

    /** O sítio escolhido nas definições (ver DeviceSettings.location); com ele, o IP não conta. */
    @Volatile
    var fixed: Pair<Double, Double>? = null

    /** A cidade que o IP diz (para "Automática (Lisboa)"); null antes de se saber. */
    fun ipCity(): String? = prefs.getString(Prefs.CITY, null)

    /**
     * Sítios com este nome (Open-Meteo, sem chave): "Lisboa, Lisboa, Portugal". [language] é o código da língua
     * para os nomes. Vazio sem rede ou sem resultados.
     */
    suspend fun searchPlaces(query: String, language: String): List<Place> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://geocoding-api.open-meteo.com/v1/search?count=8&format=json" +
                "&language=${URLEncoder.encode(language, "UTF-8")}&name=${URLEncoder.encode(query.trim(), "UTF-8")}"
            getJson(url).getAsJsonArray("results")?.mapNotNull { e ->
                val o = e.asJsonObject
                val name = o.get("name")?.asString ?: return@mapNotNull null
                val label = listOfNotNull(name, o.get("admin1")?.asString, o.get("country")?.asString).distinct().joinToString(", ")
                Place(label, o.get("latitude").asDouble, o.get("longitude").asDouble)
            }.orEmpty()
        }.onFailure { Log.w("Weather", "Procurar sítio: ${it.message}") }.getOrDefault(emptyList())
    }

    fun cached(): WeatherNow? {
        if (!prefs.contains(Prefs.TEMP)) return null
        return WeatherNow(prefs.getInt(Prefs.TEMP, 0), prefs.getInt(Prefs.CODE, 3), prefs.getBoolean(Prefs.DAY, true), decodeForecast(prefs.getString(Prefs.FORECAST, null)))
    }

    suspend fun current(): WeatherNow? = withContext(Dispatchers.IO) {
        runCatching {
            val (lat, lon) = locate() ?: return@runCatching cached()
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,is_day" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=$FORECAST_DAYS"
            val json = getJson(url)
            val cur = json.getAsJsonObject("current")
            WeatherNow(
                temperature = cur.get("temperature_2m").asDouble.roundToInt(),
                code = cur.get("weather_code").asInt,
                isDay = cur.get("is_day").asInt == 1,
                forecast = runCatching { parseForecast(json.getAsJsonObject("daily")) }.getOrDefault(emptyList()),
            ).also {
                prefs.edit {
                    putInt(Prefs.TEMP, it.temperature)
                    putInt(Prefs.CODE, it.code)
                    putBoolean(Prefs.DAY, it.isDay)
                    putString(Prefs.FORECAST, encodeForecast(it.forecast))
                }
            }
        }.onFailure { Log.w("Weather", "Tempo: ${it.message}") }.getOrElse { cached() }
    }

    /** A localização em uso (a escolhida, ou a última pelo IP), sem ir à rede. */
    fun cachedLocation(): Pair<Double, Double>? =
        fixed ?: if (prefs.contains(Prefs.LAT)) prefs.getFloat(Prefs.LAT, 0f).toDouble() to prefs.getFloat(Prefs.LON, 0f).toDouble() else null

    /** A localização da box pelo IP (guardada um dia); também serve para o nascer e o pôr do sol. */
    suspend fun location(): Pair<Double, Double>? = withContext(Dispatchers.IO) { runCatching { locate() }.getOrElse { cachedLocation() } }

    private fun locate(): Pair<Double, Double>? {
        fixed?.let { return it }
        val at = prefs.getLong(Prefs.LOC_AT, 0)
        if (prefs.contains(Prefs.LAT) && System.currentTimeMillis() - at < LOCATION_MS) {
            return prefs.getFloat(Prefs.LAT, 0f).toDouble() to prefs.getFloat(Prefs.LON, 0f).toDouble()
        }
        val json = runCatching { getJson("https://ipwho.is/?fields=success,latitude,longitude,city") }.getOrNull()
        if (json == null || json.get("success")?.asBoolean != true) {
            return if (prefs.contains(Prefs.LAT)) prefs.getFloat(Prefs.LAT, 0f).toDouble() to prefs.getFloat(Prefs.LON, 0f).toDouble() else null
        }
        val lat = json.get("latitude").asDouble
        val lon = json.get("longitude").asDouble
        prefs.edit {
            putFloat(Prefs.LAT, lat.toFloat())
            putFloat(Prefs.LON, lon.toFloat())
            putString(Prefs.CITY, json.get("city")?.takeIf { it.isJsonPrimitive }?.asString)
            putLong(Prefs.LOC_AT, System.currentTimeMillis())
        }
        return lat to lon
    }

    private fun getJson(url: String) = http.newCall(Request.Builder().url(url).build()).execute().use { res ->
        if (!res.isSuccessful) error("HTTP ${res.code}")
        JsonParser.parseString(res.body.string()).asJsonObject
    }

    /** A previsão do Open-Meteo ("daily": listas paralelas, um valor por dia). */
    private fun parseForecast(daily: JsonObject): List<DayForecast> {
        val dates = daily.getAsJsonArray("time")
        val codes = daily.getAsJsonArray("weather_code")
        val max = daily.getAsJsonArray("temperature_2m_max")
        val min = daily.getAsJsonArray("temperature_2m_min")
        return (0 until dates.size()).mapNotNull { i ->
            if (codes[i].isJsonNull || max[i].isJsonNull || min[i].isJsonNull) return@mapNotNull null
            DayForecast(dates[i].asString, codes[i].asInt, max[i].asDouble.roundToInt(), min[i].asDouble.roundToInt())
        }
    }

    /** As preferências guardadas (nunca mudam de nome: ver PersistedNamesTest). */
    internal object Prefs {
        const val FILE = "weather"
        const val TEMP = "temp"
        const val CODE = "code"
        const val DAY = "day"
        const val LAT = "lat"
        const val LON = "lon"
        const val CITY = "city"
        const val LOC_AT = "loc_at"
        const val FORECAST = "forecast"
    }

    private companion object {
        const val LOCATION_MS = 24 * 60 * 60_000L

        /** Hoje e os 5 dias seguintes. */
        const val FORECAST_DAYS = 6
    }
}

/** A previsão como se guarda nas preferências: "2026-12-10,3,14,8;2026-12-11,…". */
internal fun encodeForecast(days: List<DayForecast>): String = days.joinToString(";") { "${it.date},${it.code},${it.max},${it.min}" }

internal fun decodeForecast(text: String?): List<DayForecast> = text.orEmpty().split(';').mapNotNull { part ->
    val f = part.split(',')
    if (f.size != 4) return@mapNotNull null
    val code = f[1].toIntOrNull() ?: return@mapNotNull null
    val max = f[2].toIntOrNull() ?: return@mapNotNull null
    val min = f[3].toIntOrNull() ?: return@mapNotNull null
    DayForecast(f[0], code, max, min)
}
