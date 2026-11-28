package com.example.dsy1105_reservas.data

import com.example.dsy1105_reservas.model.ClimaDia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/**
 * APIs externas públicas y sin clave:
 * - Nager.Date: feriados de Chile.
 * - Open-Meteo: pronóstico diario.
 */
object ApiExterna {

    private const val URL_FERIADOS = "https://nagerholidays.com/api/v3/PublicHolidays"
    private const val URL_CLIMA = "https://api.open-meteo.com/v1/forecast"
    private const val TIMEOUT_MS = 15_000

    // Ubicación de referencia (Santiago). Ajustar a la del colegio.
    private const val LATITUD = -33.45
    private const val LONGITUD = -70.67

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("Respuesta $code de $url")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /** Feriados del año; Result.failure si la red o el formato fallan. */
    suspend fun feriados(anio: Int): Result<Map<LocalDate, String>> = runCatching {
        parseFeriados(get("$URL_FERIADOS/$anio/CL"))
    }

    /** Pronóstico de hasta 16 días. */
    suspend fun clima(): Result<Map<LocalDate, ClimaDia>> = runCatching {
        val diario = "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"
        val url = "$URL_CLIMA?latitude=$LATITUD&longitude=$LONGITUD&daily=$diario&timezone=auto&forecast_days=16"
        parseClima(get(url)).associateBy { it.fecha }
    }

    fun parseFeriados(json: String): Map<LocalDate, String> {
        val arr = JSONArray(json)
        val resultado = LinkedHashMap<LocalDate, String>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val fecha = runCatching { LocalDate.parse(o.getString("date")) }.getOrNull() ?: continue
            resultado[fecha] = o.optString("localName").ifBlank { o.optString("name", "Feriado") }
        }
        return resultado
    }

    fun parseClima(json: String): List<ClimaDia> {
        val diario = JSONObject(json).optJSONObject("daily") ?: return emptyList()
        val fechas = diario.getJSONArray("time")
        val codigos = diario.getJSONArray("weather_code")
        val maximas = diario.optJSONArray("temperature_2m_max")
        val minimas = diario.optJSONArray("temperature_2m_min")
        val lluvia = diario.optJSONArray("precipitation_probability_max")

        fun JSONArray?.doble(i: Int): Double? = if (this == null || isNull(i)) null else optDouble(i)
        fun JSONArray?.entero(i: Int): Int? = if (this == null || isNull(i)) null else optInt(i)

        return (0 until fechas.length()).mapNotNull { i ->
            val fecha = runCatching { LocalDate.parse(fechas.getString(i)) }.getOrNull() ?: return@mapNotNull null
            if (codigos.isNull(i)) return@mapNotNull null
            ClimaDia(fecha, codigos.getInt(i), maximas.doble(i), minimas.doble(i), lluvia.entero(i))
        }
    }
}
