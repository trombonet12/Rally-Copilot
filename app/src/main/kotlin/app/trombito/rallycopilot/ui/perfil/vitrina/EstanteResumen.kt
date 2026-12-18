package app.trombito.rallycopilot.ui.perfil.vitrina

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.motor.perfil.VitrinaMedallas
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono

private const val TROFEOS_EN_EL_ESTANTE = 5
private val ANCHO_TROFEO_ESTANTE = 52.dp
private val NOMBRE_ESTANTE_MAXIMO = 12.sp

/**
 * Los cinco trofeos del estante resumen: los mejores conseguidos (oro antes que plata antes que bronce) y, si no
 * llegan a cinco, las siluetas de los que van más avanzados para rellenar.
 */
private fun trofeosDelEstante(medallas: List<EstadoMedalla>): List<EstadoMedalla> {
    val mejores = VitrinaMedallas.mejores(medallas, TROFEOS_EN_EL_ESTANTE)
    val faltan = TROFEOS_EN_EL_ESTANTE - mejores.size
    if (faltan <= 0) return mejores
    val siluetas =
        medallas
            .filter { !it.medalla.esCaracter && !it.conseguida && !it.bloqueada }
            .sortedByDescending { it.progreso }
            .take(faltan)
    return mejores + siluetas
}

/**
 * Estante resumen para el Perfil: una vitrina pequeña con los cinco mejores trofeos de las [medallas] (dibujados con
 * su nombre) y, debajo, la fila «Casi» con el trofeo que más cerca está de subir y su porcentaje. Tocar un trofeo o la
 * fila llama a [onVerVitrinas] (abre la pantalla de vitrinas) o, si se da [onTrofeo], a este con el id del trofeo
 * (para abrir directamente su detalle). Sin [medallas] no dibuja nada.
 */
@Composable
fun EstanteResumen(
    medallas: List<EstadoMedalla>,
    onVerVitrinas: () -> Unit,
    modifier: Modifier = Modifier,
    onTrofeo: ((String) -> Unit)? = null,
) {
    if (medallas.isEmpty()) return
    val alTocar: (String) -> Unit = onTrofeo ?: { onVerVitrinas() }
    val paleta = paletaVitrina()
    val trofeos = remember(medallas) { trofeosDelEstante(medallas) }
    val casi = remember(medallas) { VitrinaMedallas.casi(medallas) }
    val descripcion = stringResource(R.string.vitrina_desc_resumen)
    Column(
        modifier
            .fillMaxWidth()
            .maderaDeMueble(paleta, RoundedCornerShape(12.dp))
            .padding(6.dp)
            .testTag(ETIQUETA_ESTANTE_RESUMEN),
    ) {
        CristalVitrina(Modifier.semantics { contentDescription = descripcion }) {
            Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 8.dp)) {
                repeat(TROFEOS_EN_EL_ESTANTE) { i ->
                    val estado = trofeos.getOrNull(i)
                    if (estado != null) {
                        TrofeoDelEstante(estado, { alTocar(estado.medalla.id) }, Modifier.weight(1f))
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
            TablaVitrina(Modifier.padding(horizontal = 4.dp))
            if (casi != null) {
                FilaCasi(casi, { alTocar(casi.medalla.id) })
            } else {
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun TrofeoDelEstante(
    estado: EstadoMedalla,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val descripcion = descripcionTrofeo(estado)
    val color =
        if (estado.conseguida) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(ETIQUETA_ESTANTE_TROFEO + estado.medalla.id)
            .semantics {
                contentDescription = descripcion
                role = Role.Button
            }.padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Trofeo(aspectoDe(estado), TrazosTrofeo.claveDe(estado.medalla.id), ANCHO_TROFEO_ESTANTE)
        TextoAjustado(
            texto = estado.medalla.corto,
            color = color,
            tamanoMaximo = NOMBRE_ESTANTE_MAXIMO,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

/** «Casi · Cazacurvas ▮▮▮▯ 87 %»: el trofeo que más cerca está de subir; toda la fila abre su detalle. */
@Composable
private fun FilaCasi(
    estado: EstadoMedalla,
    onClick: () -> Unit,
) {
    val porciento = porcentaje(estado.progreso)
    val descripcion = stringResource(R.string.vitrina_casi_desc, estado.medalla.nombre, porciento)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .testTag(ETIQUETA_ESTANTE_CASI)
            .semantics {
                contentDescription = descripcion
                role = Role.Button
            }.padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.vitrina_casi),
            style = EtiquetaIcono,
            color = MaterialTheme.colorScheme.primary,
        )
        TextoAjustado(
            texto = estado.medalla.corto,
            color = MaterialTheme.colorScheme.onSurface,
            tamanoMaximo = 12.sp,
            alineacion = TextAlign.Start,
            modifier = Modifier.weight(1f, fill = false),
        )
        BarraLaton(estado.progreso.toFloat(), Modifier.weight(1f))
        Text(
            text = stringResource(R.string.vitrina_porcentaje, porciento),
            style = Ayuda.copy(fontSize = 12.sp, lineHeight = 16.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
