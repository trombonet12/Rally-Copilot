package app.trombito.rallycopilot.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.ajustes.TamanoTextoConduccion
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.Nota
import app.trombito.rallycopilot.motor.notas.NotaVisible
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import app.trombito.rallycopilot.ui.maniobras.BannerManiobra
import app.trombito.rallycopilot.ui.navegacion.notas.CarreteNotas
import app.trombito.rallycopilot.ui.navegacion.notas.NotasUiState
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.LocalTamanoTextoConduccion

const val ETIQUETA_TAMANO_TEXTO_PREFIJO = "ajustes-texto-"
const val ETIQUETA_PREVISTA_TEXTO = "ajustes-prevista-texto"

private const val VIA_EJEMPLO = "Ma-10"
private const val DISTANCIA_CARTEL_EJEMPLO_M = 350.0
private const val DISTANCIA_SEGUNDA_NOTA_M = 250.0
private const val GRADO_SEGUNDA_NOTA = 3
private const val LETRA_PEQUENA_SP = 16
private const val LETRA_MEDIANA_SP = 22
private const val LETRA_GRANDE_SP = 28

/**
 * Tamaño del texto de conducción: tres botones con una «A» que crece (Normal, Grande y Muy grande) y su nombre debajo.
 * Al tocar uno la vista previa de arriba enseña el cartel de maniobra y la nota con ese tamaño.
 */
@Composable
internal fun ControlesTexto(
    tamano: TamanoTextoConduccion,
    onTamano: (TamanoTextoConduccion) -> Unit,
) {
    Opcion(R.string.ajustes_texto_titulo, R.string.ajustes_texto_detalle) {
        FilaOpciones {
            TamanoTextoConduccion.entries.forEachIndexed { indice, opcion ->
                val nombre = stringResource(opcion.nombre())
                BotonIconoEtiquetado(
                    etiqueta = nombre,
                    descripcion = nombre,
                    seleccionado = opcion == tamano,
                    onClick = { onTamano(opcion) },
                    etiquetaPrueba = ETIQUETA_TAMANO_TEXTO_PREFIJO + opcion.name.lowercase(),
                    modifier = Modifier.weight(1f),
                ) { LetraA(indice) }
            }
        }
    }
}

/** La «A» del botón: más grande cuanto mayor el tamaño ([paso] de 0 a 2). */
@Composable
private fun LetraA(paso: Int) {
    val tamano =
        when (paso) {
            0 -> LETRA_PEQUENA_SP
            1 -> LETRA_MEDIANA_SP
            else -> LETRA_GRANDE_SP
        }
    Text(
        text = "A",
        color = LocalContentColor.current,
        style = TextStyle(fontSize = tamano.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic),
    )
}

/**
 * Vista previa del texto de conducción: el cartel de la próxima maniobra y el carrete de notas de verdad (los mismos
 * composables que el mapa), con el [tamano] que se está eligiendo. Si la tarjeta tiene un alto fijo (pantalla apaisada)
 * y el contenido no cabe, se [desplazable] en vez de cortarse; si la tarjeta crece con el contenido, no hace falta.
 */
@Composable
internal fun PrevistaTexto(
    tamano: TamanoTextoConduccion,
    desplazable: Boolean = true,
) {
    val descripcion = stringResource(R.string.ajustes_texto_prevista_descripcion, stringResource(tamano.nombre()))
    val frase = stringResource(R.string.ajustes_texto_ejemplo_frase)
    val notas =
        NotasUiState(
            visibles =
                listOf(
                    NotaEjemplo.visible(),
                    NotaVisible(
                        ElementoHoja.DeNota(Nota(0.0, 0.0, Direccion.IZQUIERDA, GRADO_SEGUNDA_NOTA)),
                        DISTANCIA_SEGUNDA_NOTA_M,
                        activa = false,
                    ),
                ),
        )
    CompositionLocalProvider(LocalTamanoTextoConduccion provides tamano) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag(ETIQUETA_PREVISTA_TEXTO)
                    .semantics(mergeDescendants = true) { contentDescription = descripcion }
                    .then(if (desplazable) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            verticalArrangement = Arrangement.spacedBy(Espacio.s),
        ) {
            BannerManiobra(
                tipo = TipoManiobra.IZQUIERDA,
                distanciaM = DISTANCIA_CARTEL_EJEMPLO_M,
                frase = frase,
                siguiente = null,
                via = VIA_EJEMPLO,
            )
            CarreteNotas(notas, animar = false)
        }
    }
}
