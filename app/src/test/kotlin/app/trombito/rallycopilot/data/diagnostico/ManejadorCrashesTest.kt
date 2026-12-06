package app.trombito.rallycopilot.data.diagnostico

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ManejadorCrashesTest {
    @Test
    fun `escribe la traza y delega en el manejador anterior`() {
        val registro = RegistroEnMemoria()
        var delegado: Throwable? = null
        val manejador = ManejadorCrashes(registro) { _, error -> delegado = error }
        val fallo = IllegalStateException("boom")
        manejador.uncaughtException(Thread.currentThread(), fallo)
        assertTrue(registro.lineas.single().startsWith("ERROR Crash crash hilo="))
        assertTrue(registro.lineas.single().contains("IllegalStateException"))
        assertEquals(fallo, delegado)
    }

    @Test
    fun `delega aunque el registro falle`() {
        val registro =
            object : app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico by RegistroEnMemoria() {
                override fun registrarSincrono(
                    nivel: app.trombito.rallycopilot.domain.diagnostico.NivelRegistro,
                    etiqueta: String,
                    mensaje: String,
                ) = error("disco")
            }
        var delegado = false
        ManejadorCrashes(registro) { _, _ -> delegado = true }
            .uncaughtException(Thread.currentThread(), RuntimeException())
        assertTrue(delegado)
    }

    @Test
    fun `instalar de nuevo sustituye al manejador propio en vez de encadenarlo`() {
        val original = Thread.getDefaultUncaughtExceptionHandler()
        try {
            val delSistema = Thread.UncaughtExceptionHandler { _, _ -> }
            Thread.setDefaultUncaughtExceptionHandler(delSistema)
            val primero = RegistroEnMemoria()
            val segundo = RegistroEnMemoria()
            ManejadorCrashes.instalar(primero)
            ManejadorCrashes.instalar(segundo)
            Thread.getDefaultUncaughtExceptionHandler().uncaughtException(Thread.currentThread(), RuntimeException("x"))
            // Cada arranque de la app (y cada test de Robolectric) instala el suyo: si se encadenaran, el primer
            // registro, con toda su aplicación, quedaría retenido para siempre.
            assertTrue(primero.lineas.isEmpty())
            assertEquals(1, segundo.lineas.size)
            val instalado = Thread.getDefaultUncaughtExceptionHandler()
            assertTrue(instalado is ManejadorCrashes)
            ManejadorCrashes.instalar(primero)
            assertSame(delSistema, ManejadorCrashes.anteriorDe(Thread.getDefaultUncaughtExceptionHandler()))
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(original)
        }
    }
}
