package app.trombito.rallycopilot.data.comunidad

import app.trombito.rallycopilot.motor.comunidad.MarcaCompartida

/**
 * Las marcas de una pasada de grupo en la columna `marcas` de `pasada_grupo`: `distanciaM:tMs` separadas por `;`, en
 * absolutos (no diferencias: son las mismas cifras del contrato v1 y se leen sin acumular).
 */
internal object CodecMarcasGrupo {
    fun codificar(marcas: List<MarcaCompartida>): String = marcas.joinToString(";") { "${it.distanciaM}:${it.tMs}" }

    /** @throws IllegalArgumentException si el texto está dañado. */
    fun decodificar(texto: String): List<MarcaCompartida> =
        texto.split(';').map {
            val partes = it.split(':')
            require(partes.size == 2) { "Marca no válida" }
            MarcaCompartida(partes[0].toInt(), partes[1].toLong())
        }
}
