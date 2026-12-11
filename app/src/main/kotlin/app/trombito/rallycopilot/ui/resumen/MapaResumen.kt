package app.trombito.rallycopilot.ui.resumen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.analisis.ResumenViaje
import app.trombito.rallycopilot.motor.fuerzas.PicoG
import app.trombito.rallycopilot.ui.analisis.ContenidoMapa
import app.trombito.rallycopilot.ui.analisis.MapaMapLibre
import app.trombito.rallycopilot.ui.analisis.OpcionesMapa

/**
 * El mapa del resumen: recibe el estilo offline, el resumen (segmentos y escala de velocidad), los [picos] de fuerza G
 * (se numeran 1, 2, 3… en este orden) y el índice del pico enfocado (null = ninguno; el mapa se centra en él).
 */
typealias MapaDelResumen =
    @Composable (
        estiloJson: String,
        resumen: ResumenViaje,
        picos: List<PicoG>,
        picoEnfocado: Int?,
        modifier: Modifier,
    ) -> Unit

/**
 * El mapa real: MapLibre con la traza del viaje coloreada por velocidad (el mismo motor y degradado que el análisis de
 * una pasada) y los picos de G como marcadores numerados (rojo el mayor, latón el resto). Sin gestos: va dentro de una
 * lista que se desplaza y no debe robarle el arrastre.
 */
val MapaResumenReal: MapaDelResumen = { estiloJson, resumen, picos, picoEnfocado, modificador ->
    val contenido = remember(resumen) { ContenidoMapa(resumen.segmentos, resumen.escala, null) }
    val opciones =
        remember { OpcionesMapa(interactivo = false, descripcion = R.string.resumen_mapa_descripcion) }
    val densidad = LocalDensity.current.density
    val marcadores = remember { PicosEnElMapa(densidad) }
    val recorrido = remember(resumen) { resumen.segmentos.flatMap { it.puntos } }
    LaunchedEffect(marcadores, picos, picoEnfocado, recorrido) { marcadores.mostrar(picos, picoEnfocado, recorrido) }
    MapaMapLibre(estiloJson, contenido, opciones, modificador, marcadores)
}
