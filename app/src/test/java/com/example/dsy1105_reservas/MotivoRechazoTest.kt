package com.example.dsy1105_reservas

import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

@DisplayName("Motivo obligatorio al rechazar una solicitud")
class MotivoRechazoTest {

    @ParameterizedTest(name = "\"{0}\" no es un motivo válido")
    @ValueSource(strings = ["", "   ", "no", "  ab  "])
    @DisplayName("Vacío, solo espacios o demasiado corto se rechaza")
    fun invalidos(texto: String) = assertNotNull(Validaciones.motivoRechazo(texto))

    @Test
    @DisplayName("Un motivo explicado es válido")
    fun valido() = assertNull(Validaciones.motivoRechazo("El auditorio está en mantención ese día."))
}
