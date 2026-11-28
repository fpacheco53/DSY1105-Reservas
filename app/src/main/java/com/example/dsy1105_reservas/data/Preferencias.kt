package com.example.dsy1105_reservas.data

import android.content.Context

enum class ModoTema { SISTEMA, CLARO, OSCURO }

/** Ajustes de la app guardados en SharedPreferences. */
class Preferencias(context: Context) {
    private val prefs = context.getSharedPreferences("mpaz_ajustes", Context.MODE_PRIVATE)

    var modoTema: ModoTema
        get() = runCatching { ModoTema.valueOf(prefs.getString(TEMA, "").orEmpty()) }
            .getOrDefault(ModoTema.SISTEMA)
        set(valor) = prefs.edit().putString(TEMA, valor.name).apply()

    private companion object {
        const val TEMA = "tema"
    }
}
