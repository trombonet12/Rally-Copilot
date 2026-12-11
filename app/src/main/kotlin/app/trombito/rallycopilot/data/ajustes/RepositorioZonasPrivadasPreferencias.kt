package app.trombito.rallycopilot.data.ajustes

import android.content.Context
import app.trombito.rallycopilot.domain.repeticion.RepositorioZonasPrivadas
import app.trombito.rallycopilot.domain.repeticion.ZonaPrivadaGuardada
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class ZonaJson(
    val id: String,
    val nombre: String,
    val lat: Double,
    val lon: Double,
    val radioM: Int,
    val semilla: Long,
)

/**
 * [RepositorioZonasPrivadas] en `SharedPreferences` (un JSON con la lista), sin Room: las zonas no van en la base de
 * datos ni en la copia. Una zona que no pase la validación (archivo manipulado) se descarta al leer.
 */
@Singleton
class RepositorioZonasPrivadasPreferencias
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
    ) : RepositorioZonasPrivadas {
        private val preferencias = contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
        private val estado = MutableStateFlow(leer())

        override val zonas: Flow<List<ZonaPrivadaGuardada>> = estado.asStateFlow()

        override suspend fun guardar(zona: ZonaPrivadaGuardada) {
            val actuales = estado.value
            val indice = actuales.indexOfFirst { it.id == zona.id }
            escribir(if (indice >= 0) actuales.toMutableList().also { it[indice] = zona } else actuales + zona)
        }

        override suspend fun borrar(id: String) {
            escribir(estado.value.filterNot { it.id == id })
        }

        private fun escribir(lista: List<ZonaPrivadaGuardada>) {
            val json = lista.map { ZonaJson(it.id, it.nombre, it.lat, it.lon, it.radioM, it.semilla) }
            val texto = FORMATO.encodeToString(ListSerializer(ZonaJson.serializer()), json)
            preferencias.edit().putString(CLAVE, texto).apply()
            estado.value = lista
        }

        private fun leer(): List<ZonaPrivadaGuardada> {
            val texto = preferencias.getString(CLAVE, null) ?: return emptyList()
            val lista =
                try {
                    FORMATO.decodeFromString(ListSerializer(ZonaJson.serializer()), texto)
                } catch (_: SerializationException) {
                    emptyList()
                }
            return lista.mapNotNull {
                runCatching { ZonaPrivadaGuardada(it.id, it.nombre, it.lat, it.lon, it.radioM, it.semilla) }.getOrNull()
            }
        }

        private companion object {
            const val ARCHIVO = "zonas_privadas"
            const val CLAVE = "zonas"
            val FORMATO = Json { ignoreUnknownKeys = true }
        }
    }
