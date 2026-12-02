package app.trombito.rallycopilot.data.comunidad.nostr

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Qué se ha publicado ya en cada relay y hasta dónde se ha leído, por relay y grupo. No lleva claves ni contenidos:
 * solo etiquetas `d` (HMAC del contenido, opacas) y marcas de tiempo en segundos.
 */
interface AlmacenNostr {
    /** Etiquetas `d` publicadas (o vistas) en [relay] para [grupo] y el instante (s) de cada una. */
    fun publicados(
        relay: String,
        grupo: String,
    ): Map<String, Long>

    /** Anota que [relay] ya tiene esas etiquetas `d`, cada una con su instante (s). */
    fun marcarPublicados(
        relay: String,
        grupo: String,
        etiquetas: Map<String, Long>,
    )

    /** El mayor `created_at` (s) visto en [relay] para [grupo], o null si nunca se leyó. */
    fun visto(
        relay: String,
        grupo: String,
    ): Long?

    fun guardarVisto(
        relay: String,
        grupo: String,
        instanteS: Long,
    )
}

/** [AlmacenNostr] en `SharedPreferences` (`comunidad-nostr`). */
class AlmacenNostrPreferencias
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
    ) : AlmacenNostr {
        private val preferencias by lazy { contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE) }

        @Synchronized
        override fun publicados(
            relay: String,
            grupo: String,
        ): Map<String, Long> =
            preferencias
                .getStringSet(clave(PUBLICADOS, relay, grupo), emptySet())
                .orEmpty()
                .mapNotNull { entrada ->
                    val corte = entrada.lastIndexOf(SEPARADOR)
                    val instante = entrada.substring(corte + 1).toLongOrNull()
                    if (corte <= 0 || instante == null) null else entrada.substring(0, corte) to instante
                }.toMap()

        @Synchronized
        override fun marcarPublicados(
            relay: String,
            grupo: String,
            etiquetas: Map<String, Long>,
        ) {
            if (etiquetas.isEmpty()) return
            val nuevas = publicados(relay, grupo) + etiquetas
            val entradas = nuevas.map { (d, t) -> "$d$SEPARADOR$t" }.toSet()
            preferencias.edit().putStringSet(clave(PUBLICADOS, relay, grupo), entradas).apply()
        }

        @Synchronized
        override fun visto(
            relay: String,
            grupo: String,
        ): Long? {
            val clave = clave(VISTO, relay, grupo)
            return if (preferencias.contains(clave)) preferencias.getLong(clave, 0) else null
        }

        @Synchronized
        override fun guardarVisto(
            relay: String,
            grupo: String,
            instanteS: Long,
        ) {
            preferencias.edit().putLong(clave(VISTO, relay, grupo), instanteS).apply()
        }

        private fun clave(
            tipo: String,
            relay: String,
            grupo: String,
        ) = "$tipo|$relay|$grupo"

        private companion object {
            const val ARCHIVO = "comunidad-nostr"
            const val PUBLICADOS = "pub"
            const val VISTO = "vis"
            const val SEPARADOR = '@'
        }
    }
