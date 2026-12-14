package com.example.dsy1105_reservas

import com.example.dsy1105_reservas.model.Ciclo
import com.example.dsy1105_reservas.model.Espacio
import com.example.dsy1105_reservas.model.EstadoSolicitud
import com.example.dsy1105_reservas.model.ReglasSolicitud
import com.example.dsy1105_reservas.model.SolicitudEspacio
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalTime

@DisplayName("Validación completa de solicitudes de espacio")
class ReglasSolicitudTest {

    private val miercoles = LocalDate.of(2026, 11, 25)
    private val sabado = LocalDate.of(2026, 11, 28)

    private fun validar(
        fecha: LocalDate = miercoles,
        inicio: LocalTime? = LocalTime.of(9, 0),
        fin: LocalTime? = LocalTime.of(9, 45),
        solicitante: String = "Prof. Ana",
        motivo: String = "Clase de educación física",
        flexible: Boolean = false,
        existentes: List<SolicitudEspacio> = emptyList(),
        feriados: Map<LocalDate, String> = emptyMap()
    ) = ReglasSolicitud.validar(Espacio.CANCHA, solicitante, fecha, inicio, fin, motivo, flexible, existentes, feriados)

    @Test
    @DisplayName("Una solicitud válida de 45 minutos no devuelve error")
    fun solicitudValida() = assertNull(validar())

    @Test
    @DisplayName("Exige solicitante y motivo")
    fun camposObligatorios() {
        assertNotNull(validar(solicitante = " "))
        assertNotNull(validar(motivo = ""))
    }

    @Test
    @DisplayName("Exige seleccionar horario")
    fun horarioObligatorio() {
        assertEquals("Selecciona el horario.", validar(inicio = null))
        assertEquals("Selecciona el horario.", validar(fin = null))
    }

    @Test
    @DisplayName("Rechaza fines de semana")
    fun finDeSemana() = assertEquals("El colegio no funciona ese día.", validar(fecha = sabado))

    @Test
    @DisplayName("Rechaza feriados obtenidos de la API externa e informa el nombre")
    fun feriado() {
        val error = validar(feriados = mapOf(miercoles to "Día de prueba"))
        assertTrue(error!!.contains("Día de prueba"))
    }

    @Test
    @DisplayName("El término debe ser posterior al inicio")
    fun terminoAnteriorAlInicio() =
        assertNotNull(validar(inicio = LocalTime.of(10, 0), fin = LocalTime.of(9, 0)))

    @Test
    @DisplayName("Rechaza horarios que invaden el almuerzo")
    fun almuerzo() =
        assertNotNull(validar(inicio = LocalTime.of(13, 30), fin = LocalTime.of(14, 15), flexible = true))

    @Test
    @DisplayName("En horario de clases se aceptan bloques completos; fuera de clases la duración es libre")
    fun duracionBloque() {
        assertNull(validar(fin = LocalTime.of(10, 30), flexible = false), "2 bloques seguidos son válidos")
        assertNotNull(validar(fin = LocalTime.of(10, 0), flexible = false), "10:00 no termina un bloque")
        assertNull(validar(fin = LocalTime.of(10, 0), flexible = true))
    }

    @Test
    @DisplayName("Rechaza cruces con solicitudes aprobadas")
    fun conflicto() {
        val aprobada = SolicitudEspacio(
            id = 7, espacio = Espacio.CANCHA, solicitante = "Otro", ciclo = Ciclo.PRIMERO,
            fecha = miercoles, inicio = LocalTime.of(9, 0), fin = LocalTime.of(9, 45),
            motivo = "x", flexible = false, estado = EstadoSolicitud.APROBADA
        )
        assertNotNull(validar(existentes = listOf(aprobada)))
    }
}
