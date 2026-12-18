package app.trombito.rallycopilot.ui.perfil.vitrina

import app.trombito.rallycopilot.motor.perfil.CategoriaVitrina
import app.trombito.rallycopilot.motor.perfil.VitrinaMedallas
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ETIQUETA_CARGANDO
import app.trombito.rallycopilot.ui.comun.ETIQUETA_SEGMENTO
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

/** La pantalla de vitrinas a 392 dp y 440 dpi (el móvil de Joan), en tema oscuro y claro: nada cortado ni fuera. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h3000dp-440dpi")
class VitrinasScreenTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val estados = estadosPrueba()
    private val listos = VitrinasUiState(cargando = false, medallas = estados, kmConG = 120.0)

    private fun poner(
        estado: VitrinasUiState,
        oscuro: Boolean = true,
        trofeoInicial: String? = null,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            VitrinasScreen(estado, onVolver = {}, trofeoInicial = trofeoInicial, reducirMovimiento = true)
        }
    }

    private fun nombreDe(categoria: CategoriaVitrina) =
        when (categoria) {
            CategoriaVitrina.CARRETERA -> "Carretera"
            CategoriaVitrina.VIAS -> "Vías"
            CategoriaVitrina.ESTILO -> "Estilo"
            CategoriaVitrina.CONSTANCIA -> "Constancia"
            CategoriaVitrina.CARACTER -> "Carácter"
        }

    private fun nombreDeLaHoja() = banco.textos(banco.conEtiqueta(ETIQUETA_HOJA_NOMBRE)).single()

    private fun filtro(indice: Int) = banco.pulsar(banco.conEtiqueta(ETIQUETA_SEGMENTO + indice))

    @Test
    fun `cargando y error tienen su estado y no ensenan estantes`() {
        poner(VitrinasUiState())
        assertTrue(banco.hay(ETIQUETA_CARGANDO))
        assertFalse(banco.hay(ETIQUETA_VITRINA_CONTADOR))
        poner(VitrinasUiState(cargando = false, error = true))
        assertTrue(banco.hay(ETIQUETA_VITRINA_ERROR))
        assertFalse(banco.hay(ETIQUETA_VITRINA_CONTADOR))
    }

    @Test
    fun `la vitrina tiene sus cinco estantes y los 25 trofeos sin cortar textos ni salirse`() {
        listOf(true, false).forEach { oscuro ->
            poner(listos, oscuro)
            val estantes = CategoriaVitrina.entries.map { ETIQUETA_VITRINA_ESTANTE + it.name.lowercase() }
            assertEquals("oscuro=$oscuro", estantes.toSet(), banco.etiquetas(ETIQUETA_VITRINA_ESTANTE).toSet())
            assertEquals("oscuro=$oscuro", 25, banco.etiquetas(ETIQUETA_VITRINA_TROFEO).size)
            assertTrue("oscuro=$oscuro: cortados ${banco.textosCortados()}", banco.textosCortados().isEmpty())
            val pantalla = banco.raiz().boundsInRoot
            assertTrue(banco.fueraDePantalla(ETIQUETA_VITRINA_TROFEO, pantalla).isEmpty())
        }
    }

    @Test
    fun `la barra cuenta los trofeos conseguidos sin contar las etiquetas`() {
        poner(listos)
        val conseguidos = VitrinaMedallas.estrellas(estados)
        assertTrue(conseguidos > 0)
        val contador = banco.conEtiqueta(ETIQUETA_VITRINA_CONTADOR)
        assertTrue(banco.textos(contador).contains("$conseguidos ★"))
        assertEquals("$conseguidos trofeos conseguidos", banco.descripcion(contador))
    }

    @Test
    fun `cada trofeo se lee entero con TalkBack y el de nivel dice cual`() {
        poner(listos)
        val kilometros = banco.conEtiqueta(ETIQUETA_VITRINA_TROFEO + "kilometros")
        assertEquals("${estados.con("kilometros").medalla.nombre}, Plata, 1360 km", banco.descripcion(kilometros))
        assertTrue(banco.esPulsable(kilometros))
        val bloqueado = banco.conEtiqueta(ETIQUETA_VITRINA_TROFEO + "senor_de_la_autovia")
        assertEquals(
            "${estados.con("senor_de_la_autovia").medalla.nombre}, bloqueado, sin mapa de vías",
            banco.descripcion(bloqueado),
        )
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }

    @Test
    fun `cada estante se lee como un titulo con lo que lleva conseguido`() {
        poner(listos)
        val descripciones = banco.nodos().mapNotNull { banco.descripcion(it) }
        CategoriaVitrina.entries.forEach { categoria ->
            val estante = "Estante de ${nombreDe(categoria)}, "
            assertTrue("falta $estante en $descripciones", descripciones.any { it.startsWith(estante) })
        }
    }

    @Test
    fun `los vecinos de la hoja respetan el filtro puesto`() {
        poner(listos)
        filtro(1)
        banco.pulsar(banco.conEtiqueta(banco.etiquetas(ETIQUETA_VITRINA_TROFEO).first()))
        var vistos = 0
        while (banco.hay(ETIQUETA_HOJA_SIGUIENTE) && vistos < 30) {
            banco.pulsar(banco.conEtiqueta(ETIQUETA_HOJA_SIGUIENTE))
            val abierto = estados.first { it.medalla.nombre == nombreDeLaHoja() }
            assertTrue("${abierto.medalla.id} no está conseguido", abierto.conseguida)
            vistos++
        }
        assertTrue(vistos > 0)
    }

    @Test
    fun `el estante de estilo dice cuantos km llevan fuerzas G`() {
        poner(listos)
        assertTrue(banco.todosLosTextos().contains("con G: 120 km"))
        poner(listos.copy(kmConG = null))
        assertFalse(banco.todosLosTextos().any { it.startsWith("con G") })
    }

    @Test
    fun `el filtro de conseguidas deja solo lo conseguido y vuelve a todas`() {
        poner(listos)
        filtro(1)
        val tags = banco.etiquetas(ETIQUETA_VITRINA_TROFEO)
        assertEquals(estados.count { it.conseguida }, tags.size)
        assertTrue(tags.all { tag -> estados.con(tag.removePrefix(ETIQUETA_VITRINA_TROFEO)).conseguida })
        filtro(0)
        assertEquals(25, banco.etiquetas(ETIQUETA_VITRINA_TROFEO).size)
    }

    @Test
    fun `el filtro de cerca deja los que pasan del 60 por ciento y oculta los estantes vacios`() {
        poner(listos)
        filtro(2)
        val tags = banco.etiquetas(ETIQUETA_VITRINA_TROFEO)
        assertEquals(estados.count { VitrinaMedallas.cerca(it) }, tags.size)
        assertTrue(tags.isNotEmpty())
        assertTrue(banco.etiquetas(ETIQUETA_VITRINA_ESTANTE).size < 5)
        assertFalse(banco.hay(ETIQUETA_VITRINA_VACIO))
    }

    @Test
    fun `sin nada que ensenar el filtro dice por que esta vacio`() {
        poner(VitrinasUiState(cargando = false, medallas = estadosVacios()))
        filtro(1)
        assertTrue(banco.hay(ETIQUETA_VITRINA_VACIO))
        assertTrue(banco.todosLosTextos().contains("Aún no hay trofeos"))
        filtro(2)
        assertTrue(banco.todosLosTextos().contains("Ninguno está cerca"))
        assertTrue(banco.etiquetas(ETIQUETA_VITRINA_TROFEO).isEmpty())
        assertTrue(banco.textosCortados().isEmpty())
    }

    @Test
    fun `tocar un trofeo abre su hoja y la pantalla sigue debajo`() {
        poner(listos)
        assertFalse(banco.hay(ETIQUETA_HOJA_TROFEO))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VITRINA_TROFEO + "kilometros"))
        assertTrue(banco.hay(ETIQUETA_HOJA_TROFEO))
        assertEquals(estados.con("kilometros").medalla.nombre, nombreDeLaHoja())
        assertTrue(banco.hay(ETIQUETA_VITRINAS))
    }

    @Test
    fun `con un trofeo inicial la hoja sale ya abierta`() {
        poner(listos, trofeoInicial = "cazacurvas")
        assertEquals(estados.con("cazacurvas").medalla.nombre, nombreDeLaHoja())
        poner(listos, trofeoInicial = "no_existe")
        assertFalse(banco.hay(ETIQUETA_HOJA_TROFEO))
    }
}
