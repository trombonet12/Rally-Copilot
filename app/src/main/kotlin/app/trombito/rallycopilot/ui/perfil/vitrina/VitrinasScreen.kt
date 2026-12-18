package app.trombito.rallycopilot.ui.perfil.vitrina

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.perfil.CategoriaVitrina
import app.trombito.rallycopilot.motor.perfil.EstadoMedalla
import app.trombito.rallycopilot.motor.perfil.UnidadMedalla
import app.trombito.rallycopilot.motor.perfil.VitrinaMedallas
import app.trombito.rallycopilot.ui.comun.CargandoWrc
import app.trombito.rallycopilot.ui.comun.EstadoVacioWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.OpcionSegmento
import app.trombito.rallycopilot.ui.comun.PantallaWrc
import app.trombito.rallycopilot.ui.comun.SelectorSegmentadoWrc
import app.trombito.rallycopilot.ui.comun.VarianteVacio
import app.trombito.rallycopilot.ui.comun.rememberReducirMovimiento
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Radios

private val ANCHO_MAXIMO_VITRINA = 560.dp

/**
 * Lo que enseña la pantalla de vitrinas: los trofeos y etiquetas evaluados de todo el catálogo ([medallas], también los
 * que aún no se han ganado) y los km con fuerzas G ([kmConG], para la nota del estante de Estilo; null si no hay).
 */
data class VitrinasUiState(
    val cargando: Boolean = true,
    val error: Boolean = false,
    val medallas: List<EstadoMedalla> = emptyList(),
    val kmConG: Double? = null,
)

/** Qué trofeos deja pasar el selector de arriba. */
enum class FiltroVitrina { TODAS, CONSEGUIDAS, CERCA }

/** Los [estados] que deja pasar el [filtro]; [FiltroVitrina.CERCA] son los que pasan del 60 % de su siguiente nivel. */
internal fun filtrarVitrina(
    estados: List<EstadoMedalla>,
    filtro: FiltroVitrina,
): List<EstadoMedalla> =
    when (filtro) {
        FiltroVitrina.TODAS -> estados
        FiltroVitrina.CONSEGUIDAS -> estados.filter { it.conseguida }
        FiltroVitrina.CERCA -> estados.filter { VitrinaMedallas.cerca(it) }
    }

/** Todos los trofeos en el orden en que se ven: estante a estante y, en cada uno, de más a menos logrado. */
internal fun ordenDeVitrina(medallas: List<EstadoMedalla>): List<EstadoMedalla> =
    CategoriaVitrina.entries.flatMap { categoria ->
        VitrinaMedallas.ordenar(medallas.filter { it.medalla.categoria == categoria })
    }

/** Un estante listo para pintar: sus trofeos ya filtrados y ordenados, y cuántos lleva conseguidos en total. */
private class DatosMueble(
    val categoria: CategoriaVitrina,
    val estados: List<EstadoMedalla>,
    val conseguidos: Int,
)

private fun mueblesDe(
    medallas: List<EstadoMedalla>,
    filtro: FiltroVitrina,
): List<DatosMueble> =
    CategoriaVitrina.entries.mapNotNull { categoria ->
        val delEstante = medallas.filter { it.medalla.categoria == categoria }
        val visibles = VitrinaMedallas.ordenar(filtrarVitrina(delEstante, filtro))
        if (visibles.isEmpty()) null else DatosMueble(categoria, visibles, delEstante.count { it.conseguida })
    }

/**
 * Pantalla de vitrinas: un mueble por estante (Carretera, Vías, Estilo, Constancia y Carácter) con sus trofeos en
 * baldas, un contador de trofeos en la barra y un filtro Todas / Conseguidas / Cerca. Al tocar un trofeo se abre su
 * detalle en una hoja; con [trofeoInicial] se abre ya el de ese id. [reducirMovimiento] quita balanceos y destellos.
 */
@Composable
fun VitrinasScreen(
    estado: VitrinasUiState,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
    trofeoInicial: String? = null,
    reducirMovimiento: Boolean = rememberReducirMovimiento(),
) {
    var filtro by rememberSaveable { mutableStateOf(FiltroVitrina.TODAS) }
    var abierto by rememberSaveable { mutableStateOf(trofeoInicial) }
    PantallaWrc(
        titulo = stringResource(R.string.vitrina_titulo),
        onVolver = onVolver,
        modifier = modifier.testTag(ETIQUETA_VITRINAS),
        acciones = {
            if (!estado.cargando && !estado.error) ContadorEstrellas(VitrinaMedallas.estrellas(estado.medallas))
        },
    ) {
        when {
            estado.cargando -> {
                CargandoWrc(stringResource(R.string.vitrina_cargando), Modifier.weight(1f))
            }

            estado.error -> {
                EstadoVacioWrc(
                    icono = Iconos.Bandera,
                    titulo = stringResource(R.string.vitrina_error_titulo),
                    texto = stringResource(R.string.vitrina_error_texto),
                    etiqueta = ETIQUETA_VITRINA_ERROR,
                    modifier = Modifier.weight(1f),
                    variante = VarianteVacio.ERROR,
                )
            }

            else -> {
                CuerpoVitrinas(estado, filtro, { filtro = it }, { abierto = it })
            }
        }
    }
    if (!estado.cargando && !estado.error) {
        // Los vecinos siguen lo que se ve con el filtro puesto; si el trofeo abierto no está ahí, todo el catálogo.
        val orden =
            remember(estado.medallas, filtro, abierto) {
                val visibles = mueblesDe(estado.medallas, filtro).flatMap { it.estados }
                if (visibles.any { it.medalla.id == abierto }) visibles else ordenDeVitrina(estado.medallas)
            }
        val posicion = abierto?.let { id -> orden.indexOfFirst { it.medalla.id == id } } ?: -1
        if (posicion >= 0) {
            HojaTrofeo(
                estado = orden[posicion],
                anterior = orden.getOrNull(posicion - 1),
                siguiente = orden.getOrNull(posicion + 1),
                onIr = { abierto = it },
                onCerrar = { abierto = null },
                reducirMovimiento = reducirMovimiento,
            )
        }
    }
}

/** El «13 ★» de la barra: cuántos trofeos hay conseguidos (las etiquetas de carácter no cuentan). */
@Composable
private fun ContadorEstrellas(conseguidos: Int) {
    val descripcion = pluralStringResource(R.plurals.vitrina_estrellas_desc, conseguidos, conseguidos)
    Surface(
        shape = Radios.formaPildora,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier =
            Modifier
                .padding(end = Espacio.m)
                .testTag(ETIQUETA_VITRINA_CONTADOR)
                .semantics(mergeDescendants = true) { contentDescription = descripcion },
    ) {
        Text(
            text = stringResource(R.string.vitrina_estrellas, conseguidos),
            style = EtiquetaIcono.copy(fontSize = 14.sp, lineHeight = 18.sp),
            modifier = Modifier.padding(horizontal = Espacio.m, vertical = Espacio.s),
        )
    }
}

@Composable
private fun ColumnScope.CuerpoVitrinas(
    estado: VitrinasUiState,
    filtro: FiltroVitrina,
    onFiltro: (FiltroVitrina) -> Unit,
    onTrofeo: (String) -> Unit,
) {
    val muebles = remember(estado.medallas, filtro) { mueblesDe(estado.medallas, filtro) }
    val opciones =
        listOf(
            OpcionSegmento(FiltroVitrina.TODAS, stringResource(R.string.vitrina_filtro_todas)),
            OpcionSegmento(FiltroVitrina.CONSEGUIDAS, stringResource(R.string.vitrina_filtro_conseguidas)),
            OpcionSegmento(FiltroVitrina.CERCA, stringResource(R.string.vitrina_filtro_cerca)),
        )
    val notaG = estado.kmConG?.let { stringResource(R.string.vitrina_nota_g, textoValor(UnidadMedalla.KM, it)) }
    LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(horizontal = Espacio.l, vertical = Espacio.s),
        verticalArrangement = Arrangement.spacedBy(Espacio.l),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "filtro") {
            SelectorSegmentadoWrc(opciones, filtro, onFiltro, Modifier.widthIn(max = ANCHO_MAXIMO_VITRINA))
        }
        if (muebles.isEmpty()) {
            item(key = "vacio") { VitrinaSinResultados(filtro) }
        } else {
            items(muebles, key = { it.categoria }) { mueble ->
                MuebleVitrina(
                    categoria = mueble.categoria,
                    estados = mueble.estados,
                    conseguidos = mueble.conseguidos,
                    onTrofeo = onTrofeo,
                    modifier = Modifier.widthIn(max = ANCHO_MAXIMO_VITRINA).fillMaxWidth(),
                    nota = if (mueble.categoria == CategoriaVitrina.ESTILO) notaG else null,
                )
            }
        }
    }
}

@Composable
private fun VitrinaSinResultados(filtro: FiltroVitrina) {
    val cerca = filtro == FiltroVitrina.CERCA
    val titulo = if (cerca) R.string.vitrina_vacio_cerca_titulo else R.string.vitrina_vacio_conseguidas_titulo
    val texto = if (cerca) R.string.vitrina_vacio_cerca_texto else R.string.vitrina_vacio_conseguidas_texto
    EstadoVacioWrc(
        icono = Iconos.Bandera,
        titulo = stringResource(titulo),
        texto = stringResource(texto),
        etiqueta = ETIQUETA_VITRINA_VACIO,
    )
}
