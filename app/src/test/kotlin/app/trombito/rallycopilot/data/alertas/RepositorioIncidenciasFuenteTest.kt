package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.data.datosmapa.ClienteHttp
import app.trombito.rallycopilot.data.datosmapa.ConfigDatosMapa
import app.trombito.rallycopilot.data.datosmapa.EntornoDatosMapa
import app.trombito.rallycopilot.data.datosmapa.ServidorFalso
import app.trombito.rallycopilot.domain.alertas.ErrorIncidencias
import app.trombito.rallycopilot.motor.alertas.CajaGeo
import app.trombito.rallycopilot.motor.alertas.LectorDatex
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.EjesCarreteras
import app.trombito.rallycopilot.motor.vias.HitoKm
import app.trombito.rallycopilot.motor.vias.IndicePuntosKm
import app.trombito.rallycopilot.motor.vias.LocalizadorPk
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.Via
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URL
import java.time.Instant
import java.util.zip.GZIPOutputStream

/** Un DATEX II mínimo: una situación puntual en Mallorca por cada `(id, fin)`; `fin` null = sin fecha de fin. */
internal fun datex(vararg situaciones: Pair<String, String?>): String {
    val cuerpo =
        situaciones.joinToString("") { (id, fin) ->
            val finXml = fin?.let { "<com:overallEndTime>$it</com:overallEndTime>" }.orEmpty()
            """
            <sit:situation id="$id">
              <sit:headerInformation><com:informationStatus>real</com:informationStatus></sit:headerInformation>
              <sit:situationRecord xsi:type="sit:RoadOrCarriagewayOrLaneManagement" id="r$id" version="1">
                <sit:validity>
                  <com:validityStatus>active</com:validityStatus>
                  <com:validityTimeSpecification>
                    <com:overallStartTime>2026-10-01T10:00:00.000+02:00</com:overallStartTime>$finXml
                  </com:validityTimeSpecification>
                </sit:validity>
                <sit:cause>
                  <sit:causeType>roadMaintenance</sit:causeType>
                  <sit:detailedCauseType><sit:roadMaintenanceType>roadworks</sit:roadMaintenanceType></sit:detailedCauseType>
                </sit:cause>
                <sit:locationReference xsi:type="loc:PointLocation">
                  <loc:tpegPointLocation>
                    <loc:point xsi:type="loc:TpegNonJunctionPoint">
                      <loc:pointCoordinates><loc:latitude>39.60</loc:latitude><loc:longitude>2.90</loc:longitude></loc:pointCoordinates>
                    </loc:point>
                  </loc:tpegPointLocation>
                </sit:locationReference>
              </sit:situationRecord>
            </sit:situation>
            """.trimIndent()
        }
    return """<?xml version="1.0" encoding="UTF-8"?>
<d2:payload xmlns:com="http://levelC/schema/3/common" xmlns:loc="http://levelC/schema/3/locationReferencing"
  xmlns:d2="http://levelC/schema/3/d2Payload" xmlns:sit="http://levelC/schema/3/situation"
  xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
<com:publicationTime>2026-11-01T14:19:18.632+01:00</com:publicationTime>
$cuerpo
</d2:payload>"""
}

internal fun gzip(texto: String): ByteArray {
    val salida = ByteArrayOutputStream()
    GZIPOutputStream(salida).use { it.write(texto.toByteArray()) }
    return salida.toByteArray()
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class RepositorioIncidenciasFuenteTest {
    @get:Rule val carpeta = TemporaryFolder()

    private lateinit var entorno: EntornoDatosMapa
    private lateinit var directorio: File
    private var ahoraMs = AHORA_MS

    private val rutaDgt = URL(URL_DATEX_DGT).path

    @Before
    fun preparar() {
        entorno = EntornoDatosMapa(carpeta.newFolder("entorno"))
        directorio = File(carpeta.root, "alertas")
    }

    @After
    fun cerrar() = entorno.close()

    private fun repositorio(
        topeBytes: Long = RepositorioIncidenciasFuente.TOPE_BYTES,
        config: ConfigDatosMapa = entorno.config,
        fuente: FuenteIncidencias = FuenteIncidencias.DGT,
        zonas: () -> List<CajaGeo> = { listOf(LectorDatex.MALLORCA) },
        localizador: suspend () -> LocalizadorPk? = { null },
    ) = RepositorioIncidenciasFuente(
        ClienteHttp.paraDgt(config),
        fuente.url,
        directorio,
        { ahoraMs },
        UnconfinedTestDispatcher(),
        topeBytes,
        zonas,
        fuente,
        localizador,
    )

    private fun servir(
        xml: String,
        codigo: Int = 200,
        comoGzip: Boolean = false,
    ) {
        val bytes = if (comoGzip) gzip(xml) else xml.toByteArray()
        val cabeceras = if (comoGzip) mapOf("Content-Encoding" to "gzip") else emptyMap()
        entorno.servidor.servir(rutaDgt, ServidorFalso.Recurso(bytes, codigo = codigo, cabeceras = cabeceras))
    }

    private fun peticiones() = entorno.servidor.peticionesA(rutaDgt).size

    private fun ids(repo: RepositorioIncidenciasFuente) =
        repo.incidencias.value.incidencias
            .map { it.id }

    @Test
    fun `descarga, lee en streaming y guarda la copia con su instante`() =
        runTest {
            servir(datex("1" to null, "2" to "2026-12-01T10:00:00.000+01:00"), comoGzip = true)
            val repo = repositorio()

            repo.refrescar()

            val vigentes = repo.incidencias.value
            assertEquals(listOf("1", "2"), ids(repo))
            assertEquals(Instant.ofEpochMilli(AHORA_MS), vigentes.obtenidasEn)
            assertNull(vigentes.errorUltimo)
            assertTrue(File(directorio, "incidencias-dgt.xml.gz").isFile)
            assertEquals("$AHORA_MS", File(directorio, "incidencias-dgt.instante").readText())
            assertFalse(File(directorio, "incidencias-dgt.xml.gz.tmp").exists())
        }

    @Test
    fun `una app nueva sin red arranca con la copia y su antiguedad`() =
        runTest {
            servir(datex("1" to null))
            repositorio().refrescar()
            entorno.servidor.apagar()
            ahoraMs += 3 * HORA_MS

            val nuevo = repositorio()
            nuevo.refrescar()

            val vigentes = nuevo.incidencias.value
            assertEquals(listOf("1"), ids(nuevo))
            assertEquals(Instant.ofEpochMilli(AHORA_MS), vigentes.obtenidasEn)
            assertEquals(ErrorIncidencias.SIN_RED, vigentes.errorUltimo)
        }

    @Test
    fun `sin red conserva la copia buena y anota el error`() =
        runTest {
            servir(datex("1" to null))
            val repo = repositorio()
            repo.refrescar()
            entorno.servidor.apagar()
            ahoraMs += CINCO_MIN_MS

            repo.refrescar()

            assertEquals(listOf("1"), ids(repo))
            assertEquals(ErrorIncidencias.SIN_RED, repo.incidencias.value.errorUltimo)
            assertEquals(Instant.ofEpochMilli(AHORA_MS), repo.incidencias.value.obtenidasEn)
        }

    @Test
    fun `un error del servidor no borra la copia`() =
        runTest {
            servir(datex("1" to null))
            val repo = repositorio()
            repo.refrescar()
            servir("", codigo = 503)
            ahoraMs += CINCO_MIN_MS

            repo.refrescar()

            assertEquals(ErrorIncidencias.SERVIDOR, repo.incidencias.value.errorUltimo)
            assertEquals(listOf("1"), ids(repo))
        }

    @Test
    fun `datos que no son DATEX no sustituyen a la copia buena`() =
        runTest {
            servir(datex("1" to null))
            val repo = repositorio()
            repo.refrescar()
            servir("<html><body>Mantenimiento</body></html>")
            ahoraMs += CINCO_MIN_MS

            repo.refrescar()

            assertEquals(ErrorIncidencias.DATOS, repo.incidencias.value.errorUltimo)
            assertEquals(listOf("1"), ids(repo))
            entorno.servidor.apagar()
            val otraVez = repositorio().also { it.refrescar() }
            assertEquals(listOf("1"), ids(otraVez))
        }

    @Test
    fun `las caducadas no se muestran ni de la descarga ni de la copia`() =
        runTest {
            val pasado = Instant.ofEpochMilli(AHORA_MS - HORA_MS).toString()
            val futuro = Instant.ofEpochMilli(AHORA_MS + HORA_MS).toString()
            servir(datex("viva" to null, "caducada" to pasado, "por-caducar" to futuro))
            val repo = repositorio()

            repo.refrescar()

            assertEquals(listOf("viva", "por-caducar"), ids(repo))

            // La caducidad se vuelve a aplicar al leer la copia, con el reloj de ese momento.
            entorno.servidor.apagar()
            ahoraMs += 2 * HORA_MS
            val sinRed = repositorio().also { it.refrescar() }
            assertEquals(listOf("viva"), ids(sinRed))
        }

    @Test
    fun `una respuesta que pasa del tope se rechaza y no se guarda`() =
        runTest {
            servir(datex("1" to null, "2" to null, "3" to null))
            val repo = repositorio(topeBytes = 500)

            repo.refrescar()

            assertEquals(ErrorIncidencias.DEMASIADO_GRANDE, repo.incidencias.value.errorUltimo)
            assertTrue(
                repo.incidencias.value.incidencias
                    .isEmpty(),
            )
            assertFalse(File(directorio, "incidencias-dgt.xml.gz").exists())
            assertFalse(File(directorio, "incidencias-dgt.xml.gz.tmp").exists())
        }

    @Test
    fun `una bomba de gzip tambien se corta por el tope de descomprimido`() =
        runTest {
            servir("<x>" + "a".repeat(200_000) + "</x>", comoGzip = true)
            val repo = repositorio(topeBytes = 50_000)

            repo.refrescar()

            assertEquals(ErrorIncidencias.DEMASIADO_GRANDE, repo.incidencias.value.errorUltimo)
        }

    @Test
    fun `como mucho una descarga cada 5 minutos y 1 minuto tras un fallo`() =
        runTest {
            servir(datex("1" to null))
            val repo = repositorio()
            repo.refrescar()
            ahoraMs += CINCO_MIN_MS - 1
            repo.refrescar()
            assertEquals(1, peticiones())

            ahoraMs += 1
            repo.refrescar()
            assertEquals(2, peticiones())

            servir("", codigo = 500)
            ahoraMs += CINCO_MIN_MS
            repo.refrescar()
            assertEquals(3, peticiones())
            ahoraMs += 59_000
            repo.refrescar()
            assertEquals(3, peticiones())
            ahoraMs += 1_000
            repo.refrescar()
            assertEquals(4, peticiones())
        }

    @Test
    fun `un OutOfMemoryError durante la descarga no tumba la app y conserva la copia`() =
        runTest {
            servir(datex("1" to null))
            val repo = repositorio()
            repo.refrescar()
            ahoraMs += CINCO_MIN_MS
            val sinMemoria = entorno.config.copy(abrirConexion = { throw OutOfMemoryError("prueba") })

            val otro = repositorio(config = sinMemoria)
            otro.refrescar()

            assertEquals(ErrorIncidencias.DEMASIADO_GRANDE, otro.incidencias.value.errorUltimo)
            assertEquals(listOf("1"), ids(otro))
            assertFalse(File(directorio, "incidencias-dgt.xml.gz.tmp").exists())
        }

    @Test
    fun `un feed con DOCTYPE y entidades se rechaza como datos no validos`() =
        runTest {
            servir(
                """<?xml version="1.0"?><!DOCTYPE d [<!ENTITY a "0123456789"><!ENTITY b "&a;&a;&a;&a;&a;&a;&a;&a;">]>
                <d2:payload xmlns:d2="http://levelC/schema/3/d2Payload" xmlns:com="http://levelC/schema/3/common">
                <com:publicationTime>&b;</com:publicationTime></d2:payload>""",
            )
            val repo = repositorio()

            repo.refrescar()

            assertEquals(ErrorIncidencias.DATOS, repo.incidencias.value.errorUltimo)
            assertTrue(ids(repo).isEmpty())
        }

    @Test
    fun `solo habla https con nap dgt es`() {
        val cliente = ClienteHttp.paraDgt(entorno.config)
        assertThrows(IOException::class.java) { cliente.flujo("http://nap.dgt.es/datex2/x.xml", 100) }
        assertThrows(IOException::class.java) { cliente.flujo("https://github.com/datex2/x.xml", 100) }
        assertThrows(IOException::class.java) { cliente.flujo("https://nap.dgt.es.evil.example/x.xml", 100) }
        assertEquals(0, entorno.servidor.peticiones.size)
    }

    /** Un DATEX II v1.0 mínimo como el del SCT: una retención lineal en Barcelona y otra sin coordenadas. */
    private val datexSct =
        """<?xml version="1.0" encoding="UTF-8"?>
        <d2LogicalModel xmlns="http://datex2.eu/schema/1_0/1_0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
        <payloadPublication xsi:type="_0:SituationPublication" xmlns:_0="http://datex2.eu/schema/1_0/1_0">
        <_0:publicationTime>2026-12-02T19:40:38.627+01:00</_0:publicationTime>
        <_0:situation id="GUID-1">
          <_0:headerInformation><_0:informationStatus>real</_0:informationStatus></_0:headerInformation>
          <_0:situationRecord xsi:type="_0:AbnormalTraffic" id="GUID-1-1">
            <_0:validity><_0:validityStatus>active</_0:validityStatus></_0:validity>
            <_0:groupOfLocations><_0:locationContainedInGroup xsi:type="_0:Linear">
              <_0:tpeglinearLocation>
                <_0:tpegDirection>southBound</_0:tpegDirection>
                <_0:to xsi:type="_0:TPEGNonJunctionPoint"><_0:pointCoordinates>
                  <_0:latitude>41.518024</_0:latitude><_0:longitude>2.1498814</_0:longitude>
                </_0:pointCoordinates></_0:to>
                <_0:from xsi:type="_0:TPEGNonJunctionPoint"><_0:pointCoordinates>
                  <_0:latitude>41.511967</_0:latitude><_0:longitude>2.1409872</_0:longitude>
                </_0:pointCoordinates></_0:from>
              </_0:tpeglinearLocation>
            </_0:locationContainedInGroup></_0:groupOfLocations>
          </_0:situationRecord>
        </_0:situation>
        <_0:situation id="GUID-2">
          <_0:headerInformation><_0:informationStatus>real</_0:informationStatus></_0:headerInformation>
          <_0:situationRecord xsi:type="_0:MaintenanceWorks" id="GUID-2-1">
            <_0:validity><_0:validityStatus>active</_0:validityStatus></_0:validity>
            <_0:groupOfLocations><_0:locationContainedInGroup xsi:type="_0:Linear">
              <_0:referencePointLinear/>
            </_0:locationContainedInGroup></_0:groupOfLocations>
          </_0:situationRecord>
        </_0:situation>
        </payloadPublication>
        </d2LogicalModel>"""

    private val cataluna = CajaGeo(latMin = 40.5, lonMin = 0.15, latMax = 42.9, lonMax = 3.35)

    @Test
    fun `una fuente autonomica marca el id y la fuente, tiene su propia copia y descarta lo que no se puede situar`() =
        runTest {
            entorno.servidor.servir(
                URL(FuenteIncidencias.SCT.url).path,
                ServidorFalso.Recurso(datexSct.toByteArray()),
            )
            val repo = repositorio(fuente = FuenteIncidencias.SCT, zonas = { listOf(cataluna) })

            repo.refrescar()

            val incidencias = repo.incidencias.value.incidencias
            assertEquals(listOf("sct:GUID-1"), incidencias.map { it.id })
            assertEquals("SCT", incidencias.single().fuente)
            assertEquals(TipoIncidencia.RETENCION, incidencias.single().tipo)
            assertTrue(File(directorio, "incidencias-sct.xml.gz").isFile)
            assertFalse(File(directorio, "incidencias-dgt.xml.gz").exists())
        }

    /** La situación GUID-2 sin coordenadas, ahora con carretera y PK como las del SCT (C-352, km 17,3). */
    private val datexSctConPk =
        datexSct.replace(
            "<_0:referencePointLinear/>",
            """<_0:referencePointLinear><_0:referencePointPrimaryLocation><_0:referencePoint>
              <_0:roadNumber>C-352</_0:roadNumber><_0:referencePointDistance>17300.0</_0:referencePointDistance>
            </_0:referencePoint></_0:referencePointPrimaryLocation></_0:referencePointLinear>""",
        )

    /** C-352 recta al este desde (41,80; 2,00), con un hito por km desde el km 10. */
    private fun localizadorC352(): LocalizadorPk {
        fun punto(esteM: Double): PuntoGeo {
            val dLon = Math.toDegrees(esteM / (PuntoGeo.RADIO_TIERRA_M * Math.cos(Math.toRadians(41.80))))
            return PuntoGeo(41.80, 2.00 + dLon)
        }
        val puntos = (0..30_000 step 500).map { punto(it.toDouble()) }
        val via = Via(1, "secondary", null, null, null, SentidoUnico.NO, "C-352", null, puntos)
        val hitos = (0..30_000 step 1_000).map { HitoKm("C-352", 10.0 + it / 1_000.0, punto(it.toDouble())) }
        return LocalizadorPk(EjesCarreteras(listOf(via), IndicePuntosKm(hitos)))
    }

    private fun servirSct(xml: String) =
        entorno.servidor.servir(URL(FuenteIncidencias.SCT.url).path, ServidorFalso.Recurso(xml.toByteArray()))

    @Test
    fun `con localizador una situacion sin coordenadas con carretera y PK sale en su posicion`() =
        runTest {
            servirSct(datexSctConPk)
            val repo =
                repositorio(
                    fuente = FuenteIncidencias.SCT,
                    zonas = { listOf(cataluna) },
                    localizador = { localizadorC352() },
                )

            repo.refrescar()

            val incidencias =
                repo.incidencias.value.incidencias
                    .associateBy { it.id }
            assertEquals(setOf("sct:GUID-1", "sct:GUID-2"), incidencias.keys)
            val situada = incidencias.getValue("sct:GUID-2")
            assertEquals(1, situada.puntos.size)
            assertEquals(41.80, situada.puntos.single().lat, 1e-4)
            assertEquals(17.3, situada.pkDesde!!, 1e-9)
        }

    @Test
    fun `si el localizador falla las incidencias con coordenadas siguen saliendo y el feed no se pierde`() =
        runTest {
            servirSct(datexSctConPk)
            val repo =
                repositorio(
                    fuente = FuenteIncidencias.SCT,
                    zonas = { listOf(cataluna) },
                    localizador = { throw OutOfMemoryError("ejes") },
                )

            repo.refrescar()

            assertEquals(
                listOf("sct:GUID-1"),
                repo.incidencias.value.incidencias
                    .map { it.id },
            )
            assertNull(repo.incidencias.value.errorUltimo)
            assertTrue(File(directorio, "incidencias-sct.xml.gz").isFile)
        }

    @Test
    fun `si el localizador falla al leer la copia de disco la app no se cae y las que tienen coordenadas salen`() =
        runTest {
            servirSct(datexSctConPk)
            repositorio(
                fuente = FuenteIncidencias.SCT,
                zonas = { listOf(cataluna) },
                localizador = { localizadorC352() },
            ).refrescar()

            val reabierto =
                repositorio(
                    fuente = FuenteIncidencias.SCT,
                    zonas = { listOf(cataluna) },
                    localizador = { throw IOException("ilegible") },
                )
            reabierto.refrescar()

            assertTrue(ids(reabierto).contains("sct:GUID-1"))
        }

    @Test
    fun `la DGT conserva el id tal cual y se identifica como DGT`() =
        runTest {
            servir(datex("77" to null))
            val repo = repositorio()

            repo.refrescar()

            assertEquals(listOf("77"), ids(repo))
            assertEquals(
                "DGT",
                repo.incidencias.value.incidencias
                    .single()
                    .fuente,
            )
        }

    private companion object {
        const val AHORA_MS = 1_793_000_000_000L
        const val HORA_MS = 3_600_000L
        const val CINCO_MIN_MS = 5 * 60_000L
    }
}
