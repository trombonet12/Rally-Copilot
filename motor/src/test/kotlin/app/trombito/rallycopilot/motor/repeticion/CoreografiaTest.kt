package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.geo.FuenteAltura
import kotlin.test.Test
import kotlin.test.assertTrue

/** El aspecto de la cámara: helicóptero bajo con el horizonte a la vista, no una ortofoto vista desde arriba. */
class CoreografiaTest {
    private val viaje = viajeSerpenteante()

    private fun generar(
        formato: FormatoVideo,
        relieve: FuenteAltura,
    ): List<GuionRepeticion> {
        val o =
            OpcionesRepeticion(
                formato = formato,
                duracion = DuracionVideo.LARGA_120,
                fps = 10,
                intensidadDestacados = 2.0,
            )
        return GeneradorGuion.generar(viaje.datos, o, relieve)
    }

    private fun media(
        g: GuionRepeticion,
        vararg planos: TipoPlano,
    ) = g.fotogramas
        .filter { it.plano in planos }
        .map { it.camara.elevacionGrados }
        .average()

    /** Con la elevación bajo la mitad del campo de visión, el borde superior del encuadre pasa del horizonte. */
    private fun conHorizonte(f: Fotograma): Boolean = f.camara.elevacionGrados < f.camara.campoVisionGrados / 2.0

    @Test
    fun `en persecucion y lateral la elevacion media es baja y se ve el horizonte`() {
        for (formato in listOf(FormatoVideo.VERTICAL_9_16, FormatoVideo.HORIZONTAL_16_9)) {
            val llano = generar(formato, LlanuraPlana(0.0)).single()
            val sierra = generar(formato, viaje.relieve).single()
            for (g in listOf(llano, sierra)) {
                val vistos = g.fotogramas.filter { it.plano == TipoPlano.PERSECUCION || it.plano == TipoPlano.LATERAL }
                val media = vistos.map { it.camara.elevacionGrados }.average()
                assertTrue(media < 25.0, "elevacion media $media en $formato")
                val fraccion = vistos.count(::conHorizonte).toDouble() / vistos.size
                val porcentaje = (fraccion * 100).toInt()
                assertTrue(fraccion >= 0.6, "solo el $porcentaje % de los fotogramas ve el horizonte en $formato")
            }
            val persecucion = media(llano, TipoPlano.PERSECUCION)
            assertTrue(persecucion in 11.0..21.0, "persecucion a $persecucion grados")
        }
    }

    @Test
    fun `el lateral y el general van bajos y el cenital es una excepcion breve`() {
        val g = generar(FormatoVideo.VERTICAL_9_16, LlanuraPlana(0.0)).single()
        val lateral = media(g, TipoPlano.LATERAL)
        if (!lateral.isNaN()) assertTrue(lateral in 8.0..16.0, "lateral a $lateral grados")
        val general = media(g, TipoPlano.GENERAL)
        if (!general.isNaN()) assertTrue(general in 15.0..26.0, "general a $general grados")
        val cenital = g.fotogramas.count { it.plano == TipoPlano.CENITAL }.toDouble() / g.fotogramas.size
        assertTrue(cenital < 0.15, "el cenital ocupa el ${(cenital * 100).toInt()} % del video")
    }

    @Test
    fun `el despegue baja pronto y el campo de visión vertical no pasa de 50 grados`() {
        for (formato in listOf(FormatoVideo.VERTICAL_9_16, FormatoVideo.HORIZONTAL_16_9)) {
            val g = generar(formato, viaje.relieve).single()
            val primeros = g.fotogramas.filter { it.tiempoS in 4.0..6.0 }
            val sigueAlto = primeros.any { it.camara.elevacionGrados >= 30.0 }
            assertTrue(!sigueAlto, "el despegue sigue alto a los 4 s en $formato")
            assertTrue(g.fotogramas.all { it.camara.campoVisionGrados <= 50.0 }, "campo de vision > 50 en $formato")
            val persecucion = g.fotogramas.filter { it.plano == TipoPlano.PERSECUCION }
            assertTrue(persecucion.all { it.camara.campoVisionGrados in 35.0..50.0 })
        }
    }
}
