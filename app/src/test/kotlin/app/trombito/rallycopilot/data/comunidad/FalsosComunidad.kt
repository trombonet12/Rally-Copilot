package app.trombito.rallycopilot.data.comunidad

import android.content.Context
import androidx.room.Room
import app.trombito.rallycopilot.data.db.PasadaCeldaEntity
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.data.rejilla.DatosRejilla
import app.trombito.rallycopilot.data.rejilla.FuenteRejilla
import app.trombito.rallycopilot.data.tramos.CodecTramos
import app.trombito.rallycopilot.motor.comunidad.FirmanteSoftware
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.rejilla.CeldaRejilla
import app.trombito.rallycopilot.motor.rejilla.SentidoCelda
import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.time.ZoneId

/** [AlmacenIdentidad] en memoria para los tests. */
class AlmacenIdentidadMemoria : AlmacenIdentidad {
    var guardado: FirmanteSoftware? = null

    override fun leer(): FirmanteSoftware? = guardado

    override fun guardar(firmante: FirmanteSoftware) {
        guardado = firmante
    }

    override fun borrar() {
        guardado = null
    }
}

/** [AjustesComunidad] en memoria para los tests. */
class AjustesComunidadMemoria : AjustesComunidad {
    override var normasAceptadas: Boolean = false
    override var seudonimo: String? = null
    override var color: Int? = null
}

/** Rejilla fija para los tests: una celda con la huella dada. */
class RejillaFalsa(
    celdas: List<CeldaRejilla> = listOf(celda()),
) : FuenteRejilla {
    var datos: DatosRejilla? = DatosRejilla(celdas)

    override suspend fun datos(): DatosRejilla? = datos

    companion object {
        const val CELDA = "es.07.ma-10.c.001"

        fun celda(
            id: String = CELDA,
            huella: String = "h1",
        ) = CeldaRejilla(
            id = id,
            ref = "Ma-10",
            sentido = SentidoCelda.CRECIENTE,
            nombre = "Ma-10 Valldemossa",
            pkDesde = null,
            pkHasta = null,
            longitudM = 1000.0,
            huella = huella,
            traza = listOf(PuntoGeo(39.5, 2.6), PuntoGeo(39.509, 2.6)),
        )
    }
}

/** Un «móvil» de pruebas: su base Room en memoria, su identidad y su repositorio de comunidad. */
class MovilFalso(
    contexto: Context,
    val rejilla: RejillaFalsa = RejillaFalsa(),
    zona: ZoneId = ZoneId.of("UTC"),
    var reloj: Long = INSTANTE,
) {
    val base: RallyDatabase =
        Room.inMemoryDatabaseBuilder(contexto, RallyDatabase::class.java).allowMainThreadQueries().build()
    val ajustes = AjustesComunidadMemoria()
    val almacen = AlmacenIdentidadMemoria()
    val identidades = GestorIdentidad(almacen, ajustes)
    val bloqueos = AlmacenBloqueadosMemoria()
    val repo =
        RepositorioComunidadImpl(
            base,
            rejilla,
            identidades,
            ajustes,
            Dispatchers.Unconfined,
            { reloj },
            { zona },
            {},
            bloqueos,
        )

    /** Guarda una pasada propia por la celda, con curva de 0 a 1000 m. */
    fun pasada(
        totalMs: Long,
        inicio: Long = INSTANTE,
        celdaId: String = RejillaFalsa.CELDA,
        huella: String = "h1",
    ) {
        val marcas =
            listOf(
                MarcaTiempo(0.0, 0),
                MarcaTiempo(500.0, totalMs / 3),
                MarcaTiempo(1000.0, totalMs),
            )
        runBlocking {
            base.rejillaDao().insertar(
                PasadaCeldaEntity(
                    celdaId = celdaId,
                    huella = huella,
                    inicio = inicio,
                    totalMs = totalMs,
                    marcas = CodecTramos.codificarMarcas(marcas),
                ),
            )
        }
    }

    fun cerrar() = base.close()

    companion object {
        /** 2026-12-01T12:00:00Z. */
        const val INSTANTE = 1_796_126_400_000L
    }
}
