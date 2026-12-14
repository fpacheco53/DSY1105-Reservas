package com.example.dsy1105_reservas

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.example.dsy1105_reservas.data.AlmacenArchivos
import com.example.dsy1105_reservas.data.ApiClient
import com.example.dsy1105_reservas.data.ApiExterna
import com.example.dsy1105_reservas.data.ModoTema
import com.example.dsy1105_reservas.data.MpazDatabase
import com.example.dsy1105_reservas.data.Pendiente
import com.example.dsy1105_reservas.data.Preferencias
import com.example.dsy1105_reservas.data.SinConexionException
import com.example.dsy1105_reservas.model.Archivo
import com.example.dsy1105_reservas.model.Ciclo
import com.example.dsy1105_reservas.model.ClimaDia
import com.example.dsy1105_reservas.model.Espacio
import com.example.dsy1105_reservas.model.EstadoSolicitud
import com.example.dsy1105_reservas.model.Evento
import com.example.dsy1105_reservas.model.Prioridad
import com.example.dsy1105_reservas.model.ReglasSolicitud
import com.example.dsy1105_reservas.model.Requerimiento
import com.example.dsy1105_reservas.model.Rol
import com.example.dsy1105_reservas.model.SolicitudEspacio
import com.example.dsy1105_reservas.model.Usuario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** Estado de la sesión */
sealed interface Sesion {
    data object Cargando : Sesion
    data object SinSesion : Sesion
    data class Activa(val usuario: Usuario) : Sesion
}

/** Estado de la conexión con el backend */
sealed interface EstadoServidor {
    data object Desconocido : EstadoServidor
    data object Sincronizando : EstadoServidor
    data class Conectado(val hora: LocalTime) : EstadoServidor
    data class SinConexion(val motivo: String) : EstadoServidor
}

/** Error de validación al subir una foto */
private class FotoInvalida(mensaje: String) : Exception(mensaje)

/** Resultado de intentar enviar una operación pendiente al servidor */
private sealed interface Envio {
    data object Enviada : Envio
    data object SinRed : Envio
    data class Rechazada(val mensaje: String) : Envio
}

/**
 * Estado central de la app.
 *
 * Modo sin conexión: las pantallas leen de Room. Cada cambio se guarda en una cola de pendientes y se envía al servidor apenas hay conexión.
 */
class TicketViewModel(application: Application) : AndroidViewModel(application) {

    private val db = MpazDatabase.obtener(application)
    private val dao = db.dao()
    private val prefs = application.getSharedPreferences("mpaz_sesion", Context.MODE_PRIVATE)
    private val ajustes = Preferencias(application)

    /** Una sola sincronización a la vez. */
    private val mutexSync = Mutex()

    /** Id temporal (negativo) */
    private val idsRemotos = mutableMapOf<Long, Long>()
    private var ultimoTemporal = 0L

    // ---- Sesión ----

    val sesion = MutableStateFlow<Sesion>(Sesion.Cargando)
    val avisoLogin = MutableStateFlow<String?>(null)

    val usuarioActual: Usuario?
        get() = (sesion.value as? Sesion.Activa)?.usuario

    // ---- Datos (copia local en Room) ----

    private fun <T> Flow<T>.comoEstado(inicial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.Eagerly, inicial)

    val eventos = dao.eventos().comoEstado(emptyList())
    val requerimientos = dao.requerimientos().comoEstado(emptyList())
    val solicitudes = dao.solicitudes().comoEstado(emptyList())

    /** Cantidad de cambios hechos sin conexión que aún no llegan al servidor */
    val pendientes = dao.contarPendientes().comoEstado(0)

    /** Admin ve todas las fotos, otros roles solo propias */
    val archivos = combine(dao.archivos(), sesion) { lista, sesion ->
        val usuario = (sesion as? Sesion.Activa)?.usuario
        when {
            usuario == null -> emptyList()
            usuario.rol == Rol.ADMINISTRADOR -> lista
            else -> lista.filter { it.usuarioId == usuario.id }
        }
    }.comoEstado(emptyList())

    // ---- Ajustes y conexión ----

    val modoTema = MutableStateFlow(ajustes.modoTema)
    val estadoServidor = MutableStateFlow<EstadoServidor>(EstadoServidor.Desconocido)

    /** Cambios que el servidor no aceptó al sincronizar */
    val avisos = MutableStateFlow<List<String>>(emptyList())

    // ---- APIs externas ----

    val feriados = MutableStateFlow<Map<LocalDate, String>>(emptyMap())
    val clima = MutableStateFlow<Map<LocalDate, ClimaDia>>(emptyMap())

    // Cuando vuelve la red (por ejemplo al apagar el modo avión) se envían los cambios pendientes.
    private val conectividad = application.getSystemService(ConnectivityManager::class.java)
    private val callbackRed = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            viewModelScope.launch {
                sincronizarAhora()
                if (feriados.value.isEmpty() || clima.value.isEmpty()) cargarDatosExternos()
            }
        }
    }

    init {
        viewModelScope.launch {
            val usuario = leerUsuarioGuardado()
            sesion.value = if (usuario != null) Sesion.Activa(usuario) else Sesion.SinSesion
            if (usuario != null) sincronizarAhora()
        }
        viewModelScope.launch { cargarDatosExternos() }
        runCatching { conectividad?.registerDefaultNetworkCallback(callbackRed) }
    }

    override fun onCleared() {
        runCatching { conectividad?.unregisterNetworkCallback(callbackRed) }
        super.onCleared()
    }

    fun cambiarTema(modo: ModoTema) {
        ajustes.modoTema = modo
        modoTema.value = modo
    }

    fun descartarAvisos() {
        avisos.value = emptyList()
    }

    private fun guardarUsuario(usuario: Usuario) {
        prefs.edit()
            .putLong(CLAVE_USUARIO, usuario.id)
            .putString(CLAVE_NOMBRE, usuario.nombre)
            .putString(CLAVE_CORREO, usuario.correo)
            .putString(CLAVE_ROL, usuario.rol.name)
            .apply()
    }

    private fun leerUsuarioGuardado(): Usuario? {
        val id = prefs.getLong(CLAVE_USUARIO, -1L)
        if (id < 0) return null
        val nombre = prefs.getString(CLAVE_NOMBRE, null) ?: return null
        val correo = prefs.getString(CLAVE_CORREO, null) ?: return null
        val rolStr = prefs.getString(CLAVE_ROL, null) ?: return null
        val rol = runCatching { Rol.valueOf(rolStr) }.getOrNull() ?: return null
        return Usuario(id = id, nombre = nombre, correo = correo, rol = rol, sal = "", hashClave = "")
    }

    // ---- Sincronización ----

    fun sincronizar() {
        viewModelScope.launch { sincronizarAhora() }
    }

    /**
     * 1) Envía en orden las operaciones pendientes.
     */
    private suspend fun sincronizarAhora(): Map<Long, String> {
        if (sesion.value !is Sesion.Activa) return emptyMap()
        return mutexSync.withLock {
            estadoServidor.value = EstadoServidor.Sincronizando
            val errores = mutableMapOf<Long, String>()
            var sinRed = false

            for (p in dao.pendientes()) {
                when (val envio = enviar(p)) {
                    Envio.Enviada -> dao.quitarPendiente(p.id)
                    Envio.SinRed -> {
                        sinRed = true
                        break
                    }
                    is Envio.Rechazada -> {
                        dao.quitarPendiente(p.id)
                        descartarLocal(p)
                        errores[p.id] = envio.mensaje
                        avisos.update { it + envio.mensaje }
                    }
                }
            }

            if (sinRed) {
                estadoServidor.value = EstadoServidor.SinConexion("Sin conexión con el servidor.")
            } else {
                val eventosR = ApiClient.listarEventos()
                val requerimientosR = ApiClient.listarRequerimientosPendientes()
                val solicitudesR = ApiClient.listarSolicitudes()
                val archivosR = ApiClient.listarArchivos()
                val fallo = listOf(eventosR, requerimientosR, solicitudesR, archivosR).firstOrNull { it.isFailure }
                if (fallo == null) {
                    reemplazarCopiaLocal(
                        eventosR.getOrThrow(),
                        requerimientosR.getOrThrow(),
                        solicitudesR.getOrThrow(),
                        archivosR.getOrThrow()
                    )
                    estadoServidor.value = EstadoServidor.Conectado(LocalTime.now())
                } else {
                    estadoServidor.value = EstadoServidor.SinConexion(
                        fallo.exceptionOrNull()?.message ?: "No se pudo sincronizar."
                    )
                }
            }
            errores
        }
    }

    /**
     * Reemplaza la copia local por lo que tiene el servidor.
     */
    private suspend fun reemplazarCopiaLocal(
        eventos: List<Evento>,
        requerimientos: List<Requerimiento>,
        solicitudes: List<SolicitudEspacio>,
        archivos: List<Archivo>
    ) {
        db.withTransaction {
            if (dao.totalPendientes() > 0) return@withTransaction
            val motivosLocales = dao.solicitudesUnaVez().associate { it.id to it.motivoRechazo }
            dao.borrarEventos()
            dao.guardarEventos(eventos)
            dao.borrarRequerimientos()
            dao.guardarRequerimientos(requerimientos)
            dao.borrarSolicitudes()
            dao.guardarSolicitudes(
                solicitudes.map { s ->
                    if (s.estado == EstadoSolicitud.RECHAZADA && s.motivoRechazo == null) {
                        s.copy(motivoRechazo = motivosLocales[s.id])
                    } else s
                }
            )
            dao.borrarArchivos()
            dao.guardarArchivos(archivos)
            idsRemotos.clear()
        }
    }

    /** Envía una operación pendiente al backend según su tipo. */
    private suspend fun enviar(p: Pendiente): Envio {
        return try {
            val d = JSONObject(p.datos)
            // Un id negativo es temporal: se traduce al id real si el servidor ya lo confirmó.
            fun idReal(clave: String): Long? = d.getLong(clave).let { if (it >= 0) it else idsRemotos[it] }
            val sinOrigen = Envio.Enviada // el elemento original no llegó al servidor: no hay nada que enviar

            val resultado: Result<Any?> = when (p.tipo) {
                Pendiente.EVENTO -> ApiClient.crearEvento(
                    d.getString("titulo"), d.getString("descripcion"),
                    LocalDate.parse(d.getString("fecha")), Prioridad.valueOf(d.getString("prioridad")),
                    d.getLong("usuarioId")
                )
                Pendiente.REQ_CREAR -> ApiClient.crearRequerimiento(
                    d.getString("titulo"), d.getString("descripcion"),
                    Prioridad.valueOf(d.getString("prioridad")), d.getLong("usuarioId")
                ).onSuccess { idsRemotos[p.localId] = it.id }
                Pendiente.REQ_MARCAR -> {
                    val id = idReal("id") ?: return sinOrigen
                    ApiClient.marcarRequerimiento(id, d.getBoolean("completado"))
                }
                Pendiente.SOL_CREAR -> ApiClient.crearSolicitud(
                    Espacio.valueOf(d.getString("espacio")), d.getLong("usuarioId"),
                    Ciclo.valueOf(d.getString("ciclo")), LocalDate.parse(d.getString("fecha")),
                    LocalTime.parse(d.getString("inicio")), LocalTime.parse(d.getString("fin")),
                    d.getString("motivo"), d.getBoolean("flexible")
                ).onSuccess { idsRemotos[p.localId] = it.id }
                Pendiente.SOL_APROBAR -> {
                    val id = idReal("id") ?: return sinOrigen
                    ApiClient.aprobarSolicitud(id)
                }
                Pendiente.SOL_RECHAZAR -> {
                    val id = idReal("id") ?: return sinOrigen
                    ApiClient.rechazarSolicitud(id, d.getString("motivo"))
                }
                Pendiente.ARCH_REGISTRAR -> ApiClient.registrarArchivo(
                    d.getLong("usuarioId"), d.getString("nombre"),
                    d.getString("nombreInterno"), d.getLong("tamanoBytes")
                ).onSuccess { idsRemotos[p.localId] = it.id }
                Pendiente.ARCH_ELIMINAR -> {
                    val id = idReal("id") ?: return sinOrigen
                    ApiClient.eliminarArchivo(id)
                }
                else -> return Envio.Rechazada("Operación desconocida (${p.tipo}).")
            }

            resultado.fold(
                onSuccess = { Envio.Enviada },
                onFailure = {
                    if (it is SinConexionException) Envio.SinRed
                    else Envio.Rechazada(it.message ?: "El servidor rechazó el cambio.")
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Envio.Rechazada("No se pudo leer un cambio pendiente.")
        }
    }

    /** Si el servidor rechaza el registro de una foto, se borra el archivo que había quedado en el teléfono. */
    private suspend fun descartarLocal(p: Pendiente) {
        if (p.tipo != Pendiente.ARCH_REGISTRAR) return
        val nombre = runCatching { JSONObject(p.datos).getString("nombreInterno") }.getOrNull() ?: return
        withContext(Dispatchers.IO) {
            File(AlmacenArchivos.carpeta(getApplication<Application>()), nombre).delete()
        }
    }

    private fun idTemporal(): Long {
        ultimoTemporal = minOf(-System.currentTimeMillis(), ultimoTemporal - 1)
        return ultimoTemporal
    }

    /**
     * Guarda el cambio en la copia local y en la cola y luego intenta enviarlo.
     */
    private fun registrarOperacion(
        onResultado: (String?) -> Unit,
        pendiente: Pendiente,
        aplicarLocal: suspend () -> Unit
    ) {
        viewModelScope.launch {
            val id = db.withTransaction {
                aplicarLocal()
                dao.encolar(pendiente)
            }
            onResultado(sincronizarAhora()[id])
        }
    }

    // ---- Feriados y clima (APIs externas) ----

    private suspend fun cargarDatosExternos() {
        val anio = LocalDate.now().year
        val mapa = LinkedHashMap<LocalDate, String>()
        for (a in listOf(anio, anio + 1)) ApiExterna.feriados(a).onSuccess { mapa.putAll(it) }
        if (mapa.isNotEmpty()) feriados.value = mapa
        ApiExterna.clima().onSuccess { clima.value = it }
    }

    // ---- Autenticación ----

    /** onResultado recibe un mensaje de error o null si la cuenta ya se creo */
    fun registrar(nombre: String, correo: String, clave: String, rol: Rol, onResultado: (String?) -> Unit) {
        if (rol == Rol.ADMINISTRADOR) {
            onResultado("Las cuentas de administrador las crea el colegio.")
            return
        }
        viewModelScope.launch {
            val res = ApiClient.registrar(nombre.trim(), correo.trim().lowercase(), clave, rol)
            res.fold(
                onSuccess = {
                    avisoLogin.value = "Cuenta creada. Inicia sesión con tus credenciales."
                    onResultado(null)
                },
                onFailure = { onResultado(it.message ?: "No se pudo registrar la cuenta.") }
            )
        }
    }

    /** onResultado recibe un mensaje de error o null si la sesion ya se inicio. Iniciar sesión requiere conexión. */
    fun iniciarSesion(correo: String, clave: String, onResultado: (String?) -> Unit) {
        viewModelScope.launch {
            val res = ApiClient.login(correo.trim().lowercase(), clave)
            res.fold(
                onSuccess = { usuario ->
                    guardarUsuario(usuario)
                    avisoLogin.value = null
                    sesion.value = Sesion.Activa(usuario)
                    onResultado(null)
                    sincronizarAhora()
                },
                onFailure = { onResultado(it.message ?: "Correo o contraseña incorrectos.") }
            )
        }
    }

    /** Cierra la sesión. La copia local y los cambios pendientes se conservan para no perder datos. */
    fun cerrarSesion() {
        prefs.edit().clear().apply()
        sesion.value = Sesion.SinSesion
        estadoServidor.value = EstadoServidor.Desconocido
    }

    // ---- Eventos y requerimientos ----

    fun registrarEvento(
        titulo: String,
        descripcion: String,
        fecha: LocalDate,
        prioridad: Prioridad,
        responsable: String,
        onResultado: (String?) -> Unit
    ) {
        val usuario = usuarioActual ?: return onResultado("Debes iniciar sesión.")
        val temporal = idTemporal()
        val datos = JSONObject()
            .put("titulo", titulo.trim())
            .put("descripcion", descripcion.trim())
            .put("fecha", fecha.toString())
            .put("prioridad", prioridad.name)
            .put("usuarioId", usuario.id)
        registrarOperacion(onResultado, Pendiente(tipo = Pendiente.EVENTO, datos = datos.toString(), localId = temporal)) {
            dao.guardarEvento(
                Evento(
                    id = temporal, titulo = titulo.trim(), descripcion = descripcion.trim(),
                    fecha = fecha, prioridad = prioridad, responsable = usuario.nombre
                )
            )
        }
    }

    fun agregarRequerimiento(titulo: String, descripcion: String, prioridad: Prioridad, encargado: String) {
        val usuario = usuarioActual ?: return
        val temporal = idTemporal()
        val datos = JSONObject()
            .put("titulo", titulo.trim())
            .put("descripcion", descripcion.trim())
            .put("prioridad", prioridad.name)
            .put("usuarioId", usuario.id)
        registrarOperacion({}, Pendiente(tipo = Pendiente.REQ_CREAR, datos = datos.toString(), localId = temporal)) {
            dao.guardarRequerimiento(
                Requerimiento(
                    id = temporal, titulo = titulo.trim(), descripcion = descripcion.trim(),
                    prioridad = prioridad, encargado = usuario.nombre
                )
            )
        }
    }

    fun alternarRequerimiento(id: Long) {
        val actual = requerimientos.value.firstOrNull { it.id == id } ?: return
        val nuevo = !actual.completado
        val datos = JSONObject().put("id", id).put("completado", nuevo)
        registrarOperacion({}, Pendiente(tipo = Pendiente.REQ_MARCAR, datos = datos.toString())) {
            dao.actualizarRequerimiento(actual.copy(completado = nuevo))
        }
    }

    // ---- Solicitud de espacios ----

    /** onResultado recibe un mensaje de error o null si la solicitud se registro como pendiente */
    fun enviarSolicitud(
        espacio: Espacio,
        solicitante: String,
        ciclo: Ciclo,
        fecha: LocalDate,
        inicio: LocalTime?,
        fin: LocalTime?,
        motivo: String,
        flexible: Boolean,
        onResultado: (String?) -> Unit
    ) {
        val usuario = usuarioActual ?: return onResultado("Debes iniciar sesión para solicitar un espacio.")
        val error = ReglasSolicitud.validar(
            espacio, solicitante, fecha, inicio, fin, motivo, flexible, solicitudes.value, feriados.value
        )
        if (error != null) return onResultado(error)
        if (inicio == null || fin == null) return onResultado("Selecciona el horario.")

        val temporal = idTemporal()
        val datos = JSONObject()
            .put("espacio", espacio.name)
            .put("usuarioId", usuario.id)
            .put("ciclo", ciclo.name)
            .put("fecha", fecha.toString())
            .put("inicio", inicio.toString())
            .put("fin", fin.toString())
            .put("motivo", motivo.trim())
            .put("flexible", flexible)
        registrarOperacion(onResultado, Pendiente(tipo = Pendiente.SOL_CREAR, datos = datos.toString(), localId = temporal)) {
            dao.guardarSolicitud(
                SolicitudEspacio(
                    id = temporal, espacio = espacio, solicitante = usuario.nombre, ciclo = ciclo,
                    fecha = fecha, inicio = inicio, fin = fin, motivo = motivo.trim(), flexible = flexible
                )
            )
        }
    }

    /** Solo el administrador resuelve solicitudes. Rechazar exige un motivo. */
    fun resolverSolicitud(id: Long, aprobar: Boolean, motivo: String? = null, onResultado: (String?) -> Unit) {
        if (usuarioActual?.rol != Rol.ADMINISTRADOR) return onResultado("Solo el administrador puede resolver solicitudes.")
        val solicitud = solicitudes.value.firstOrNull { it.id == id } ?: return onResultado(null)
        if (!aprobar) {
            Validaciones.motivoRechazo(motivo.orEmpty())?.let { return onResultado(it) }
        } else if (ReglasSolicitud.hayConflicto(
                solicitudes.value, solicitud.espacio, solicitud.fecha, solicitud.inicio, solicitud.fin, excluirId = id
            )
        ) {
            return onResultado("No se puede aprobar: se cruza con otra solicitud aprobada.")
        }

        val razon = motivo.orEmpty().trim()
        val datos = JSONObject().put("id", id)
        if (aprobar) {
            registrarOperacion(onResultado, Pendiente(tipo = Pendiente.SOL_APROBAR, datos = datos.toString())) {
                dao.actualizarSolicitud(solicitud.copy(estado = EstadoSolicitud.APROBADA, motivoRechazo = null))
            }
        } else {
            datos.put("motivo", razon)
            registrarOperacion(onResultado, Pendiente(tipo = Pendiente.SOL_RECHAZAR, datos = datos.toString())) {
                dao.actualizarSolicitud(solicitud.copy(estado = EstadoSolicitud.RECHAZADA, motivoRechazo = razon))
            }
        }
    }

    // ---- Fotos ----

    /** Copia la foto al almacenamiento interno (funciona sin conexión) y registra sus datos en el backend */
    fun cargarFoto(uri: Uri, onResultado: (String?) -> Unit) {
        val usuario = usuarioActual ?: return onResultado("Debes iniciar sesión para subir fotos.")
        viewModelScope.launch {
            val archivo = try {
                withContext(Dispatchers.IO) { copiarFoto(uri, usuario) }
            } catch (e: FotoInvalida) {
                return@launch onResultado(e.message)
            }
            val temporal = idTemporal()
            val datos = JSONObject()
                .put("usuarioId", usuario.id)
                .put("nombre", archivo.nombre)
                .put("nombreInterno", archivo.nombreInterno)
                .put("tamanoBytes", archivo.tamanoBytes)
            registrarOperacion(onResultado, Pendiente(tipo = Pendiente.ARCH_REGISTRAR, datos = datos.toString(), localId = temporal)) {
                dao.guardarArchivo(archivo.copy(id = temporal))
            }
        }
    }

    private fun copiarFoto(uri: Uri, usuario: Usuario): Archivo {
        val app = getApplication<Application>()
        val resolver = app.contentResolver

        val mime = resolver.getType(uri).orEmpty().lowercase()
        val extension = when (mime) {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/heic", "image/heif" -> "heic"
            else -> throw FotoInvalida("Solo se pueden subir fotos (JPG, PNG, WebP o HEIC).")
        }
        val nombre = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull() ?: "foto"

        val nombreInterno = "${UUID.randomUUID()}.$extension"
        val destino = File(AlmacenArchivos.carpeta(app), nombreInterno)
        try {
            val entrada = resolver.openInputStream(uri) ?: throw FotoInvalida("No se pudo abrir la foto seleccionada.")
            entrada.use { origen -> destino.outputStream().use { origen.copyTo(it) } }
            if (destino.length() == 0L) throw FotoInvalida("La foto está vacía.")
            if (destino.length() > AlmacenArchivos.MAX_BYTES) throw FotoInvalida("La foto supera el máximo de 15 MB.")
        } catch (e: Exception) {
            destino.delete()
            throw if (e is FotoInvalida) e else FotoInvalida("No se pudo copiar la foto. Intenta nuevamente.")
        }

        return Archivo(
            usuarioId = usuario.id,
            propietario = usuario.nombre,
            nombre = nombre,
            nombreInterno = nombreInterno,
            tamanoBytes = destino.length(),
            subidoEn = System.currentTimeMillis()
        )
    }

    /** Elimina el registro y el archivo fisico. Solo admin o propietario. */
    fun eliminarArchivo(archivo: Archivo) {
        val usuario = usuarioActual ?: return
        if (usuario.rol != Rol.ADMINISTRADOR && archivo.usuarioId != usuario.id) return
        val datos = JSONObject().put("id", archivo.id)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { AlmacenArchivos.archivo(getApplication<Application>(), archivo).delete() }
        }
        registrarOperacion({}, Pendiente(tipo = Pendiente.ARCH_ELIMINAR, datos = datos.toString())) {
            dao.eliminarArchivo(archivo)
        }
    }

    companion object {
        private const val CLAVE_USUARIO = "usuario_id"
        private const val CLAVE_NOMBRE = "usuario_nombre"
        private const val CLAVE_CORREO = "usuario_correo"
        private const val CLAVE_ROL = "usuario_rol"
    }
}
