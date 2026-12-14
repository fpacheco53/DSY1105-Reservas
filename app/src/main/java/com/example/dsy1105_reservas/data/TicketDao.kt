package com.example.dsy1105_reservas.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.dsy1105_reservas.model.Archivo
import com.example.dsy1105_reservas.model.Evento
import com.example.dsy1105_reservas.model.Requerimiento
import com.example.dsy1105_reservas.model.SolicitudEspacio
import com.example.dsy1105_reservas.model.Usuario
import kotlinx.coroutines.flow.Flow

/**
 * Acceso a la copia local.
 */
@Dao
interface TicketDao {

    // ---- Usuarios ----
    @Query("SELECT COUNT(*) FROM usuarios")
    suspend fun contarUsuarios(): Int

    @Query("SELECT * FROM usuarios WHERE correo = :correo LIMIT 1")
    suspend fun usuarioPorCorreo(correo: String): Usuario?

    @Query("SELECT * FROM usuarios WHERE id = :id LIMIT 1")
    suspend fun usuarioPorId(id: Long): Usuario?

    @Insert
    suspend fun insertarUsuario(usuario: Usuario): Long

    // ---- Eventos ----
    @Query("SELECT * FROM eventos ORDER BY fecha ASC")
    fun eventos(): Flow<List<Evento>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarEvento(evento: Evento)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarEventos(lista: List<Evento>)

    @Query("DELETE FROM eventos")
    suspend fun borrarEventos()

    // ---- Requerimientos ----
    @Query("SELECT * FROM requerimientos")
    fun requerimientos(): Flow<List<Requerimiento>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarRequerimiento(requerimiento: Requerimiento)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarRequerimientos(lista: List<Requerimiento>)

    @Update
    suspend fun actualizarRequerimiento(requerimiento: Requerimiento)

    @Query("DELETE FROM requerimientos")
    suspend fun borrarRequerimientos()

    // ---- Solicitudes de espacios ----
    @Query("SELECT * FROM solicitudes ORDER BY fecha ASC, inicio ASC")
    fun solicitudes(): Flow<List<SolicitudEspacio>>

    @Query("SELECT * FROM solicitudes")
    suspend fun solicitudesUnaVez(): List<SolicitudEspacio>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarSolicitud(solicitud: SolicitudEspacio)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarSolicitudes(lista: List<SolicitudEspacio>)

    @Update
    suspend fun actualizarSolicitud(solicitud: SolicitudEspacio)

    @Query("DELETE FROM solicitudes")
    suspend fun borrarSolicitudes()

    // ---- Archivos ----
    @Query("SELECT * FROM archivos ORDER BY subidoEn DESC")
    fun archivos(): Flow<List<Archivo>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarArchivo(archivo: Archivo)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarArchivos(lista: List<Archivo>)

    @Delete
    suspend fun eliminarArchivo(archivo: Archivo)

    @Query("DELETE FROM archivos")
    suspend fun borrarArchivos()

    // ---- Cola de operaciones pendientes ----
    @Insert
    suspend fun encolar(pendiente: Pendiente): Long

    @Query("SELECT * FROM pendientes ORDER BY id ASC")
    suspend fun pendientes(): List<Pendiente>

    @Query("SELECT COUNT(*) FROM pendientes")
    fun contarPendientes(): Flow<Int>

    @Query("SELECT COUNT(*) FROM pendientes")
    suspend fun totalPendientes(): Int

    @Query("DELETE FROM pendientes WHERE id = :id")
    suspend fun quitarPendiente(id: Long)
}
