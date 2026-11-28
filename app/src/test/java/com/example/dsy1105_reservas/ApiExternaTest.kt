package com.example.dsy1105_reservas

import com.example.dsy1105_reservas.data.ApiExterna
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.json.JSONException
import java.time.LocalDate

@DisplayName("Interpretación de las respuestas de las APIs externas")
class ApiExternaTest {

    @Test
    @DisplayName("Feriados: usa el nombre local y omite fechas inválidas")
    fun feriados() {
        val json = """
            [{"date":"2026-12-08","localName":"Inmaculada Concepción","name":"Immaculate Conception"},
             {"date":"no-es-fecha","localName":"Roto","name":"Broken"},
             {"date":"2026-12-25","localName":"","name":"Christmas Day"}]
        """.trimIndent()
        val mapa = ApiExterna.parseFeriados(json)
        assertEquals(2, mapa.size)
        assertEquals("Inmaculada Concepción", mapa[LocalDate.of(2026, 12, 8)])
        assertEquals("Christmas Day", mapa[LocalDate.of(2026, 12, 25)])
    }

    @Test
    @DisplayName("Clima: asocia cada arreglo diario con su fecha")
    fun clima() {
        val json = """
            {"daily":{"time":["2026-11-26","2026-11-27"],
                      "weather_code":[0,61],
                      "temperature_2m_max":[24.5,18.0],
                      "temperature_2m_min":[10.0,9.5],
                      "precipitation_probability_max":[5,80]}}
        """.trimIndent()
        val dias = ApiExterna.parseClima(json)
        assertEquals(2, dias.size)
        assertEquals("Despejado", dias[0].descripcion)
        assertEquals(false, dias[0].lluviaProbable)
        assertEquals("Lluvia", dias[1].descripcion)
        assertTrue(dias[1].lluviaProbable)
        assertEquals(24.5, dias[0].maxima)
    }

    @Test
    @DisplayName("Clima: valores nulos quedan como null y no rompen la lectura")
    fun climaConNulos() {
        val json = """{"daily":{"time":["2026-11-26"],"weather_code":[3],
            "temperature_2m_max":[null],"temperature_2m_min":[null],"precipitation_probability_max":[null]}}"""
        val dia = ApiExterna.parseClima(json).single()
        assertNull(dia.maxima)
        assertNull(dia.probLluvia)
    }

    @Test
    @DisplayName("Clima: sin bloque daily devuelve lista vacía")
    fun climaSinDaily() = assertTrue(ApiExterna.parseClima("{}").isEmpty())

    @Test
    @DisplayName("JSON inválido lanza excepción (la capa de red la convierte en Result.failure)")
    fun jsonInvalido() {
        assertThrows<JSONException> { ApiExterna.parseFeriados("no es json") }
    }
}
