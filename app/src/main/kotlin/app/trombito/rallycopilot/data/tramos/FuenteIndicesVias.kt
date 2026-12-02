package app.trombito.rallycopilot.data.tramos

import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.data.vias.CargadorPk
import app.trombito.rallycopilot.data.vias.DatosVias
import app.trombito.rallycopilot.data.vias.FuenteVias
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.EjesCarreteras
import app.trombito.rallycopilot.motor.vias.IndicePuntosKm
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.TroceadorVias
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Los índices que necesita el troceado: las vías y, si hay archivo de hitos, los puntos kilométricos. Los [ejes] de
 * las carreteras (PK y sentido de cada tramo) se construyen perezosamente una vez y se comparten.
 */
class IndicesDeVias(
    val vias: IndiceVias,
    val pk: IndicePuntosKm?,
    /** Origen del PK de las carreteras sin hitos (la capital de la región; Palma por defecto). */
    val origenPk: PuntoGeo = EjesCarreteras.PALMA,
) {
    val ejes: EjesCarreteras by lazy { EjesCarreteras(vias.vias, pk, origenPk) }

    /** Un troceador de viajes con estos índices; [minLongitudM] por defecto es el del troceado normal. */
    fun troceador(minLongitudM: Double? = null): TroceadorVias =
        if (minLongitudM == null) {
            TroceadorVias(vias, pk, ejes = ejes)
        } else {
            TroceadorVias(vias, pk, minLongitudM = minLongitudM, ejes = ejes)
        }
}

/** De dónde salen los índices del troceado. */
fun interface FuenteIndicesVias {
    /** Null si no hay vías instaladas (sin ellas no se puede trocear: se reintenta más adelante). */
    suspend fun indices(): IndicesDeVias?

    /**
     * Los índices para trabajar sobre la traza [puntos]. Con una sola región, los de siempre ([indices]); con varias,
     * solo las vías y los hitos de las regiones que atraviesa, con el origen de PK de su primera región.
     */
    suspend fun indicesParaRuta(puntos: List<PuntoGeo>): IndicesDeVias? = indices()
}

/** Los índices de los datos instalados, los mismos que usan la vía actual y las notas. */
@Singleton
class FuenteIndicesViasOsm
    @Inject
    constructor(
        private val vias: FuenteVias,
        private val pk: CargadorPk,
        private val region: RegionActiva,
    ) : FuenteIndicesVias {
        private class Memoria(
            val vias: IndiceVias,
            val pk: IndicePuntosKm?,
            val indices: IndicesDeVias,
        )

        @Volatile
        private var memoria: Memoria? = null

        /** Reutiliza los mismos [IndicesDeVias] (y sus ejes) mientras los datos cargados no cambien. */
        override suspend fun indices(): IndicesDeVias? {
            val datos = vias.datos() ?: return null
            return montar(datos, pk.indice(), region.region().origenPk)
        }

        override suspend fun indicesParaRuta(puntos: List<PuntoGeo>): IndicesDeVias? =
            if (vias.variasRegiones()) indicesDeRegiones(puntos) else indices()

        private suspend fun indicesDeRegiones(puntos: List<PuntoGeo>): IndicesDeVias? {
            val datos = vias.datosRuta(puntos, MARGEN_RUTA_M) ?: return null
            val regiones = region.regionesDeRuta(puntos)
            val origen = (regiones.firstOrNull() ?: region.region()).origenPk
            return montar(datos, pk.indiceDe(regiones), origen)
        }

        private fun montar(
            datos: DatosVias,
            indicePk: IndicePuntosKm?,
            origen: PuntoGeo,
        ): IndicesDeVias {
            val actual = memoria
            val vigente =
                actual != null &&
                    actual.vias === datos.indice &&
                    actual.pk === indicePk &&
                    actual.indices.origenPk == origen
            return if (actual != null && vigente) {
                actual.indices
            } else {
                IndicesDeVias(datos.indice, indicePk, origen).also { memoria = Memoria(datos.indice, indicePk, it) }
            }
        }

        private companion object {
            /** Margen alrededor de la traza con el que se piden las vías de las regiones. */
            const val MARGEN_RUTA_M = 300.0
        }
    }
