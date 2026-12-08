package com.niklan.moskiller

enum class ModoJuego {
    ATAQUE,
    DEFENSA,
    INFINITO
}

enum class TipoMosquito {
    BASE,
    BLINDADO,
    VENENOSO,
    EXPLOSIVO
}

data class NivelConfig(
    val id: Int,
    val modo: ModoJuego,
    val metaBajas: Int,
    val duracionSegundos: Int,
    val tiposPermitidos: List<TipoMosquito>,
    val esEspecial: Boolean = false
)
