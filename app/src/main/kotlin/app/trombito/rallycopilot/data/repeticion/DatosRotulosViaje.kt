package app.trombito.rallycopilot.data.repeticion

import android.graphics.drawable.Drawable
import app.trombito.rallycopilot.data.repeticion.render.BalizaMundo
import app.trombito.rallycopilot.data.repeticion.render.Hito
import app.trombito.rallycopilot.data.repeticion.rotulos.DatosRotulos
import app.trombito.rallycopilot.data.repeticion.rotulos.DatosTramo
import app.trombito.rallycopilot.data.repeticion.rotulos.EstiloRotulos
import app.trombito.rallycopilot.data.repeticion.rotulos.FuerzasG
import app.trombito.rallycopilot.data.repeticion.rotulos.PerfilAltitud
import app.trombito.rallycopilot.data.repeticion.rotulos.ResumenFinal
import app.trombito.rallycopilot.data.repeticion.rotulos.TextosRotulos
import app.trombito.rallycopilot.data.repeticion.rotulos.TipoBaliza
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.repeticion.GuionRepeticion
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.motor.repeticion.PuntoRuta
import app.trombito.rallycopilot.motor.repeticion.TramoViaje
import kotlin.math.hypot
import kotlin.math.max

/**
 * Pasa un viaje y su guion a lo que necesitan los rótulos del vídeo: perfil de altitud de la ruta recortada, tramos con
 * su nombre, tarjeta final y las balizas del mundo (salida y meta de cada tramo y picos G, solo los que caen sobre la
 * ruta visible, nunca en una zona recortada). Sin Android salvo los tipos de los rótulos.
 */
internal object DatosRotulosViaje {
    private const val MAX_PUNTOS_PERFIL = 800
    private const val ELEVACION_CINTA_M = 1.5
    private const val SEGUNDOS_TARJETA = 2.0
    private const val VEL_MAX_MIN_MS = 20.0
    private const val VEL_MAX_HOLGURA = 1.1
    private const val MS_POR_S = 1_000.0
    private const val ALTO_BALIZA_M = 8.0

    /** Un pico G solo se enseña si cae a menos de esto (m) de la ruta visible: si no, está en una zona recortada. */
    const val DISTANCIA_MAX_PICO_M = 60.0

    fun construir(
        textos: TextosRotulos,
        logo: Drawable?,
        guion: GuionRepeticion,
        viaje: ViajeParaVideo,
        opciones: OpcionesRepeticion,
    ): DatosRotulos {
        val ruta = guion.ruta
        val tramos = viaje.viaje.tramos
        return DatosRotulos(
            formato = guion.formato,
            textos = textos,
            perfil = perfil(ruta, opciones.exageracionVertical, tramos),
            tramos = tramos.map { DatosTramo(it.nombre) },
            resumen = resumen(guion, viaje, opciones),
            estilo =
                EstiloRotulos(
                    mostrarVelocidad = opciones.mostrarVelocidad,
                    velocidadMaximaMs = max(VEL_MAX_MIN_MS, ruta.maxOf { it.velocidadMs } * VEL_MAX_HOLGURA),
                    logo = logo,
                ),
        )
    }

    fun perfil(
        ruta: List<PuntoRuta>,
        exageracion: Double,
        tramos: List<TramoViaje>,
    ): PerfilAltitud {
        val paso = max(1, ruta.size / MAX_PUNTOS_PERFIL)
        val indices = (ruta.indices step paso).toMutableList()
        if (indices.last() != ruta.lastIndex) indices += ruta.lastIndex
        val tramosM = ArrayList<Double>()
        for (t in tramos) {
            val desde = distanciaEnTiempo(ruta, t.desdeMs)
            val hasta = distanciaEnTiempo(ruta, t.hastaMs)
            if (desde != null && hasta != null && hasta > desde) tramosM += listOf(desde, hasta)
        }
        return PerfilAltitud(
            distanciaM = DoubleArray(indices.size) { ruta[indices[it]].distanciaM },
            alturaM = DoubleArray(indices.size) { (ruta[indices[it]].z - ELEVACION_CINTA_M) / exageracion },
            tramosM = tramosM.toDoubleArray(),
        )
    }

    private fun resumen(
        guion: GuionRepeticion,
        viaje: ViajeParaVideo,
        opciones: OpcionesRepeticion,
    ): ResumenFinal {
        val ruta = guion.ruta
        val distanciaM = ruta.last().distanciaM - ruta.first().distanciaM
        val tiempoMs = ruta.last().tiempoMs - ruta.first().tiempoMs
        val media = if (opciones.mostrarVelocidad && tiempoMs > 0L) distanciaM / (tiempoMs / MS_POR_S) else null
        val records =
            viaje.viaje.tramos.count { t ->
                t.esRecord && distanciaEnTiempo(ruta, t.desdeMs) != null && distanciaEnTiempo(ruta, t.hastaMs) != null
            }
        return ResumenFinal(
            distanciaM = distanciaM,
            tiempoMs = tiempoMs,
            velocidadMediaMs = media,
            records = records,
            fuerzasG = FuerzasG(viaje.gCurva, viaje.gFrenada, viaje.gAceleracion),
            desdeS = (guion.duracionS - SEGUNDOS_TARJETA).coerceAtLeast(0.0),
        )
    }

    /** Las balizas del mundo: salida y meta de cada tramo ([hitos]) y los picos G sobre la ruta visible. */
    fun balizas(
        guion: GuionRepeticion,
        viaje: ViajeParaVideo,
        hitos: List<Hito>,
    ): List<BalizaMundo> {
        val salida = ArrayList<BalizaMundo>()
        for (h in hitos) {
            val tipo = if (h.esMeta) TipoBaliza.META else TipoBaliza.SALIDA
            salida += BalizaMundo(tipo, h.x, h.y, h.z + ALTO_BALIZA_M)
        }
        viaje.viaje.picos.sortedBy { it.segundo }.forEachIndexed { i, pico ->
            val p = guion.proyeccion
            val x = p.x(PuntoGeo(pico.lat, pico.lon))
            val y = p.y(PuntoGeo(pico.lat, pico.lon))
            val cercano = guion.ruta.minByOrNull { hypot(it.x - x, it.y - y) } ?: return@forEachIndexed
            if (hypot(cercano.x - x, cercano.y - y) <= DISTANCIA_MAX_PICO_M) {
                salida += BalizaMundo(TipoBaliza.PICO_G, cercano.x, cercano.y, cercano.z + ALTO_BALIZA_M, i + 1, pico.g)
            }
        }
        return salida
    }

    /** Metros de arco de la ruta en el instante [ms]; null si el instante cae fuera de la ruta visible. */
    private fun distanciaEnTiempo(
        ruta: List<PuntoRuta>,
        ms: Long,
    ): Double? {
        if (ms < ruta.first().tiempoMs || ms > ruta.last().tiempoMs) return null
        val i = ruta.indexOfFirst { it.tiempoMs >= ms }
        return if (i < 0) null else ruta[i].distanciaM
    }
}
