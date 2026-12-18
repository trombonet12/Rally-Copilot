package app.trombito.rallycopilot.data.ajustes

import android.content.Context
import android.content.SharedPreferences
import app.trombito.rallycopilot.domain.ajustes.ColorMarcador
import app.trombito.rallycopilot.domain.ajustes.ContornoMarcador
import app.trombito.rallycopilot.domain.ajustes.OpcionesMarcador
import app.trombito.rallycopilot.domain.ajustes.PreferenciasMarcador
import app.trombito.rallycopilot.domain.ajustes.TamanoMarcador
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [PreferenciasMarcador] en `SharedPreferences` (`marcador_posicion`): sin tabla ni migración de Room. Lo que falta o
 * está dañado (color que ya no existe, tamaño raro, dorsal de más) vale el valor por defecto. Es un singleton: el mapa
 * y la pantalla de Ajustes comparten el mismo estado y lo ven al instante.
 */
@Singleton
class PreferenciasMarcadorPreferencias
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
    ) : PreferenciasMarcador {
        private val preferencias: SharedPreferences = contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
        private val estado = MutableStateFlow(leer(preferencias))

        override val opciones: StateFlow<OpcionesMarcador> get() = estado

        override fun guardar(opciones: OpcionesMarcador) {
            estado.value = opciones
            preferencias
                .edit()
                .putString(CLAVE_PRINCIPAL, opciones.principal?.name)
                .putString(CLAVE_ACENTO, opciones.acento?.name)
                .putString(CLAVE_CONTORNO, opciones.contorno.name)
                .putBoolean(CLAVE_HALO, opciones.halo)
                .putString(CLAVE_TAMANO, opciones.tamano.name)
                .remove(CLAVE_TAMANO_DP)
                .putString(CLAVE_DORSAL, opciones.dorsal)
                .apply()
        }

        private companion object {
            const val ARCHIVO = "marcador_posicion"
            const val CLAVE_PRINCIPAL = "principal"
            const val CLAVE_ACENTO = "acento"
            const val CLAVE_CONTORNO = "contorno"
            const val CLAVE_HALO = "halo"
            const val CLAVE_TAMANO = "tamano"

            /** Clave de antes de la 2.6 (40, 48 o 56 dp): se lee si falta [CLAVE_TAMANO] y se borra al guardar. */
            const val CLAVE_TAMANO_DP = "tamano_dp"
            const val CLAVE_DORSAL = "dorsal"

            fun leer(preferencias: SharedPreferences): OpcionesMarcador {
                val defecto = OpcionesMarcador()
                return OpcionesMarcador(
                    principal = ColorMarcador.desdeCodigo(preferencias.getString(CLAVE_PRINCIPAL, null)),
                    acento = ColorMarcador.desdeCodigo(preferencias.getString(CLAVE_ACENTO, null)),
                    contorno =
                        ContornoMarcador.desdeCodigo(preferencias.getString(CLAVE_CONTORNO, null))
                            ?: defecto.contorno,
                    halo = preferencias.getBoolean(CLAVE_HALO, defecto.halo),
                    tamano = leerTamano(preferencias) ?: defecto.tamano,
                    dorsal = OpcionesMarcador.limpiarDorsal(preferencias.getString(CLAVE_DORSAL, "").orEmpty()),
                )
            }

            fun leerTamano(preferencias: SharedPreferences): TamanoMarcador? =
                when {
                    preferencias.contains(CLAVE_TAMANO) -> {
                        TamanoMarcador.entries.firstOrNull { it.name == preferencias.getString(CLAVE_TAMANO, null) }
                    }

                    preferencias.contains(CLAVE_TAMANO_DP) -> {
                        TamanoMarcador.desdeDpAntiguo(preferencias.getInt(CLAVE_TAMANO_DP, 0))
                    }

                    else -> {
                        null
                    }
                }
        }
    }
