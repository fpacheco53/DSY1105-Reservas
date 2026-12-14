package com.example.dsy1105_reservas.model

import java.time.LocalDate
import java.time.LocalTime

/** Reglas de negocio de las solicitudes de espacios. */
object ReglasSolicitud {

    /** Dos rangos se cruzan si cada uno empieza antes de que termine el otro. Solo cuentan las aprobadas. */
    fun hayConflicto(
        existentes: List<SolicitudEspacio>,
        espacio: Espacio,
        fecha: LocalDate,
        inicio: LocalTime,
        fin: LocalTime,
        excluirId: Long = -1
    ): Boolean = existentes.any {
        it.id != excluirId &&
            it.estado == EstadoSolicitud.APROBADA &&
            it.espacio == espacio &&
            it.fecha == fecha &&
            it.inicio.isBefore(fin) && inicio.isBefore(it.fin)
    }

    /** Devuelve el primer error encontrado, o null si la solicitud es válida. */
    fun validar(
        espacio: Espacio,
        solicitante: String,
        fecha: LocalDate,
        inicio: LocalTime?,
        fin: LocalTime?,
        motivo: String,
        flexible: Boolean,
        existentes: List<SolicitudEspacio>,
        feriados: Map<LocalDate, String> = emptyMap()
    ): String? {
        if (solicitante.isBlank()) return "Indica quién solicita el espacio."
        if (motivo.isBlank()) return "Indica el motivo de la solicitud."
        if (inicio == null || fin == null) return "Selecciona el horario."
        if (!HorarioEscolar.esDiaHabil(fecha)) return "El colegio no funciona ese día."
        feriados[fecha]?.let { return "Ese día es feriado ($it)." }
        if (!fin.isAfter(inicio)) return "La hora de término debe ser posterior al inicio."
        if (!HorarioEscolar.dentroDeHorario(fecha.dayOfWeek, inicio, fin)) {
            return "El horario queda fuera de la jornada o invade el almuerzo."
        }
        if (!flexible && HorarioEscolar.bloquesEnRango(fecha.dayOfWeek, inicio, fin) == null) {
            return "En horario de clases debes elegir de 1 a ${HorarioEscolar.MAX_BLOQUES} bloques seguidos de " +
                "${HorarioEscolar.MINUTOS_BLOQUE} minutos."
        }
        if (hayConflicto(existentes, espacio, fecha, inicio, fin)) {
            return "El espacio ya tiene una solicitud aprobada que se cruza con ese horario."
        }
        return null
    }
}
