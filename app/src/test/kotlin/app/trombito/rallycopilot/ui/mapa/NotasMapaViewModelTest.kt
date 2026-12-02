package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.notas.NotasEnCurso
import app.trombito.rallycopilot.domain.notas.OrigenNotas
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.notas.Aviso
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.HojaNotas
import app.trombito.rallycopilot.motor.notas.Nota
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.ui.comun.FalsoRepositorioAjustesConduccion
import app.trombito.rallycopilot.ui.navegacion.notas.FalsoProveedorNotas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Lo que el mapa pinta sigue a los interruptores de indicaciones, igual que la voz y el carrete. */
@OptIn(ExperimentalCoroutinesApi::class)
class NotasMapaViewModelTest {
    private val hoja =
        HojaNotas(
            listOf(
                ElementoHoja.DeAviso(Aviso(100.0, TipoAviso.CRUCE)),
                ElementoHoja.DeAviso(Aviso(150.0, TipoAviso.RASANTE)),
                ElementoHoja.DeAviso(Aviso(200.0, TipoAviso.BACHE)),
                ElementoHoja.DeAviso(Aviso(250.0, TipoAviso.ESTRECHA)),
                ElementoHoja.DeNota(
                    Nota(300.0, 340.0, Direccion.DERECHA, 3),
                    avisosUnidos = listOf(Aviso(290.0, TipoAviso.SALTO)),
                ),
            ),
        )

    private val proveedor =
        FalsoProveedorNotas(
            NotasEnCurso(
                hoja,
                0.0,
                10.0,
                OrigenNotas.GUIADO,
                puntoEn = { PuntoGeo(39.6, 2.9 + it / 100_000.0) },
            ),
        )

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun TestScope.crear(ajustes: AjustesConduccion): NotasMapaViewModel {
        val vm = NotasMapaViewModel(proveedor, FalsoRepositorioAjustesConduccion(ajustes))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.notasMapa.collect {} }
        return vm
    }

    private fun NotasMapaViewModel.tipos() = notasMapa.value.avisos.map { it.tipo }

    @Test
    fun `con todo activo el mapa pinta todos los avisos`() =
        runTest {
            val vm = crear(AjustesConduccion(avisarCruces = true))
            assertEquals(
                listOf(TipoAviso.CRUCE, TipoAviso.RASANTE, TipoAviso.BACHE, TipoAviso.ESTRECHA, TipoAviso.SALTO),
                vm.tipos(),
            )
            assertEquals(1, vm.notasMapa.value.curvas.size)
        }

    @Test
    fun `con cruces apagados no sale el icono de cruce`() =
        runTest {
            val vm = crear(AjustesConduccion(avisarCruces = false))
            assertEquals(
                listOf(TipoAviso.RASANTE, TipoAviso.BACHE, TipoAviso.ESTRECHA, TipoAviso.SALTO),
                vm.tipos(),
            )
        }

    @Test
    fun `con rasantes apagadas no salen rasante ni salto, ni sueltos ni unidos a una curva`() =
        runTest {
            val vm = crear(AjustesConduccion(avisarCruces = true, avisarRasantes = false))
            assertEquals(listOf(TipoAviso.CRUCE, TipoAviso.BACHE, TipoAviso.ESTRECHA), vm.tipos())
            assertEquals(
                "Derecha 3",
                vm.notasMapa.value.curvas
                    .single()
                    .frase,
            )
        }

    @Test
    fun `con resaltos apagados no sale el resalto y el resto sigue`() =
        runTest {
            val vm = crear(AjustesConduccion(avisarCruces = true, avisarResaltos = false))
            assertEquals(
                listOf(TipoAviso.CRUCE, TipoAviso.RASANTE, TipoAviso.ESTRECHA, TipoAviso.SALTO),
                vm.tipos(),
            )
        }
}
