package app.trombito.rallycopilot.ui.perfil

import android.content.Context
import android.database.sqlite.SQLiteException
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.di.DispatcherDefault
import app.trombito.rallycopilot.domain.perfil.CalculoMedallas
import app.trombito.rallycopilot.domain.perfil.CalculoTablero
import app.trombito.rallycopilot.domain.perfil.CalculoTemporada
import app.trombito.rallycopilot.domain.perfil.ConduccionPerfil
import app.trombito.rallycopilot.domain.perfil.TemporadaPiloto
import app.trombito.rallycopilot.motor.analisis.ResumenMes
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.YearMonth
import javax.inject.Inject

/** Lo que va llegando de la temporada: nada todavía, el resultado o un fallo de lectura. */
private data class EstadoTemporada(
    val temporada: TemporadaPiloto? = null,
    val error: Boolean = false,
)

private const val MESES_DEL_ANIO = 12

private fun esFalloDeLectura(fallo: Throwable) =
    fallo is SQLiteException || fallo is IOException || fallo is IllegalStateException

/**
 * Perfil del piloto: empieza cargando y, cuando [CalculoTablero] termina (en segundo plano), enseña el tablero; la
 * temporada llega después, también en segundo plano. Si la base de datos o los puntos fallan, el perfil pasa a estado
 * de error en vez de cerrar la app, y un fallo solo de la temporada lo avisa aparte. [elegirPeriodo] cambia entre
 * «Todo» y «Este mes» en las cifras; la elección sobrevive a los giros de pantalla. El análisis de actividad y de
 * curvas (salidas por franja, curvas y velocidad por grado, viajes con G y horas, ritmo y curvas por mes) y los
 * números de ritmo vienen ya calculados dentro del tablero, fuera del hilo principal y con la caché por recorrido.
 */
@HiltViewModel
class PerfilViewModel
    @Inject
    constructor(
        calculo: CalculoTablero,
        calculoTemporada: CalculoTemporada,
        calculoMedallas: CalculoMedallas,
        @DispatcherDefault private val despachador: CoroutineDispatcher,
    ) : ViewModel() {
        // Un solo cálculo de la temporada para el perfil y para las medallas.
        private val temporadaCompartida: Flow<EstadoTemporada> =
            temporadaDe(calculoTemporada).shareIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), 1)

        private val periodo = MutableStateFlow(PeriodoKpi.TODO)

        private val mesPoster = MutableStateFlow<YearMonth?>(null)

        val uiState: StateFlow<PerfilUiState> =
            combine(calculo.observar(), temporadaCompartida, periodo, mesPoster) { tablero, temporada, elegido, mes ->
                PerfilUiState(
                    cargando = false,
                    tablero = tablero,
                    temporada = temporada.temporada,
                    temporadaError = temporada.error,
                    periodo = elegido,
                    mesPoster = mes,
                )
            }.catch { fallo ->
                if (esFalloDeLectura(fallo)) {
                    emit(PerfilUiState(cargando = false, error = true))
                } else {
                    throw fallo
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), PerfilUiState())

        /**
         * Cómo conduce el piloto (estadísticas y medallas): null mientras se calcula o si la lectura falla (el resto
         * del perfil sigue visible sin esa sección).
         */
        val conduccion: StateFlow<ConduccionPerfil?> =
            calculoMedallas
                .observar(temporadaCompartida.mapNotNull { it.temporada })
                .map<ConduccionPerfil, ConduccionPerfil?> { it }
                .catch { fallo -> if (esFalloDeLectura(fallo)) emit(null) else throw fallo }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), null)

        /** Cambia lo que cuentan las cifras del perfil: todo el historial o solo el mes en curso. */
        fun elegirPeriodo(nuevo: PeriodoKpi) {
            periodo.value = nuevo
        }

        /**
         * Elige el mes de la hoja de compartir (`mes` de 1 a 12; otro valor se ignora). Los meses y el resumen de cada
         * uno salen ya de la temporada en [PerfilUiState.mesesPoster] y [PerfilUiState.resumenPoster], sin recalcular.
         */
        fun elegirMesPoster(
            anio: Int,
            mes: Int,
        ) {
            if (mes in 1..MESES_DEL_ANIO) mesPoster.value = YearMonth.of(anio, mes)
        }

        private fun temporadaDe(calculo: CalculoTemporada): Flow<EstadoTemporada> =
            calculo
                .observar()
                .map { EstadoTemporada(temporada = it) }
                .catch { fallo ->
                    if (esFalloDeLectura(fallo)) emit(EstadoTemporada(error = true)) else throw fallo
                }.onStart { emit(EstadoTemporada()) }

        /** Dibuja el póster del [resumen] en memoria para la vista previa de la hoja, fuera del hilo principal. */
        suspend fun vistaPreviaPoster(
            contexto: Context,
            resumen: ResumenMes,
        ): Bitmap = withContext(despachador) { crearPoster(contexto, resumen) }

        /** Dibuja y escribe el póster del [resumen] en la caché, fuera del hilo principal; null si no se pudo. */
        suspend fun escribirPosterMes(
            contexto: Context,
            resumen: ResumenMes,
        ): File? = withContext(despachador) { escribirPoster(contexto, resumen) }
    }
