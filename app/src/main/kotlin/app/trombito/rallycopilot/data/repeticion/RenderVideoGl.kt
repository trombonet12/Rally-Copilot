package app.trombito.rallycopilot.data.repeticion

import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.data.repeticion.render.AmbienteSolar
import app.trombito.rallycopilot.data.repeticion.render.HitosTramo
import app.trombito.rallycopilot.data.repeticion.render.OpcionesRender
import app.trombito.rallycopilot.data.repeticion.render.PerfilRutaVia
import app.trombito.rallycopilot.data.repeticion.render.RenderizadorVideo
import app.trombito.rallycopilot.data.repeticion.render.RutaVisual
import app.trombito.rallycopilot.data.repeticion.rotulos.RotulosVideo
import app.trombito.rallycopilot.data.repeticion.rotulos.TextosRotulos
import app.trombito.rallycopilot.motor.repeticion.GuionRepeticion
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import javax.inject.Inject

/**
 * [RenderVideo] real: monta el sol del viaje, el perfil de las vías (puentes y túneles), los rótulos y las balizas, y
 * deja el trabajo gráfico a [RenderizadorVideo] (EGL → `MediaCodec` → `MediaMuxer`). Todo en el hilo que lo llama.
 */
class RenderVideoGl
    @Inject
    constructor(
        @ApplicationContext private val contexto: Context,
    ) : RenderVideo {
        @Suppress("LongParameterList")
        override fun renderizar(
            guion: GuionRepeticion,
            datos: DatosRender,
            salida: File,
            escala: Float,
            alProgreso: (Int) -> Unit,
            cancelado: () -> Boolean,
        ) {
            val mapa = File(contexto.filesDir, "mapa")
            val opciones = datos.opciones
            val exageracion = opciones.exageracionVertical
            val geoRuta = guion.ruta.map { guion.proyeccion.aPunto(it.x, it.y) }
            val perfilVia = PerfilRutaVia.cargar(mapa, geoRuta)
            val visual = RutaVisual.de(guion, exageracion, perfilVia)
            val tramos = datos.viaje.viaje.tramos
            val hitos = HitosTramo.de(visual, guion, tramos)
            val sol = AmbienteSolar.de(guion.proyeccion.origen, Instant.ofEpochMilli(datos.viaje.inicioEpochMs))
            val rotulos =
                RotulosVideo(
                    DatosRotulosViaje.construir(
                        TextosRotulos.desde(contexto.resources),
                        ContextCompat.getDrawable(contexto, R.drawable.mascota_rally),
                        guion,
                        datos.viaje,
                        opciones,
                    ),
                    escala,
                )
            try {
                val t0 = System.nanoTime()
                RenderizadorVideo(mapa)
                    .renderizar(
                        guion = guion,
                        salida = salida,
                        desde = 0,
                        cuantos = guion.fotogramas.size,
                        opciones =
                            OpcionesRender(
                                exageracion = exageracion,
                                sol = sol,
                                perfilVia = perfilVia,
                                tramos = tramos,
                                bitrate = (BITRATE_COMPLETO * escala * escala).toInt(),
                                escala = escala,
                                rotulos = rotulos,
                                balizas = DatosRotulosViaje.balizas(guion, datos.viaje, hitos),
                                relieve = datos.relieve,
                                marcador = datos.viaje.marcador,
                            ),
                        alProgreso = { hechos, total -> alProgreso(hechos * PORCENTAJE / total) },
                        cancelado = cancelado,
                    )
                Log.i(TAG, "Render ${guion.formato} x$escala: ${(System.nanoTime() - t0) / NS_POR_S} s")
            } finally {
                rotulos.liberar()
            }
        }

        private companion object {
            const val TAG = "RepeticionGl"
            const val BITRATE_COMPLETO = 8_000_000
            const val PORCENTAJE = 100
            const val NS_POR_S = 1_000_000_000.0
        }
    }
