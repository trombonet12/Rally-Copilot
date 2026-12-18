package app.trombito.rallycopilot.ui.perfil.vitrina

import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.motor.perfil.Medallas
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** El detalle de un trofeo a 392 dp y 440 dpi, en tema oscuro y claro: dice por que, cuanto falta y no corta nada. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h3000dp-440dpi")
class HojaTrofeoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val estados = estadosPrueba()
    private var cerrada = 0
    private var destino: String? = null

    private fun poner(
        estado: EstadoMedalla,
        oscuro: Boolean = true,
        anterior: EstadoMedalla? = null,
        siguiente: EstadoMedalla? = null,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            HojaTrofeo(
                estado = estado,
                anterior = anterior,
                siguiente = siguiente,
                onIr = { destino = it },
                onCerrar = { cerrada++ },
                reducirMovimiento = true,
            )
        }
    }

    private fun textos(etiqueta: String) = banco.textos(banco.conEtiqueta(etiqueta))

    private fun sinCortes(contexto: String) =
        assertTrue("$contexto: cortados ${banco.textosCortados()}", banco.textosCortados().isEmpty())

    @Test
    fun `un trofeo por niveles dice su valor y nivel, lo que falta con su proyeccion y la escalera`() {
        val estado = estados.con("kilometros")
        listOf(true, false).forEach { oscuro ->
            poner(estado, oscuro)
            assertTrue(banco.hay(ETIQUETA_HOJA_TROFEO))
            assertEquals(estado.medalla.nombre, textos(ETIQUETA_HOJA_NOMBRE).single())
            assertTrue(textos(ETIQUETA_HOJA_PORQUE).contains("1360 km · Plata"))
            val progreso = textos(ETIQUETA_HOJA_PROGRESO)
            assertTrue("oscuro=$oscuro: $progreso", progreso.contains("Hacia el oro"))
            assertTrue(progreso.contains("57 %"))
            assertTrue(progreso.contains("faltan 640 km · ~13 semanas"))
            val escalera = textos(ETIQUETA_HOJA_ESCALERA)
            listOf("Baremos · km", "tú · 1360 km", "100", "500", "2000").forEach {
                assertTrue("oscuro=$oscuro: falta $it en $escalera", escalera.contains(it))
            }
            assertEquals(2, escalera.count { it == "—" })
            assertTrue(textos(ETIQUETA_HOJA_HUMOR).contains("«${estado.medalla.descripcion}»"))
            sinCortes("oscuro=$oscuro")
        }
    }

    @Test
    fun `la escalera se lee de corrido y una proyeccion absurda sale como mas de un ano`() {
        val estado = estados.con("kilometros")
        poner(estado)
        val descripcion = checkNotNull(banco.descripcion(banco.conEtiqueta(ETIQUETA_HOJA_ESCALERA)))
        assertTrue(descripcion, descripcion.contains("bronce 100, plata 500, oro 2000"))
        assertTrue(descripcion, descripcion.endsWith("Tú: 1360 km"))
        val lento = Medallas.evaluar(resumenPrueba().copy(ritmoSemanal = mapOf("kilometros" to 1.0))).con("kilometros")
        poner(lento)
        assertTrue(textos(ETIQUETA_HOJA_PROGRESO).contains("faltan 640 km · más de 1 año"))
    }

    @Test
    fun `lo que falta de suavidad no lleva el prefijo suavidad detras de faltan`() {
        val estilo = checkNotNull(resumenPrueba().estilo).copy(suavidad = 10)
        val seda = Medallas.evaluar(resumenPrueba().copy(estilo = estilo)).con("seda")
        poner(seda)
        val faltan = textos(ETIQUETA_HOJA_PROGRESO).filter { it.startsWith("faltan") }
        assertTrue(faltan.toString(), faltan.isNotEmpty() && faltan.all { it.contains("de suavidad") })
    }

    @Test
    fun `el oro es el maximo nivel, sin porcentaje ni lo que falta`() {
        val oro = Medallas.evaluar(resumenPrueba().copy(kmTotales = 3_000.0)).con("kilometros")
        poner(oro)
        val progreso = textos(ETIQUETA_HOJA_PROGRESO)
        assertTrue(progreso.contains("Máximo nivel"))
        assertTrue(progreso.none { it.contains("%") || it.startsWith("faltan") })
        assertTrue(textos(ETIQUETA_HOJA_PORQUE).any { it.startsWith("3000 km · Oro") })
        sinCortes("oro")
    }

    @Test
    fun `una etiqueta sin conseguir se acerca a su umbral y no ensena humor`() {
        val estado = estados.con("madrugador")
        listOf(true, false).forEach { oscuro ->
            poner(estado, oscuro)
            val progreso = textos(ETIQUETA_HOJA_PROGRESO)
            assertTrue("oscuro=$oscuro: $progreso", progreso.contains("Acercándote"))
            assertTrue(progreso.any { it.startsWith("faltan") })
            assertTrue(textos(ETIQUETA_HOJA_ESCALERA).contains("Umbral · al menos"))
            assertTrue(textos(ETIQUETA_HOJA_PORQUE).contains("0 viajes"))
            assertFalse(banco.hay(ETIQUETA_HOJA_HUMOR))
            sinCortes("oscuro=$oscuro")
        }
    }

    @Test
    fun `una etiqueta conseguida lo dice y lleva su frase`() {
        val medalla = Medallas.todas.first { !it.porNiveles && !it.picante }
        val estado = EstadoMedalla(medalla, conseguida = true, valor = medalla.umbral, progreso = 1.0)
        poner(estado)
        assertTrue(textos(ETIQUETA_HOJA_PROGRESO).contains("Etiqueta conseguida"))
        assertTrue(banco.todosLosTextos().contains("ETIQUETA"))
        assertTrue(textos(ETIQUETA_HOJA_HUMOR).contains("«${medalla.descripcion}»"))
        sinCortes("etiqueta")
    }

    @Test
    fun `un trofeo bloqueado dice que falta y como arreglarlo, sin marca de tu valor`() {
        val estado = estados.con("senor_de_la_autovia")
        listOf(true, false).forEach { oscuro ->
            poner(estado, oscuro)
            assertTrue(textos(ETIQUETA_HOJA_PORQUE).contains("sin mapa de vías"))
            val progreso = textos(ETIQUETA_HOJA_PROGRESO)
            assertTrue(progreso.contains("Sin datos suficientes"))
            assertTrue(progreso.contains("Descarga las carreteras de tu región"))
            assertTrue(textos(ETIQUETA_HOJA_ESCALERA).none { it.startsWith("tú ·") })
            assertFalse(banco.hay(ETIQUETA_HOJA_HUMOR))
            sinCortes("oscuro=$oscuro")
        }
    }

    @Test
    fun `los vecinos llevan al anterior y al siguiente con objetivos de 48 dp y sin ellos no hay botones`() {
        val orden = ordenDeVitrina(estados)
        val estado = orden[1]
        poner(estado, anterior = orden[0], siguiente = orden[2])
        val minimo = 48 * 440 / 160f
        listOf(ETIQUETA_HOJA_ANTERIOR to orden[0], ETIQUETA_HOJA_SIGUIENTE to orden[2]).forEach { (etiqueta, vecino) ->
            val nodo = banco.conEtiqueta(etiqueta)
            assertTrue(nodo.boundsInRoot.height >= minimo - 1f)
            assertTrue(banco.textos(nodo).contains(vecino.medalla.corto))
            banco.pulsar(nodo)
            assertEquals(vecino.medalla.id, destino)
        }
        poner(estado)
        assertFalse(banco.hay(ETIQUETA_HOJA_ANTERIOR))
        assertFalse(banco.hay(ETIQUETA_HOJA_SIGUIENTE))
    }

    @Test
    fun `el trofeo grande es una imagen con su nombre y la hoja se cierra con la equis`() {
        val estado = estados.con("kilometros")
        poner(estado)
        val descripciones = banco.nodos().mapNotNull { banco.descripcion(it) }
        assertTrue(descripciones.contains("Trofeo ${estado.medalla.nombre}"))
        val cerrar =
            banco.nodos().first { nodo ->
                banco.esPulsable(nodo) && nodo.children.any { banco.descripcion(it) == "Cerrar el trofeo" }
            }
        banco.pulsar(cerrar)
        assertEquals(1, cerrada)
    }
}
