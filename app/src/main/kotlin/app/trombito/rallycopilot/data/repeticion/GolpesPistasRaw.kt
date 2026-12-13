package app.trombito.rallycopilot.data.repeticion

import android.content.Context
import app.trombito.rallycopilot.domain.repeticion.PistaMusica
import app.trombito.rallycopilot.motor.repeticion.PistaGolpes
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** De dónde salen los golpes de cada pista de música (un falso en los tests). */
fun interface ProveedorGolpes {
    /** Los golpes de [pista], o null si no se pueden leer (el guion se queda sin cortes al compás). */
    fun de(pista: PistaMusica): PistaGolpes?
}

/** Los golpes empaquetados en `res/raw` junto a cada pista. Una lectura que falla deja el vídeo sin alinear. */
class GolpesPistasRaw
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : ProveedorGolpes {
        override fun de(pista: PistaMusica): PistaGolpes? =
            runCatching {
                context.resources
                    .openRawResource(pista.recursoGolpes())
                    .bufferedReader(Charsets.UTF_8)
                    .use { PistaGolpes.parsear(it.readText()) }
            }.getOrNull()
    }
