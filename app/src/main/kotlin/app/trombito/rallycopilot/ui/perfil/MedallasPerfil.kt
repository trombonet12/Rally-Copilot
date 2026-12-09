package app.trombito.rallycopilot.ui.perfil

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.motor.perfil.NivelMedalla
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas

const val ETIQUETA_MEDALLAS = "medallas"
const val ETIQUETA_MEDALLAS_CONTADOR = "medallas-contador"
const val ETIQUETA_MEDALLAS_VACIO = "medallas-vacio"
const val ETIQUETA_MEDALLA = "medalla-"
const val ETIQUETA_MEDALLA_DETALLE = "medalla-detalle"

private const val COLUMNAS = 3
private val LADO_INSIGNIA = 56.dp
private val LADO_ICONO_INSIGNIA = 28.dp

private val BRONCE = Color(0xFFC9803D)
private val PLATA = Color(0xFFC3C9D0)
private val ORO = Color(0xFFF2C230)
private val TINTA_INSIGNIA = Color(0xFF1B1B1B)

internal fun colorNivel(nivel: NivelMedalla): Color =
    when (nivel) {
        NivelMedalla.BRONCE -> BRONCE
        NivelMedalla.PLATA -> PLATA
        NivelMedalla.ORO -> ORO
    }

private val ICONOS_MEDALLA: Map<String, ImageVector> by lazy {
    mapOf(
        "kilometros" to Iconos.Mapa,
        "horas_de_vuelo" to Iconos.Cronometro,
        "habitual" to Iconos.Repetir,
        "coleccionista_de_tramos" to Iconos.Bandera,
        "record_man" to Iconos.Estrella,
        "constancia" to Iconos.Calor,
        "viaje_largo" to Iconos.Direcciones,
        "explorador" to Iconos.Brujula,
        "cazacurvas" to Iconos.Curvas,
        "el_mas_rapido" to Iconos.Rayo,
        "rey_de_las_secundarias" to Iconos.CurvasSuaves,
        "senor_de_la_autovia" to Iconos.Velocimetro,
        "alcalde_del_barrio" to Iconos.Casa,
        "fiel_a_su_carretera" to Iconos.Lugar,
        "pie_de_plomo" to Iconos.Semaforo,
        "ciudadano_ejemplar" to Iconos.Hecho,
        "exceso_de_velocidad" to Iconos.Rayo,
        "seda" to Iconos.CurvasSuaves,
        "kamikaze" to Iconos.Curvas,
        "frenazo" to Iconos.Pausa,
        "cohete" to Iconos.Empezar,
        "fuerza_g" to Iconos.Deslizadores,
        "madrugador" to Iconos.TemaSol,
        "buho" to Iconos.TemaOscuro,
    )
}

/** El icono de la medalla [id]; una estrella si es una medalla nueva sin icono propio. */
internal fun iconoMedalla(id: String): ImageVector = ICONOS_MEDALLA[id] ?: Iconos.Estrella

/** Las conseguidas primero (en el orden del catálogo) y luego las que faltan. */
internal fun ordenarMedallas(medallas: List<EstadoMedalla>): List<EstadoMedalla> =
    medallas.filter { it.conseguida } + medallas.filterNot { it.conseguida }

@Composable
private fun nombreNivel(nivel: NivelMedalla): String =
    stringResource(
        when (nivel) {
            NivelMedalla.BRONCE -> R.string.medallas_nivel_bronce
            NivelMedalla.PLATA -> R.string.medallas_nivel_plata
            NivelMedalla.ORO -> R.string.medallas_nivel_oro
        },
    )

/**
 * «Medallas»: rejilla de insignias con icono y nombre (las conseguidas en color, con el nivel del metal si lo tienen;
 * las que faltan en gris). Tocar una enseña debajo su descripción o, si falta, cómo conseguirla; volver a tocarla la
 * cierra.
 */
@Composable
internal fun TarjetaMedallas(medallas: List<EstadoMedalla>) {
    var elegida by rememberSaveable { mutableStateOf<String?>(null) }
    val ordenadas = ordenarMedallas(medallas)
    TarjetaWrc(Modifier.fillMaxWidth().testTag(ETIQUETA_MEDALLAS), relleno = Espacio.m) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { EtiquetaConIcono(Iconos.Estrella, stringResource(R.string.medallas_titulo)) }
            Text(
                text = stringResource(R.string.medallas_contador, medallas.count { it.conseguida }, medallas.size),
                style = Ayuda.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ETIQUETA_MEDALLAS_CONTADOR),
            )
        }
        if (ordenadas.isEmpty()) {
            Text(
                text = stringResource(R.string.medallas_vacio),
                style = Cuerpo,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ETIQUETA_MEDALLAS_VACIO),
            )
            return@TarjetaWrc
        }
        Text(
            text = stringResource(R.string.medallas_ayuda),
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = Espacio.s),
        )
        ordenadas.chunked(COLUMNAS).forEach { fila ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espacio.xs)) {
                fila.forEach { estado ->
                    Box(Modifier.weight(1f)) {
                        Insignia(estado, estado.medalla.id == elegida) {
                            elegida = if (elegida == estado.medalla.id) null else estado.medalla.id
                        }
                    }
                }
                repeat(COLUMNAS - fila.size) { Box(Modifier.weight(1f)) }
            }
        }
        ordenadas.firstOrNull { it.medalla.id == elegida }?.let { DetalleMedalla(it) }
    }
}

@Composable
private fun Insignia(
    estado: EstadoMedalla,
    elegida: Boolean,
    onClick: () -> Unit,
) {
    val medalla = estado.medalla
    val nivel = estado.nivel
    val descripcion =
        when {
            !estado.conseguida -> stringResource(R.string.medallas_desc_bloqueada, medalla.nombre)
            nivel != null -> stringResource(R.string.medallas_desc_nivel, medalla.nombre, nombreNivel(nivel))
            else -> stringResource(R.string.medallas_desc_conseguida, medalla.nombre)
        }
    val fondo =
        when {
            !estado.conseguida -> MaterialTheme.colorScheme.surfaceContainerHighest
            nivel != null -> colorNivel(nivel)
            else -> MaterialTheme.colorScheme.primary
        }
    val tinta = if (estado.conseguida) TINTA_INSIGNIA else MaterialTheme.colorScheme.outline
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Medidas.zonaTactil)
            .clip(MaterialTheme.shapes.small)
            .testTag(ETIQUETA_MEDALLA + medalla.id)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = descripcion }
            .padding(vertical = Espacio.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        CirculoInsignia(medalla.id, fondo, tinta)
        Text(
            text = medalla.nombre,
            style = Ayuda.copy(fontWeight = if (elegida) FontWeight.Bold else FontWeight.SemiBold),
            color =
                if (estado.conseguida) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            textAlign = TextAlign.Center,
        )
        if (nivel != null) {
            Text(
                text = nombreNivel(nivel),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun CirculoInsignia(
    id: String,
    fondo: Color,
    tinta: Color,
) {
    Box(Modifier.size(LADO_INSIGNIA).clip(CircleShape).background(fondo), contentAlignment = Alignment.Center) {
        Icon(
            iconoMedalla(id),
            contentDescription = null,
            tint = tinta,
            modifier = Modifier.size(LADO_ICONO_INSIGNIA),
        )
    }
}

@Composable
private fun DetalleMedalla(estado: EstadoMedalla) {
    val medalla = estado.medalla
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = Espacio.s)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(Espacio.m)
            .testTag(ETIQUETA_MEDALLA_DETALLE)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        Text(
            text = medalla.nombre,
            style = Cuerpo.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(text = medalla.descripcion, style = Cuerpo, color = MaterialTheme.colorScheme.onSurface)
        if (!estado.conseguida) {
            Text(
                text = stringResource(R.string.medallas_sin_conseguir),
                style = Ayuda.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.medallas_como_conseguirla, medalla.pista),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
