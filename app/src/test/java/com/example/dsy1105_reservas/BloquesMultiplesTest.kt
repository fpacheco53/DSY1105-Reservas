package com.example.dsy1105_reservas

import com.example.dsy1105_reservas.model.Ciclo
import com.example.dsy1105_reservas.model.Espacio
import com.example.dsy1105_reservas.model.EstadoSolicitud
import com.example.dsy1105_reservas.model.HorarioEscolar
import com.example.dsy1105_reservas.model.ReglasSolicitud
import com.example.dsy1105_reservas.model.SolicitudEspacio
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

@DisplayName("Reservas de varios bloques seguidos")
class BloquesMultiplesTest {

    private val miercoles = LocalDate.of(2026, 11, 25)
    private val dia = DayOfWeek.WEDNESDAY

    // Miércoles: 1) 8:15-9:00  2) 9:00-9:45  3) 9:45-10:30  4) 10:30-11:15  5) 11:15-12:00  6) 12:00-12:45
    //            (almuerzo)  7) 14:00-14:45 ...  10) 16:15-17:00
    private val bloques = HorarioEscolar.bloques(dia)

    @Nested
    @DisplayName("HorarioEscolar.bloquesDesde")
    inner class BloquesDesde {

        @Test
        @DisplayName("Una clase normal son 2 bloques seguidos")
        fun claseNormal() {
            val tramo = HorarioEscolar.bloquesDesde(dia, bloques[1], 2)
            assertNotNull(tramo)
            assertEquals(LocalTime.of(9, 0), tramo!!.first().inicio)
            assertEquals(LocalTime.of(10, 30), tramo.last().fin)
        }

        @Test
        @DisplayName("Se pueden reservar hasta MAX_BLOQUES bloques")
        fun maximo() {
            val tramo = HorarioEscolar.bloquesDesde(dia, bloques[0], HorarioEscolar.MAX_BLOQUES)
            assertEquals(HorarioEscolar.MAX_BLOQUES, tramo!!.size)
            assertEquals(LocalTime.of(11, 15), tramo.last().fin)
        }

        @Test
        @DisplayName("Cantidades fuera de 1..MAX_BLOQUES no son válidas")
        fun cantidadInvalida() {
            assertNull(HorarioEscolar.bloquesDesde(dia, bloques[0], 0))
            assertNull(HorarioEscolar.bloquesDesde(dia, bloques[0], HorarioEscolar.MAX_BLOQUES + 1))
        }

        @Test
        @DisplayName("No se puede cruzar el almuerzo")
        fun almuerzo() {
            val ultimoAntes = bloques.first { it.fin == LocalTime.of(12, 45) }
            assertNull(HorarioEscolar.bloquesDesde(dia, ultimoAntes, 2))
        }

        @Test
        @DisplayName("No alcanzan bloques al final de la jornada")
        fun finDeJornada() {
            assertNull(HorarioEscolar.bloquesDesde(dia, bloques.last(), 2))
        }

        @Test
        @DisplayName("El viernes termina a las 14:00, así que hay menos bloques")
        fun viernes() {
            val viernes = HorarioEscolar.bloques(DayOfWeek.FRIDAY)
            val tramo = HorarioEscolar.bloquesDesde(DayOfWeek.FRIDAY, viernes[2], 4)
            assertEquals(LocalTime.of(12, 45), tramo!!.last().fin)
            assertNull(HorarioEscolar.bloquesDesde(DayOfWeek.FRIDAY, viernes[4], 3))
        }
    }

    @Nested
    @DisplayName("HorarioEscolar.bloquesEnRango")
    inner class BloquesEnRango {

        @Test
        @DisplayName("Un rango alineado a los bloques devuelve sus bloques")
        fun alineado() {
            assertEquals(2, HorarioEscolar.bloquesEnRango(dia, LocalTime.of(9, 0), LocalTime.of(10, 30))!!.size)
            assertEquals(1, HorarioEscolar.bloquesEnRango(dia, LocalTime.of(9, 0), LocalTime.of(9, 45))!!.size)
        }

        @Test
        @DisplayName("Rangos que no calzan con los bloques devuelven null")
        fun noAlineado() {
            assertNull(HorarioEscolar.bloquesEnRango(dia, LocalTime.of(9, 15), LocalTime.of(10, 0)))
            assertNull(HorarioEscolar.bloquesEnRango(dia, LocalTime.of(9, 0), LocalTime.of(10, 0)))
        }

        @Test
        @DisplayName("Más de MAX_BLOQUES bloques no es válido")
        fun demasiados() {
            assertNull(HorarioEscolar.bloquesEnRango(dia, LocalTime.of(8, 15), LocalTime.of(12, 0)))
        }
    }

    @Nested
    @DisplayName("Validación de solicitudes en horario de clases")
    inner class Validacion {

        private fun validar(inicio: LocalTime, fin: LocalTime, existentes: List<SolicitudEspacio> = emptyList()) =
            ReglasSolicitud.validar(
                Espacio.AUDITORIO, "Prof. Ana", miercoles, inicio, fin, "Clase", false, existentes
            )

        @Test
        @DisplayName("Una clase entera (2 bloques) es válida")
        fun claseEntera() = assertNull(validar(LocalTime.of(9, 0), LocalTime.of(10, 30)))

        @Test
        @DisplayName("Un solo bloque sigue siendo válido")
        fun unBloque() = assertNull(validar(LocalTime.of(9, 0), LocalTime.of(9, 45)))

        @Test
        @DisplayName("Mitad de bloque o rango desalineado se rechaza")
        fun desalineado() = assertNotNull(validar(LocalTime.of(9, 15), LocalTime.of(10, 0)))

        @Test
        @DisplayName("Más bloques que el máximo se rechaza")
        fun demasiados() = assertNotNull(validar(LocalTime.of(8, 15), LocalTime.of(12, 0)))

        @Test
        @DisplayName("Una reserva de varios bloques choca con una aprobada que cubre solo uno de ellos")
        fun conflictoParcial() {
            val aprobada = SolicitudEspacio(
                id = 1, espacio = Espacio.AUDITORIO, solicitante = "Otro", ciclo = Ciclo.PRIMERO,
                fecha = miercoles, inicio = LocalTime.of(9, 45), fin = LocalTime.of(10, 30),
                motivo = "x", flexible = false, estado = EstadoSolicitud.APROBADA
            )
            val error = validar(LocalTime.of(9, 0), LocalTime.of(10, 30), listOf(aprobada))
            assertTrue(error!!.contains("se cruza"))
        }
    }
}
