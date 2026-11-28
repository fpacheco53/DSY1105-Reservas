package com.example.dsy1105_reservas.model

import java.time.LocalDate

/** Probabilidad de lluvia (%) desde la cual se advierte para espacios al aire libre. */
const val UMBRAL_LLUVIA = 50

data class ClimaDia(
    val fecha: LocalDate,
    val codigo: Int,
    val maxima: Double?,
    val minima: Double?,
    val probLluvia: Int?
) {
    val descripcion: String get() = descripcionClima(codigo)
    val lluviaProbable: Boolean get() = (probLluvia ?: 0) >= UMBRAL_LLUVIA
}

/** Descripción de los códigos meteorológicos WMO que entrega Open-Meteo. */
fun descripcionClima(codigo: Int): String = when (codigo) {
    0 -> "Despejado"
    1 -> "Mayormente despejado"
    2 -> "Parcialmente nublado"
    3 -> "Nublado"
    45, 48 -> "Niebla"
    in 51..57 -> "Llovizna"
    in 61..67 -> "Lluvia"
    in 71..77 -> "Nieve"
    in 80..82 -> "Chubascos"
    85, 86 -> "Chubascos de nieve"
    95, 96, 99 -> "Tormenta eléctrica"
    else -> "Sin información"
}
