package app.trombito.rallycopilot.data.repeticion

import androidx.work.Data
import androidx.work.WorkInfo
import androidx.work.workDataOf
import app.trombito.rallycopilot.domain.repeticion.EstadoTrabajoRepeticion
import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class MapeoTrabajoRepeticionTest {
    private fun ida(progreso: ProgresoRepeticion) =
        MapeoTrabajoRepeticion.datosAProgreso(MapeoTrabajoRepeticion.progresoADatos(progreso))

    private fun trabajo(
        estado: WorkInfo.State,
        progreso: Data = Data.EMPTY,
        salida: Data = Data.EMPTY,
    ) = WorkInfo(
        id = UUID.randomUUID(),
        state = estado,
        tags = emptySet(),
        outputData = salida,
        progress = progreso,
    )

    @Test
    fun `el progreso de cada fase hace ida y vuelta por los datos`() {
        val casos =
            listOf(
                ProgresoRepeticion.Preparando,
                ProgresoRepeticion.Descargando(porcentaje = 37, megabytesRestantes = 120),
                ProgresoRepeticion.Renderizando(64, FormatoRender.HORIZONTAL_16_9, indice = 2, total = 2),
                ProgresoRepeticion.Renderizando(porcentaje = 5, formato = FormatoRender.VERTICAL_9_16),
            )

        casos.forEach { assertEquals(it, ida(it)) }
    }

    @Test
    fun `sin datos de progreso es Preparando`() {
        assertEquals(ProgresoRepeticion.Preparando, MapeoTrabajoRepeticion.datosAProgreso(Data.EMPTY))
    }

    @Test
    fun `un formato desconocido cae al vertical sin romper`() {
        val datos =
            workDataOf(
                MapeoTrabajoRepeticion.CLAVE_TIPO to "renderizando",
                MapeoTrabajoRepeticion.CLAVE_PORCENTAJE to 10,
                MapeoTrabajoRepeticion.CLAVE_FORMATO to "CUADRADO",
            )

        assertEquals(
            ProgresoRepeticion.Renderizando(10, FormatoRender.VERTICAL_9_16, indice = 1, total = 1),
            MapeoTrabajoRepeticion.datosAProgreso(datos),
        )
    }

    @Test
    fun `en cola, en marcha o bloqueado es EnCurso con el ultimo progreso`() {
        val progreso = MapeoTrabajoRepeticion.progresoADatos(ProgresoRepeticion.Descargando(50, 10))

        listOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED).forEach {
            assertEquals(
                EstadoTrabajoRepeticion.EnCurso(ProgresoRepeticion.Descargando(50, 10)),
                MapeoTrabajoRepeticion.estadoDe(it, progreso, Data.EMPTY),
            )
        }
    }

    @Test
    fun `en cola sin progreso es EnCurso Preparando`() {
        assertEquals(
            EstadoTrabajoRepeticion.EnCurso(ProgresoRepeticion.Preparando),
            MapeoTrabajoRepeticion.estadoDe(WorkInfo.State.ENQUEUED, Data.EMPTY, Data.EMPTY),
        )
    }

    @Test
    fun `terminado devuelve las rutas de salida`() {
        val salida = MapeoTrabajoRepeticion.salidaExito(listOf("/v/a.mp4", "/v/b.mp4"))

        assertEquals(
            EstadoTrabajoRepeticion.Terminado(listOf("/v/a.mp4", "/v/b.mp4")),
            MapeoTrabajoRepeticion.estadoDe(WorkInfo.State.SUCCEEDED, Data.EMPTY, salida),
        )
    }

    @Test
    fun `fallido devuelve el motivo y sin motivo es desconocido`() {
        MotivoFalloRepeticion.entries.forEach { motivo ->
            val salida = MapeoTrabajoRepeticion.salidaFallo(motivo)
            assertEquals(
                EstadoTrabajoRepeticion.Fallido(motivo),
                MapeoTrabajoRepeticion.estadoDe(WorkInfo.State.FAILED, Data.EMPTY, salida),
            )
        }
        assertEquals(
            EstadoTrabajoRepeticion.Fallido(MotivoFalloRepeticion.DESCONOCIDO),
            MapeoTrabajoRepeticion.estadoDe(WorkInfo.State.FAILED, Data.EMPTY, Data.EMPTY),
        )
    }

    @Test
    fun `cancelado es Cancelado`() {
        assertEquals(
            EstadoTrabajoRepeticion.Cancelado,
            MapeoTrabajoRepeticion.estadoDe(WorkInfo.State.CANCELLED, Data.EMPTY, Data.EMPTY),
        )
    }

    @Test
    fun `sin trabajos es Inactivo`() {
        assertEquals(EstadoTrabajoRepeticion.Inactivo, MapeoTrabajoRepeticion.estadoDe(emptyList()))
    }

    @Test
    fun `de la lista manda el trabajo vivo y si no, el ultimo`() {
        val salida = MapeoTrabajoRepeticion.salidaExito(listOf("/v/a.mp4"))
        val progreso = MapeoTrabajoRepeticion.progresoADatos(ProgresoRepeticion.Descargando(1, 2))
        val terminado = trabajo(WorkInfo.State.SUCCEEDED, salida = salida)
        val vivo = trabajo(WorkInfo.State.RUNNING, progreso)
        val cancelado = trabajo(WorkInfo.State.CANCELLED)

        assertEquals(
            EstadoTrabajoRepeticion.EnCurso(ProgresoRepeticion.Descargando(1, 2)),
            MapeoTrabajoRepeticion.estadoDe(listOf(terminado, vivo)),
        )
        assertEquals(EstadoTrabajoRepeticion.Cancelado, MapeoTrabajoRepeticion.estadoDe(listOf(terminado, cancelado)))
    }
}
