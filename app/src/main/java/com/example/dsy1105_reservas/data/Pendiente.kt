package com.example.dsy1105_reservas.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Operación hecha sin conexión que aún no se envía al servidor
 */
@Entity(tableName = "pendientes")
data class Pendiente(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tipo: String,
    val datos: String,
    val localId: Long = 0,
    val creadoEn: Long = System.currentTimeMillis()
) {
    companion object {
        const val EVENTO = "EVENTO"
        const val REQ_CREAR = "REQ_CREAR"
        const val REQ_MARCAR = "REQ_MARCAR"
        const val SOL_CREAR = "SOL_CREAR"
        const val SOL_APROBAR = "SOL_APROBAR"
        const val SOL_RECHAZAR = "SOL_RECHAZAR"
        const val ARCH_REGISTRAR = "ARCH_REGISTRAR"
        const val ARCH_ELIMINAR = "ARCH_ELIMINAR"
    }
}
