package app.trombito.rallycopilot.data.region

import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.CapaRegion
import app.trombito.rallycopilot.motor.region.CapasRegion
import app.trombito.rallycopilot.motor.region.EstimacionSatelite
import app.trombito.rallycopilot.motor.region.IndiceRegiones
import app.trombito.rallycopilot.motor.region.NivelSatelite
import app.trombito.rallycopilot.motor.region.Region
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** La descarga por capas (relieve y satélite) vista desde la pantalla: tamaños, progreso por capa y órdenes. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AdaptadorGestorRegionesCapasTest {
    private val an = Region("es-an", "Andalucía", Rectangulo(oeste = -7.6, sur = 36.0, este = -1.6, norte = 38.7))
    private val ib = Region("es-ib", "Illes Balears", Rectangulo(oeste = 2.30, sur = 39.26, este = 3.50, norte = 39.97))
    private val indice = IndiceRegiones(emptyList(), listOf(ib, an))

    private fun disponible(
        id: String,
        instalacion: InstalacionRegion? = null,
    ) = RegionDisponible(id, "Región $id", 1_000, 300, instalacion)

    private fun instalacion(
        relieve: Boolean = false,
        actualizable: Boolean = false,
    ) = InstalacionRegion(
        "abcd1234",
        1_000,
        5L,
        actualizable,
        legado = false,
        opcionalesPendientes = !relieve,
        relieveInstalado = relieve,
    )

    private class Ordenes {
        val instalarCapas = mutableListOf<Triple<String, Boolean, Boolean>>()
        val quitarRelieve = mutableListOf<String>()
        val pedirSatelite = mutableListOf<Pair<String, NivelSatelite>>()
        val quitarSatelite = mutableListOf<String>()
        val cancelarSatelite = mutableListOf<String>()
        var cancelarPacks = 0
    }

    private fun adaptador(
        datos: MutableStateFlow<EstadoRegiones>,
        satelite: MutableStateFlow<EstadoSatelite> = MutableStateFlow(EstadoSatelite()),
        ordenes: Ordenes = Ordenes(),
    ) = AdaptadorGestorRegiones(
        datos,
        { indice },
        CoroutineScope(UnconfinedTestDispatcher()),
        {},
        {},
        {},
        {},
        satelite,
        { id, relieve, actualizar -> ordenes.instalarCapas += Triple(id, relieve, actualizar) },
        { ordenes.quitarRelieve += it },
        { id, nivel -> ordenes.pedirSatelite += id to nivel },
        { ordenes.quitarSatelite += it },
        { ordenes.cancelarSatelite += it },
        { ordenes.cancelarPacks++ },
    )

    @Test
    fun `cada region sale con el tamano estimado de los dos niveles de satelite`() {
        val estado =
            AdaptadorGestorRegiones.aEstado(
                EstadoRegiones(hayIndice = true, disponibles = listOf(disponible("es-ib"), disponible("es-an"))),
                indice,
            )

        val baleares = checkNotNull(estado.porId("es-ib"))
        val general = EstimacionSatelite.bytes(ib, NivelSatelite.GENERAL)
        val detallado = EstimacionSatelite.bytes(ib, NivelSatelite.DETALLADO)
        assertEquals(general, baleares.bytesParaSatelite(NivelSatelite.GENERAL))
        assertEquals(detallado, baleares.bytesParaSatelite(NivelSatelite.DETALLADO))
        assertTrue("el detallado pesa más que el general", detallado > general)
        assertTrue(general > 0)
        assertEquals(0L, baleares.bytesParaSatelite(NivelSatelite.NINGUNO))
        assertEquals(NivelSatelite.NINGUNO, baleares.sateliteInstalado)
    }

    @Test
    fun `con el general instalado el detallado solo cuenta lo que falta`() {
        val satelite =
            EstadoSatelite(
                mapOf("es-ib" to EstadoSateliteRegion(NivelSatelite.GENERAL, bytes = 5_000_000L)),
                espacioDisponible = 9_000_000_000L,
            )

        val estado =
            AdaptadorGestorRegiones.aEstado(
                EstadoRegiones(disponibles = listOf(disponible("es-ib"))),
                indice,
                satelite,
            )

        val baleares = checkNotNull(estado.porId("es-ib"))
        assertEquals(NivelSatelite.GENERAL, baleares.sateliteInstalado)
        assertEquals(5_000_000L, baleares.bytesSateliteInstalado)
        assertEquals(0L, baleares.bytesParaSatelite(NivelSatelite.GENERAL))
        assertEquals(
            EstimacionSatelite.bytes(ib, NivelSatelite.DETALLADO, NivelSatelite.GENERAL),
            baleares.bytesParaSatelite(NivelSatelite.DETALLADO),
        )
        assertEquals(9_000_000_000L, estado.espacioSatelite)
    }

    @Test
    fun `una region sin datos publicados no estima satelite`() {
        val pronto = RegionDisponible("es-an", "A", 0, 0, null, disponible = false)
        val datos = EstadoRegiones(disponibles = listOf(pronto))

        val estado = AdaptadorGestorRegiones.aEstado(datos, indice)

        assertTrue(checkNotNull(estado.porId("es-an")).bytesSatelite.isEmpty())
    }

    @Test
    fun `el relieve instalado sale marcado`() {
        val datos = EstadoRegiones(disponibles = listOf(disponible("es-ib", instalacion(relieve = true))))

        val estado = AdaptadorGestorRegiones.aEstado(datos, indice)

        assertTrue(checkNotNull(estado.porId("es-ib")).relieveInstalado)
    }

    @Test
    fun `el progreso sale por capa y el del satelite aparte`() {
        val datos =
            EstadoRegiones(
                disponibles = listOf(disponible("es-ib"), disponible("es-an")),
                descarga =
                    DescargaRegion(
                        "es-an",
                        hechos = 450,
                        totales = 1_000,
                        capas =
                            listOf(
                                ProgresoCapa(CapaRegion.DATOS, 400, 800),
                                ProgresoCapa(CapaRegion.RELIEVE, 50, 200),
                            ),
                    ),
            )
        val satelite =
            EstadoSatelite(
                mapOf("es-ib" to EstadoSateliteRegion(progreso = ProgresoSatelite(30, 120, esperando = true))),
            )

        val estado = AdaptadorGestorRegiones.aEstado(datos, indice, satelite)

        val andalucia = checkNotNull(estado.porId("es-an"))
        assertEquals(0.5f, checkNotNull(andalucia.capas.datos), 1e-6f)
        assertEquals(0.25f, checkNotNull(andalucia.capas.relieve), 1e-6f)
        assertNull(andalucia.capas.satelite)
        assertTrue(andalucia.descargandoAlgo)
        val baleares = checkNotNull(estado.porId("es-ib"))
        assertNull(baleares.capas.datos)
        assertEquals(0.25f, checkNotNull(baleares.capas.satelite), 1e-6f)
        assertTrue(baleares.capas.sateliteEsperando)
        assertFalse("el satélite no es una descarga de packs", baleares.descargando)
        assertTrue(baleares.descargandoAlgo)
    }

    @Test
    fun `descargar capas en una region nueva instala con relieve y pide el satelite`() {
        val ordenes = Ordenes()
        val datos = MutableStateFlow(EstadoRegiones(disponibles = listOf(disponible("es-an"))))
        val adaptador = adaptador(datos, ordenes = ordenes)

        adaptador.descargarCapas("es-an", CapasRegion(relieve = true, satelite = NivelSatelite.GENERAL))

        assertEquals(listOf(Triple("es-an", true, false)), ordenes.instalarCapas)
        assertEquals(listOf("es-an" to NivelSatelite.GENERAL), ordenes.pedirSatelite)
    }

    @Test
    fun `descargar solo el satelite de una region instalada no toca los packs`() {
        val ordenes = Ordenes()
        val instalada = disponible("es-ib", instalacion(relieve = true))
        val datos = MutableStateFlow(EstadoRegiones(disponibles = listOf(instalada)))
        val adaptador = adaptador(datos, ordenes = ordenes)

        adaptador.descargarCapas("es-ib", CapasRegion(relieve = true, satelite = NivelSatelite.DETALLADO))

        assertTrue(ordenes.instalarCapas.isEmpty())
        assertEquals(listOf("es-ib" to NivelSatelite.DETALLADO), ordenes.pedirSatelite)
    }

    @Test
    fun `anadir el relieve a una region instalada baja solo lo que falta`() {
        val ordenes = Ordenes()
        val datos = MutableStateFlow(EstadoRegiones(disponibles = listOf(disponible("es-ib", instalacion()))))
        val adaptador = adaptador(datos, ordenes = ordenes)

        adaptador.descargarCapas("es-ib", CapasRegion(relieve = true))

        assertEquals(listOf(Triple("es-ib", true, false)), ordenes.instalarCapas)
        assertTrue(ordenes.pedirSatelite.isEmpty())
    }

    @Test
    fun `una region con actualizacion se actualiza a la vez que se anade el relieve`() {
        val ordenes = Ordenes()
        val conCambios = disponible("es-ib", instalacion(actualizable = true))
        val datos = MutableStateFlow(EstadoRegiones(disponibles = listOf(conCambios)))
        val adaptador = adaptador(datos, ordenes = ordenes)

        adaptador.descargarCapas("es-ib", CapasRegion(relieve = true))

        assertEquals(listOf(Triple("es-ib", true, true)), ordenes.instalarCapas)
    }

    @Test
    fun `pedir un nivel de satelite que ya esta instalado o menos no baja nada`() {
        val ordenes = Ordenes()
        val completo = mapOf("es-ib" to EstadoSateliteRegion(NivelSatelite.DETALLADO))
        val satelite = MutableStateFlow(EstadoSatelite(completo))
        val instalada = disponible("es-ib", instalacion(relieve = true))
        val datos = MutableStateFlow(EstadoRegiones(disponibles = listOf(instalada)))
        val adaptador = adaptador(datos, satelite, ordenes)

        adaptador.descargarCapas("es-ib", CapasRegion(relieve = true, satelite = NivelSatelite.GENERAL))
        adaptador.descargarCapas("es-ib", CapasRegion(relieve = true, satelite = NivelSatelite.DETALLADO))
        adaptador.descargarCapas("es-ib", CapasRegion())

        assertTrue(ordenes.instalarCapas.isEmpty())
        assertTrue(ordenes.pedirSatelite.isEmpty())
    }

    @Test
    fun `una region no disponible o desconocida no descarga capas`() {
        val ordenes = Ordenes()
        val datos =
            MutableStateFlow(
                EstadoRegiones(disponibles = listOf(RegionDisponible("es-an", "A", 0, 0, null, disponible = false))),
            )
        val adaptador = adaptador(datos, ordenes = ordenes)

        adaptador.descargarCapas("es-an", CapasRegion(relieve = true, satelite = NivelSatelite.GENERAL))
        adaptador.descargarCapas("es-xx", CapasRegion(relieve = true))

        assertTrue(ordenes.instalarCapas.isEmpty())
        assertTrue(ordenes.pedirSatelite.isEmpty())
    }

    @Test
    fun `quitar una capa pide solo esa capa`() {
        val ordenes = Ordenes()
        val adaptador = adaptador(MutableStateFlow(EstadoRegiones()), ordenes = ordenes)

        adaptador.quitarCapa("es-ib", CapaRegion.RELIEVE)
        adaptador.quitarCapa("es-ib", CapaRegion.SATELITE)

        assertEquals(listOf("es-ib"), ordenes.quitarRelieve)
        assertEquals(listOf("es-ib"), ordenes.quitarSatelite)
    }

    @Test
    fun `borrar la region borra tambien su satelite`() {
        val ordenes = Ordenes()
        adaptador(MutableStateFlow(EstadoRegiones()), ordenes = ordenes).borrar("es-ib")

        assertEquals(listOf("es-ib"), ordenes.quitarSatelite)
    }

    @Test
    fun `cancelar la descarga para los packs y el satelite de la region`() {
        val ordenes = Ordenes()

        adaptador(MutableStateFlow(EstadoRegiones()), ordenes = ordenes).cancelarDescarga("es-an")

        assertEquals(1, ordenes.cancelarPacks)
        assertEquals(listOf("es-an"), ordenes.cancelarSatelite)
    }

    @Test
    fun `el estado sigue tambien al del satelite`() {
        val satelite = MutableStateFlow(EstadoSatelite())
        val adaptador =
            adaptador(MutableStateFlow(EstadoRegiones(disponibles = listOf(disponible("es-ib")))), satelite)
        assertEquals(NivelSatelite.NINGUNO, checkNotNull(adaptador.estado.value.porId("es-ib")).sateliteInstalado)

        satelite.value = EstadoSatelite(mapOf("es-ib" to EstadoSateliteRegion(NivelSatelite.GENERAL)), 123L)

        assertEquals(NivelSatelite.GENERAL, checkNotNull(adaptador.estado.value.porId("es-ib")).sateliteInstalado)
        assertEquals(123L, adaptador.estado.value.espacioSatelite)
    }
}
