package com.example.dsy1105_reservas.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

data class Bloque(val numero: Int, val inicio: LocalTime, val fin: LocalTime)

/**
 * Horarios:
 * - Lunes a jueves 8:15 a 17:15, viernes 8:15 a 14:00.
 * - Almuerzo 13:15 a 14:00.
 * - Bloques fijos de 45 minutos.
 */
object HorarioEscolar {
    val INICIO: LocalTime = LocalTime.of(8, 15)
    val ALMUERZO_INICIO: LocalTime = LocalTime.of(13, 15)
    val ALMUERZO_FIN: LocalTime = LocalTime.of(14, 0)
    const val MINUTOS_BLOQUE = 45L

    /** Máximo de bloques seguidos por solicitud. */
    const val MAX_BLOQUES = 4

    fun esDiaHabil(fecha: LocalDate): Boolean = cierre(fecha.dayOfWeek) != null

    fun cierre(dia: DayOfWeek): LocalTime? = when (dia) {
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY ->
            LocalTime.of(17, 15)
        DayOfWeek.FRIDAY -> LocalTime.of(14, 0)
        else -> null
    }

    /** Bloques de 45 minutos, el almuerzo se omite. */
    fun bloques(dia: DayOfWeek): List<Bloque> {
        val cierre = cierre(dia) ?: return emptyList()
        val resultado = mutableListOf<Bloque>()
        var inicio = INICIO
        while (!inicio.plusMinutes(MINUTOS_BLOQUE).isAfter(cierre)) {
            val fin = inicio.plusMinutes(MINUTOS_BLOQUE)
            if (inicio.isBefore(ALMUERZO_FIN) && fin.isAfter(ALMUERZO_INICIO)) {
                inicio = ALMUERZO_FIN
                continue
            }
            resultado.add(Bloque(resultado.size + 1, inicio, fin))
            inicio = fin
        }
        return resultado
    }

    fun bloquesDesde(dia: DayOfWeek, inicial: Bloque, cantidad: Int): List<Bloque>? {
        if (cantidad !in 1..MAX_BLOQUES) return null
        val todos = bloques(dia)
        val i = todos.indexOfFirst { it.numero == inicial.numero }
        if (i < 0 || i + cantidad > todos.size) return null
        val tramo = todos.subList(i, i + cantidad)
        val seguidos = tramo.zipWithNext().all { (a, b) -> a.fin == b.inicio }
        return if (seguidos) tramo else null
    }

    /** Bloques seguidos que cubren exactamente de 1 a 4 */
    fun bloquesEnRango(dia: DayOfWeek, inicio: LocalTime, fin: LocalTime): List<Bloque>? {
        val primero = bloques(dia).firstOrNull { it.inicio == inicio } ?: return null
        for (cantidad in 1..MAX_BLOQUES) {
            val tramo = bloquesDesde(dia, primero, cantidad) ?: return null
            if (tramo.last().fin == fin) return tramo
        }
        return null
    }

    /** Validacion rango de horario. */
    fun dentroDeHorario(dia: DayOfWeek, inicio: LocalTime, fin: LocalTime): Boolean {
        val cierre = cierre(dia) ?: return false
        if (inicio.isBefore(INICIO) || fin.isAfter(cierre)) return false
        return !(inicio.isBefore(ALMUERZO_FIN) && fin.isAfter(ALMUERZO_INICIO))
    }

    fun proximosDiasHabiles(desde: LocalDate, cantidad: Int): List<LocalDate> {
        val dias = mutableListOf<LocalDate>()
        var actual = desde
        while (dias.size < cantidad) {
            if (esDiaHabil(actual)) dias.add(actual)
            actual = actual.plusDays(1)
        }
        return dias
    }

    /** Solicitudes flexibles. */
    fun iniciosFlexibles(dia: DayOfWeek): List<LocalTime> {
        val cierre = cierre(dia) ?: return emptyList()
        val lista = mutableListOf<LocalTime>()
        var t = INICIO
        while (t.isBefore(cierre)) {
            val enAlmuerzo = !t.isBefore(ALMUERZO_INICIO) && t.isBefore(ALMUERZO_FIN)
            if (!enAlmuerzo) lista.add(t)
            t = t.plusMinutes(15)
        }
        return lista
    }
}
