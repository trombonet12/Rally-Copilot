package app.trombito.rallycopilot.data.region

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.IndiceRegiones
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

/** El estado de `data` visto como lo pide la pantalla de regiones, y las órdenes que le llegan. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AdaptadorGestorRegionesTest {
    private val contorno =
        listOf(listOf(PuntoGeo(38.6, 1.1), PuntoGeo(40.1, 1.1), PuntoGeo(40.1, 4.4), PuntoGeo(38.6, 4.4)))
    private val ib =
        Region("es-ib", "Illes Balears", Rectangulo(oeste = 1.1, sur = 38.6, este = 4.4, norte = 40.1), contorno)
    private val an = Region("es-an", "Andalucía", Rectangulo(oeste = -7.6, sur = 36.0, este = -1.6, norte = 38.7))
    private val indice = IndiceRegiones(emptyList(), listOf(ib, an))

    private fun disponible(
        id: String,
        instalacion: InstalacionRegion? = null,
        disponible: Boolean = true,
    ) = RegionDisponible(
        id,
        "Región $id",
        bytesObligatorios = 1_000,
        bytesOpcionales = 300,
        instalacion = instalacion,
        disponible = disponible,
    )

    private fun instalacion(actualizable: Boolean = false) =
        InstalacionRegion("abcd1234", 1_000, 5L, actualizable, legado = false, opcionalesPendientes = false)

    @Test
    fun `cada region sale con su recuadro, contorno, tamanos y estado`() {
        val datos =
            EstadoRegiones(
                hayIndice = true,
                disponibles = listOf(disponible("es-ib", instalacion(actualizable = true)), disponible("es-an")),
            )

        val estado = AdaptadorGestorRegiones.aEstado(datos, indice)

        val baleares = checkNotNull(estado.porId("es-ib"))
        assertEquals(ib.bbox, baleares.bbox)
        assertEquals(contorno, baleares.anillos)
        assertEquals(1_000L, baleares.bytes)
        assertEquals(300L, baleares.bytesRelieve)
        assertTrue(baleares.instalada)
        assertTrue(baleares.actualizable)
        val andalucia = checkNotNull(estado.porId("es-an"))
        assertFalse(andalucia.instalada)
        assertFalse(andalucia.actualizable)
        assertNull(andalucia.progreso)
    }

    @Test
    fun `el progreso es la fraccion de la descarga solo en la region que se baja`() {
        val datos =
            EstadoRegiones(
                disponibles = listOf(disponible("es-ib"), disponible("es-an")),
                descarga = DescargaRegion("es-an", hechos = 250, totales = 1_000),
            )

        val estado = AdaptadorGestorRegiones.aEstado(datos, indice)

        assertEquals(0.25f, checkNotNull(estado.porId("es-an")?.progreso), 1e-6f)
        assertNull(estado.porId("es-ib")?.progreso)
        assertTrue(checkNotNull(estado.porId("es-an")).descargando)
    }

    @Test
    fun `sin indice o con una region que el indice no describe no sale nada`() {
        val datos = EstadoRegiones(disponibles = listOf(disponible("es-ib"), disponible("es-xx")))

        assertTrue(AdaptadorGestorRegiones.aEstado(datos, null).regiones.isEmpty())
        assertEquals(listOf("es-ib"), AdaptadorGestorRegiones.aEstado(datos, indice).regiones.map { it.id })
    }

    private class Ordenes {
        val instalar = mutableListOf<String>()
        val actualizar = mutableListOf<String>()
        val borrar = mutableListOf<String>()
        var indices = 0
    }

    private fun adaptador(
        estado: MutableStateFlow<EstadoRegiones>,
        ordenes: Ordenes,
    ) = AdaptadorGestorRegiones(
        estado,
        { indice },
        CoroutineScope(UnconfinedTestDispatcher()),
        { ordenes.instalar += it },
        { ordenes.actualizar += it },
        { ordenes.borrar += it },
        { ordenes.indices++ },
    )

    @Test
    fun `el estado sigue al del gestor`() {
        val datos = MutableStateFlow(EstadoRegiones(disponibles = listOf(disponible("es-ib"))))
        val adaptador = adaptador(datos, Ordenes())
        assertFalse(checkNotNull(adaptador.estado.value.porId("es-ib")).instalada)

        datos.value = EstadoRegiones(disponibles = listOf(disponible("es-ib", instalacion())))

        assertTrue(checkNotNull(adaptador.estado.value.porId("es-ib")).instalada)
    }

    @Test
    fun `descargar instala si no esta y actualiza si ya estaba instalada`() {
        val datos =
            MutableStateFlow(
                EstadoRegiones(disponibles = listOf(disponible("es-ib", instalacion()), disponible("es-an"))),
            )
        val ordenes = Ordenes()
        val adaptador = adaptador(datos, ordenes)

        adaptador.descargar("es-an")
        adaptador.descargar("es-ib")

        assertEquals(listOf("es-an"), ordenes.instalar)
        assertEquals(listOf("es-ib"), ordenes.actualizar)
    }

    @Test
    fun `una region sin datos publicados sale como no disponible y no se descarga`() {
        val datos =
            MutableStateFlow(
                EstadoRegiones(
                    hayIndice = true,
                    disponibles = listOf(disponible("es-ib"), disponible("es-an", disponible = false)),
                ),
            )
        val ordenes = Ordenes()
        val adaptador = adaptador(datos, ordenes)

        assertTrue(checkNotNull(adaptador.estado.value.porId("es-ib")).disponible)
        assertFalse(checkNotNull(adaptador.estado.value.porId("es-an")).disponible)
        adaptador.descargar("es-an")
        assertTrue(ordenes.instalar.isEmpty())
        assertTrue(ordenes.actualizar.isEmpty())
    }

    @Test
    fun `borrar pide el borrado de la region`() {
        val ordenes = Ordenes()
        adaptador(MutableStateFlow(EstadoRegiones()), ordenes).borrar("es-an")

        assertEquals(listOf("es-an"), ordenes.borrar)
    }

    @Test
    fun `refrescar el indice pide bajarlo al gestor`() {
        val ordenes = Ordenes()
        adaptador(MutableStateFlow(EstadoRegiones()), ordenes).refrescarIndice()

        assertEquals(1, ordenes.indices)
    }

    @Test
    fun `sin indice el estado dice si busca o si fallo y con indice no hay error de indice`() {
        val buscando = AdaptadorGestorRegiones.aEstado(EstadoRegiones(buscandoIndice = true), null)
        assertTrue(buscando.buscando)
        assertFalse(buscando.errorIndice)

        listOf(ErrorRegiones.SIN_RED, ErrorRegiones.SIN_INDICE).forEach {
            assertTrue(AdaptadorGestorRegiones.aEstado(EstadoRegiones(error = it), null).errorIndice)
        }
        val otroError = AdaptadorGestorRegiones.aEstado(EstadoRegiones(error = ErrorRegiones.DISCO), null)
        assertFalse(otroError.errorIndice)
        // Un corte al descargar una región con el índice ya bajado no es un fallo del índice.
        val conIndice = EstadoRegiones(hayIndice = true, error = ErrorRegiones.SIN_RED)
        assertFalse(AdaptadorGestorRegiones.aEstado(conIndice, indice).errorIndice)
    }
}
