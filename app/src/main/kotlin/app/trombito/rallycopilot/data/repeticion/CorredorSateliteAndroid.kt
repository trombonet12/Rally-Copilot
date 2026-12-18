package app.trombito.rallycopilot.data.repeticion

import android.content.Context
import app.trombito.rallycopilot.data.detalle.FuenteTeselas
import app.trombito.rallycopilot.data.repeticion.corredor.DescargadorCorredor
import app.trombito.rallycopilot.data.repeticion.corredor.PlanCorredor
import app.trombito.rallycopilot.data.repeticion.corredor.RedAndroid
import app.trombito.rallycopilot.data.repeticion.corredor.ResultadoCorredor
import app.trombito.rallycopilot.domain.repeticion.CalidadSatelite
import app.trombito.rallycopilot.domain.repeticion.RedDisponible
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/**
 * [CorredorSatelite] sobre el almacén de detalle de `filesDir/mapa`: el plan y la descarga son los de
 * [DescargadorCorredor] (Wi-Fi o confirmado, 4 peticiones a la vez y User-Agent del cliente del IGN), y la calidad sin
 * descargar sale de los paquetes de satélite instalados.
 */
class CorredorSateliteAndroid
    @Inject
    constructor(
        @ApplicationContext private val contexto: Context,
        private val fuente: FuenteTeselas,
    ) : CorredorSatelite {
        private val mapa get() = File(contexto.filesDir, "mapa")
        private val red = RedAndroid(contexto)

        private fun descargador() = DescargadorCorredor(mapa, fuente, red)

        override fun planificar(
            ruta: List<PuntoGeo>,
            destacados: List<PuntoGeo>,
        ): PlanCorredor = descargador().planificar(ruta, destacados)

        override fun calidadSinDescargar(plan: PlanCorredor): CalidadSatelite =
            when {
                plan.vacio -> CalidadSatelite.DETALLE_Z18
                File(mapa, "pnoa-mallorca-z17.pmtiles").isFile -> CalidadSatelite.MEDIA_Z17
                File(mapa, "pnoa-mallorca-z16.pmtiles").isFile -> CalidadSatelite.BAJA_Z16
                else -> CalidadSatelite.SIN_SATELITE
            }

        override fun red(): RedDisponible =
            when {
                !red.hayRed() -> RedDisponible.SIN_RED
                red.esMedida() -> RedDisponible.DATOS_MOVILES
                else -> RedDisponible.WIFI
            }

        override suspend fun descargar(
            plan: PlanCorredor,
            permitirDatosMoviles: Boolean,
            alProgreso: suspend (hechas: Int, totales: Int) -> Unit,
        ): ResultadoCorredor =
            descargador().descargar(plan, confirmarTamano = { permitirDatosMoviles }, alProgreso = alProgreso)
    }
