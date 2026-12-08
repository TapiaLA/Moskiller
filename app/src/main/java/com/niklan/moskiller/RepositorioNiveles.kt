package com.niklan.moskiller

object RepositorioNiveles {

    val niveles: List<NivelConfig> = listOf(
        // Nivel 1: Introducción en modo ATAQUE solo con mosquitos base
        NivelConfig(
            id = 1,
            modo = ModoJuego.ATAQUE,
            metaBajas = 10,
            duracionSegundos = 30,
            tiposPermitidos = listOf(TipoMosquito.BASE)
        ),
        // Nivel 2: ATAQUE con introducción de mosquitos blindados
        NivelConfig(
            id = 2,
            modo = ModoJuego.ATAQUE,
            metaBajas = 15,
            duracionSegundos = 35,
            tiposPermitidos = listOf(TipoMosquito.BASE, TipoMosquito.BLINDADO)
        ),
        // Nivel 3: Cambio de ritmo a DEFENSA protegiendo a Meowl con venenosos
        NivelConfig(
            id = 3,
            modo = ModoJuego.DEFENSA,
            metaBajas = 14,
            duracionSegundos = 35,
            tiposPermitidos = listOf(TipoMosquito.BASE, TipoMosquito.VENENOSO)
        ),
        // Nivel 4: Regreso a ATAQUE introduciendo mosquitos explosivos
        NivelConfig(
            id = 4,
            modo = ModoJuego.ATAQUE,
            metaBajas = 18,
            duracionSegundos = 40,
            tiposPermitidos = listOf(
                TipoMosquito.BASE,
                TipoMosquito.BLINDADO,
                TipoMosquito.EXPLOSIVO
            )
        ),
        // Nivel 5: DEFENSA táctica combinando blindados y venenosos
        NivelConfig(
            id = 5,
            modo = ModoJuego.DEFENSA,
            metaBajas = 20,
            duracionSegundos = 40,
            tiposPermitidos = listOf(
                TipoMosquito.BASE,
                TipoMosquito.BLINDADO,
                TipoMosquito.VENENOSO
            )
        ),
        // Nivel 6: Evento Especial DEFENSA con todos los tipos de mosquitos
        NivelConfig(
            id = 6,
            modo = ModoJuego.DEFENSA,
            metaBajas = 25,
            duracionSegundos = 45,
            tiposPermitidos = listOf(
                TipoMosquito.BASE,
                TipoMosquito.BLINDADO,
                TipoMosquito.VENENOSO,
                TipoMosquito.EXPLOSIVO
            ),
            esEspecial = true
        )
    )

    fun obtenerNivel(id: Int): NivelConfig {
        return niveles.find { it.id == id } ?: niveles.first()
    }

    fun obtenerConfigInfinito(): NivelConfig {
        return NivelConfig(
            id = 0,
            modo = ModoJuego.INFINITO,
            metaBajas = 0,
            duracionSegundos = 0,
            tiposPermitidos = listOf(
                TipoMosquito.BASE,
                TipoMosquito.BLINDADO,
                TipoMosquito.VENENOSO,
                TipoMosquito.EXPLOSIVO
            ),
            esEspecial = false
        )
    }

    fun siguienteNivelId(nivelActualId: Int): Int {
        val siguiente = nivelActualId + 1
        return if (niveles.any { it.id == siguiente }) siguiente else niveles.first().id
    }
}
