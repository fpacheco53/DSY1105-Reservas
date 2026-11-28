package com.example.dsy1105_reservas

import com.example.dsy1105_reservas.model.ClimaDia
import com.example.dsy1105_reservas.model.UMBRAL_LLUVIA
import com.example.dsy1105_reservas.model.descripcionClima
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.LocalDate

@DisplayName("Modelo de clima")
class ClimaTest {

    @ParameterizedTest(name = "código {0} = {1}")
    @CsvSource("0,Despejado", "3,Nublado", "45,Niebla", "63,Lluvia", "81,Chubascos", "95,Tormenta eléctrica", "999,Sin información")
    fun descripciones(codigo: Int, esperado: String) = assertEquals(esperado, descripcionClima(codigo))

    @Test
    @DisplayName("Se advierte lluvia al alcanzar el umbral")
    fun umbral() {
        val hoy = LocalDate.of(2026, 11, 26)
        assertTrue(ClimaDia(hoy, 61, 15.0, 8.0, UMBRAL_LLUVIA).lluviaProbable)
        assertFalse(ClimaDia(hoy, 61, 15.0, 8.0, UMBRAL_LLUVIA - 1).lluviaProbable)
        assertFalse(ClimaDia(hoy, 0, null, null, null).lluviaProbable)
    }
}
