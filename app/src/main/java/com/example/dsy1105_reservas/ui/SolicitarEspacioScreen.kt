package com.example.dsy1105_reservas.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import com.example.dsy1105_reservas.TicketViewModel
import com.example.dsy1105_reservas.Validaciones
import com.example.dsy1105_reservas.model.Bloque
import com.example.dsy1105_reservas.model.Ciclo
import com.example.dsy1105_reservas.model.ClimaDia
import com.example.dsy1105_reservas.model.Espacio
import com.example.dsy1105_reservas.model.HorarioEscolar
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

/**
 * Formulario de solicitud de espacios.
 * - En horario de clases: uno o varios bloques seguidos de 45 minutos.
 * - Fuera de clases: horario flexible.
 * Los feriados (Nager.Date) se omiten y, para la cancha, se muestra el pronóstico (Open-Meteo).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SolicitarEspacioScreen(vm: TicketViewModel, innerPadding: PaddingValues) {
    val feriados by vm.feriados.collectAsState()
    val clima by vm.clima.collectAsState()
    val fechas = remember(feriados) {
        HorarioEscolar.proximosDiasHabiles(LocalDate.now(), 30).filter { it !in feriados }.take(10)
    }

    var espacio by remember { mutableStateOf(Espacio.CANCHA) }
    var ciclo by remember { mutableStateOf(Ciclo.PRIMERO) }
    var fecha by remember { mutableStateOf(fechas.first()) }
    var flexible by remember { mutableStateOf(false) }
    var bloque by remember { mutableStateOf<Bloque?>(null) }
    var cantidad by remember { mutableStateOf(2) }
    var inicioLibre by remember { mutableStateOf<LocalTime?>(null) }
    var duracion by remember { mutableStateOf(30) }
    var solicitante by remember { mutableStateOf(vm.usuarioActual?.nombre.orEmpty()) }
    var motivo by remember { mutableStateOf("") }
    var intento by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var exito by remember { mutableStateOf(false) }
    var enviando by remember { mutableStateOf(false) }

    // Si al cargar los feriados la fecha elegida deja de estar disponible, se vuelve a la primera.
    LaunchedEffect(fechas) {
        if (fecha !in fechas) {
            fecha = fechas.first()
            bloque = null
            inicioLibre = null
        }
    }

    val errorSolicitante = if (intento) Validaciones.obligatorio(solicitante, "El solicitante") else null
    val errorMotivo = if (intento) Validaciones.obligatorio(motivo, "El motivo") else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(innerPadding)
            .imePadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Solicitud de espacio", style = MaterialTheme.typography.titleLarge)

        CampoTexto(solicitante, { solicitante = it }, "Solicitante", error = errorSolicitante)
        Selector("Espacio", espacio, Espacio.entries, { it.etiqueta }, { espacio = it }, Modifier.fillMaxWidth())
        Selector("Ciclo", ciclo, Ciclo.entries, { it.etiqueta }, { ciclo = it }, Modifier.fillMaxWidth())
        Selector("Fecha", fecha, fechas, { it.texto() }, {
            fecha = it
            bloque = null
            inicioLibre = null
        }, Modifier.fillMaxWidth())

        if (feriados.isNotEmpty()) {
            Text("Se omiten los feriados.", style = MaterialTheme.typography.bodySmall)
        }
        if (espacio == Espacio.CANCHA) {
            clima[fecha]?.let { TarjetaClima(it) }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilterChip(
                selected = !flexible,
                onClick = { flexible = false },
                label = { Text("En clases (bloques de 45 min)") }
            )
            FilterChip(
                selected = flexible,
                onClick = { flexible = true },
                label = { Text("Fuera de clases (flexible)") }
            )
        }

        if (!flexible) {
            val bloques = HorarioEscolar.bloques(fecha.dayOfWeek)
            Selector(
                "Bloque inicial", bloque, bloques,
                { "${it.numero}: ${it.inicio.texto()} - ${it.fin.texto()}" },
                { bloque = it },
                Modifier.fillMaxWidth()
            )
            Selector(
                "Cantidad de bloques", cantidad, (1..HorarioEscolar.MAX_BLOQUES).toList(),
                { textoCantidad(it) }, { cantidad = it }, Modifier.fillMaxWidth()
            )
            val tramo = bloque?.let { HorarioEscolar.bloquesDesde(fecha.dayOfWeek, it, cantidad) }
            when {
                bloque == null -> Text("Elige el bloque en que empieza la reserva.", style = MaterialTheme.typography.bodySmall)
                tramo == null -> Text(
                    "Desde ese bloque no hay ${textoCantidad(cantidad).lowercase()} seguidos (lo impide el almuerzo o el cierre).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                else -> Text(
                    "Reserva: ${tramo.first().inicio.texto()} - ${tramo.last().fin.texto()} " +
                        "(bloques ${tramo.first().numero} a ${tramo.last().numero})",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else {
            Selector(
                "Hora de inicio", inicioLibre, HorarioEscolar.iniciosFlexibles(fecha.dayOfWeek),
                { it.texto() }, { inicioLibre = it }, Modifier.fillMaxWidth()
            )
            Selector(
                "Duración", duracion, listOf(15, 30, 45, 60, 90),
                { "$it min" }, { duracion = it }, Modifier.fillMaxWidth()
            )
        }

        CampoTexto(motivo, { motivo = it }, "Motivo", error = errorMotivo, singleLine = false)

        AnimatedVisibility(visible = mensaje != null) {
            Text(
                mensaje.orEmpty(),
                color = if (exito) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }

        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = !enviando,
            onClick = {
                intento = true
                val tramo = if (flexible) null else bloque?.let { HorarioEscolar.bloquesDesde(fecha.dayOfWeek, it, cantidad) }
                if (!flexible && bloque != null && tramo == null) {
                    exito = false
                    mensaje = "Desde ese bloque no hay ${textoCantidad(cantidad).lowercase()} seguidos."
                } else {
                    val inicio = if (flexible) inicioLibre else tramo?.first()?.inicio
                    val fin = if (flexible) inicioLibre?.plusMinutes(duracion.toLong()) else tramo?.last()?.fin
                    enviando = true
                    vm.enviarSolicitud(espacio, solicitante, ciclo, fecha, inicio, fin, motivo, flexible) { error ->
                        enviando = false
                        exito = error == null
                        mensaje = error ?: "Solicitud registrada. Queda pendiente de aprobación (si no hay conexión, se enviará al volver la red)."
                        if (exito) {
                            motivo = ""
                            bloque = null
                            inicioLibre = null
                            intento = false
                        }
                    }
                }
            }
        ) {
            if (enviando) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Enviar solicitud")
        }

        val todas by vm.solicitudes.collectAsState()
        val nombre = vm.usuarioActual?.nombre.orEmpty()
        val mias = todas.filter { it.solicitante.equals(nombre, ignoreCase = true) }.sortedByDescending { it.id }.take(10)
        if (mias.isNotEmpty()) {
            Text("Mis solicitudes", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            mias.forEach { TarjetaSolicitud(it) }
        }
    }
}

private fun textoCantidad(n: Int): String = when (n) {
    1 -> "1 bloque (45 min)"
    2 -> "2 bloques (90 min, clase completa)"
    else -> "$n bloques (${n * HorarioEscolar.MINUTOS_BLOQUE} min)"
}

/** Pronóstico del día elegido; advierte si es probable que llueva. */
@Composable
private fun TarjetaClima(dia: ClimaDia) {
    val color = if (dia.lluviaProbable) MaterialTheme.colorScheme.errorContainer
    else MaterialTheme.colorScheme.secondaryContainer
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = color)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Pronóstico ${dia.fecha.texto()}: ${dia.descripcion}", style = MaterialTheme.typography.titleSmall)
            Text(
                "Máx ${dia.maxima?.roundToInt() ?: "-"}° · Mín ${dia.minima?.roundToInt() ?: "-"}° · " +
                    "Lluvia ${dia.probLluvia ?: 0}%",
                style = MaterialTheme.typography.bodySmall
            )
            if (dia.lluviaProbable) {
                Text(
                    "Alta probabilidad de lluvia: considera otro espacio u otro día.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text("Fuente: Open-Meteo", style = MaterialTheme.typography.labelSmall)
        }
    }
}
