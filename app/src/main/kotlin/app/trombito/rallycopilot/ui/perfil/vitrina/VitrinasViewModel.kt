package app.trombito.rallycopilot.ui.perfil.vitrina

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.perfil.CalculoMedallas
import app.trombito.rallycopilot.domain.perfil.CalculoTemporada
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.IOException
import javax.inject.Inject

private fun esFalloDeLectura(fallo: Throwable) =
    fallo is SQLiteException || fallo is IOException || fallo is IllegalStateException

/**
 * Vitrinas: empieza cargando y, cuando el cálculo de medallas termina (en segundo plano), enseña todos los trofeos del
 * catálogo con su estado y los km con fuerzas G. Si la base de datos falla pasa a estado de error en vez de cerrar la
 * app.
 */
@HiltViewModel
class VitrinasViewModel
    @Inject
    constructor(
        calculoTemporada: CalculoTemporada,
        calculoMedallas: CalculoMedallas,
    ) : ViewModel() {
        val uiState: StateFlow<VitrinasUiState> =
            calculoMedallas
                .observar(calculoTemporada.observar())
                .map { conduccion ->
                    VitrinasUiState(
                        cargando = false,
                        medallas = conduccion.medallas,
                        kmConG =
                            conduccion.resumen.estilo
                                ?.km
                                ?.takeIf { it > 0.0 },
                    )
                }.catch { fallo ->
                    if (esFalloDeLectura(fallo)) emit(VitrinasUiState(cargando = false, error = true)) else throw fallo
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), VitrinasUiState())
    }
