package app.trombito.rallycopilot.ui.perfil.vitrina

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.Dp
import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.motor.perfil.NivelMedalla
import app.trombito.rallycopilot.ui.theme.LocalTemaOscuro

private const val RELLENO_SILUETA_OSCURO = 0.35f
private const val RELLENO_SILUETA_CLARO = 0.30f

/**
 * Cómo se ve un trofeo. La silueta dice el nivel y el color lo refuerza: [Metalico] (medalla de bronce, copa de plata o
 * copa de oro con asas y laurel), [Escudo] (etiquetas y trofeos sin niveles; [Escudo.picante] lleva franja roja) y
 * [Silueta] (aún sin conseguir: se llena desde abajo con el [Silueta.progreso] y lleva candado si faltan datos).
 */
internal sealed interface AspectoTrofeo {
    data class Metalico(
        val nivel: NivelMedalla,
    ) : AspectoTrofeo

    data class Escudo(
        val picante: Boolean,
    ) : AspectoTrofeo

    data class Silueta(
        val escudo: Boolean,
        val progreso: Float,
        val candado: Boolean,
    ) : AspectoTrofeo
}

/** El aspecto que le toca a un trofeo según su estado. */
internal fun aspectoDe(estado: EstadoMedalla): AspectoTrofeo {
    val medalla = estado.medalla
    return when {
        estado.bloqueada -> {
            AspectoTrofeo.Silueta(escudo = !medalla.porNiveles, progreso = 0f, candado = true)
        }

        estado.conseguida -> {
            estado.nivel?.let { AspectoTrofeo.Metalico(it) } ?: AspectoTrofeo.Escudo(medalla.picante)
        }

        else -> {
            AspectoTrofeo.Silueta(escudo = !medalla.porNiveles, progreso = estado.progreso.toFloat(), candado = false)
        }
    }
}

/**
 * Trofeo dibujado en lienzo, de [ancho] por [ancho] × 1,12: medalla, copas, escudo o silueta según su [aspecto], con
 * el icono [claveIcono] grabado. Es decorativo: quien lo usa pone la descripción accesible. Con [apagado] el metal
 * sale sin color (niveles de la escalera aún sin alcanzar) y con [sombra] lleva una sombra corta debajo.
 */
@Suppress("LongParameterList") // aspecto, icono, tamaño y las dos opciones de dibujo
@Composable
internal fun Trofeo(
    aspecto: AspectoTrofeo,
    claveIcono: String,
    ancho: Dp,
    modifier: Modifier = Modifier,
    apagado: Boolean = false,
    sombra: Boolean = true,
) {
    val esquema = MaterialTheme.colorScheme
    val oscuro = LocalTemaOscuro.current
    val colores =
        ColoresSilueta(
            trazo = esquema.outline,
            relleno = esquema.primary.copy(alpha = if (oscuro) RELLENO_SILUETA_OSCURO else RELLENO_SILUETA_CLARO),
            fondo = esquema.background,
            icono = esquema.onSurfaceVariant,
        )
    val icono = remember(claveIcono) { TrazosTrofeo.trazado(claveIcono) }
    Canvas(modifier.size(ancho, ancho * PROPORCION_TROFEO).clipToBounds()) {
        if (sombra) dibujarSombraTrofeo()
        dibujarTrofeo(aspecto, icono, colores, apagado)
    }
}
