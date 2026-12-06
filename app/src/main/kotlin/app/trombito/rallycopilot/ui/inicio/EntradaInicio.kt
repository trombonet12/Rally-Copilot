package app.trombito.rallycopilot.ui.inicio

import androidx.annotation.StringRes
import app.trombito.rallycopilot.R

/**
 * Entradas del menú de inicio, en el orden del producto: CONDUCIR y cuatro tarjetas. «Mis carreteras» reúne el mapa,
 * los tramos y los viajes en una sola pantalla con pestañas. «Reconocer» está en el detalle de cada tramo y «Mapas
 * offline» en Ajustes › Mapa.
 */
enum class EntradaInicio(
    @param:StringRes val titulo: Int,
) {
    CONDUCIR(R.string.inicio_conducir),
    MIS_CARRETERAS(R.string.carreteras_acceso),
    GRUPOS(R.string.inicio_grupos),
    PERFIL(R.string.inicio_perfil),
    AJUSTES(R.string.inicio_ajustes),
}
