package app.trombito.rallycopilot.ui.perfil

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.domain.perfil.ConduccionPerfil
import app.trombito.rallycopilot.domain.perfil.TemporadaPiloto
import app.trombito.rallycopilot.motor.analisis.ResumenMes
import app.trombito.rallycopilot.ui.comun.EstadoVacioWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.ListaEsqueletoWrc
import app.trombito.rallycopilot.ui.comun.PantallaWrc
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteVacio
import app.trombito.rallycopilot.ui.comunidad.IconosComunidad
import app.trombito.rallycopilot.ui.perfil.vitrina.EstanteResumen
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Medidas
import java.time.YearMonth

const val ETIQUETA_PERFIL_CARGANDO = "perfil-cargando"
const val ETIQUETA_PERFIL_VACIO = "perfil-vacio"
const val ETIQUETA_PERFIL_ERROR = "perfil-error"
const val ETIQUETA_PERFIL_TEMPORADA_ERROR = "perfil-temporada-error"
const val ETIQUETA_PERFIL_VER_VIAJES = "perfil-ver-viajes"
const val ETIQUETA_PERFIL_VER_CARRETERAS = "perfil-ver-carreteras"
const val ETIQUETA_PERFIL_VER_GRUPOS = "perfil-ver-grupos"
const val ETIQUETA_PERFIL_VITRINA = "perfil-vitrina"
const val ETIQUETA_PERFIL_VER_VITRINAS = "perfil-ver-vitrinas"

/**
 * Callbacks del perfil: abrir el resumen de un viaje, los viajes, los tramos con récords, las carreteras, los grupos de
 * amigos y la vitrina de trofeos; elegir [onPeriodo] (Todo o Este mes) y compartir como imagen el resumen del mes
 * ([onCompartirMes], desde la hoja que abre el icono de la barra; [onMesPoster] elige el mes de la hoja y
 * [onCerrarHoja] avisa de que se cerró).
 */
data class AccionesPerfil(
    val onVolver: () -> Unit = {},
    val onVerViaje: (recorridoId: Long) -> Unit = {},
    val onVerViajes: () -> Unit = {},
    val onVerRecords: () -> Unit = {},
    val onVerCarreteras: () -> Unit = {},
    val onVerGrupos: () -> Unit = {},
    val onVerVitrinas: () -> Unit = {},
    val onVerTrofeo: (trofeoId: String) -> Unit = {},
    val onPeriodo: (PeriodoKpi) -> Unit = {},
    val onCompartirMes: (ResumenMes) -> Unit = {},
    val onCerrarHoja: () -> Unit = {},
    val onMesPoster: (YearMonth) -> Unit = {},
)

/**
 * Perfil del piloto, una sola pantalla de arriba abajo: la cabecera con el nivel, las seis cifras (Todo o Este mes),
 * el último viaje, la actividad, cómo conduces, el estante de trofeos, los récords, tus carreteras y los accesos a
 * viajes, carreteras y grupos. Compartir el mes es el icono de la barra. [falloCompartir] avisa en la hoja de que no
 * se pudo preparar la imagen; [estilo] es el estilo de conducción de todos los viajes (null si aún no hay datos) y
 * [conduccion] las estadísticas de por dónde conduce con sus trofeos (null mientras se calculan). [vistaPrevia] dibuja
 * el póster de la hoja de compartir (null: la hoja enseña las cifras del mes).
 */
@Composable
@Suppress("LongParameterList") // estado, acciones y los datos opcionales de la pantalla
fun PerfilScreen(
    estado: PerfilUiState,
    acciones: AccionesPerfil,
    modifier: Modifier = Modifier,
    falloCompartir: Boolean = false,
    estilo: EstiloConduccion? = null,
    conduccion: ConduccionPerfil? = null,
    vistaPrevia: suspend (ResumenMes) -> Bitmap? = { null },
) {
    var hojaAbierta by rememberSaveable { mutableStateOf(false) }
    val datos = estado.temporada
    val compartible = !estado.cargando && !estado.error && !estado.vacio && datos != null
    PantallaWrc(
        titulo = stringResource(R.string.inicio_perfil),
        onVolver = acciones.onVolver,
        modifier = modifier,
        acciones = { if (compartible) BotonCompartirBarra { hojaAbierta = true } },
    ) {
        CuerpoPerfil(estado, acciones, estilo, conduccion)
    }
    if (hojaAbierta && datos != null) {
        HojaCompartirMes(
            resumen = estado.resumenPoster ?: datos.temporada.resumenMes,
            fallo = falloCompartir,
            acciones =
                AccionesHoja(
                    onCompartir = acciones.onCompartirMes,
                    alCerrar = {
                        hojaAbierta = false
                        acciones.onCerrarHoja()
                    },
                    onMes = acciones.onMesPoster,
                ),
            meses = estado.mesesPoster,
            vistaPrevia = vistaPrevia,
        )
    }
}

/** Lo que dibuja el perfil según su estado: cargando, error, vacío, error de temporada o el contenido. */
@Composable
private fun ColumnScope.CuerpoPerfil(
    estado: PerfilUiState,
    acciones: AccionesPerfil,
    estilo: EstiloConduccion?,
    conduccion: ConduccionPerfil?,
) {
    val datos = estado.temporada
    when {
        estado.cargando -> {
            Box(Modifier.fillMaxSize().testTag(ETIQUETA_PERFIL_CARGANDO)) { ListaEsqueletoWrc(filas = 3) }
        }

        estado.error -> {
            EstadoVacioWrc(
                icono = Iconos.Cronometro,
                titulo = stringResource(R.string.perfil_error_titulo),
                texto = stringResource(R.string.perfil_error_texto),
                etiqueta = ETIQUETA_PERFIL_ERROR,
                variante = VarianteVacio.ERROR,
                modifier = Modifier.fillMaxSize(),
            )
        }

        estado.vacio -> {
            EstadoVacioWrc(
                icono = Iconos.Cronometro,
                titulo = stringResource(R.string.perfil_vacio_titulo),
                texto = stringResource(R.string.perfil_vacio_texto),
                etiqueta = ETIQUETA_PERFIL_VACIO,
                modifier = Modifier.weight(1f),
            )
            EnlaceGrupos(acciones.onVerGrupos, Modifier.padding(Espacio.l))
        }

        datos != null -> {
            ContenidoPerfil(estado, datos, acciones, estilo, conduccion)
        }

        estado.temporadaError -> {
            EstadoVacioWrc(
                icono = Iconos.Cronometro,
                titulo = stringResource(R.string.perfil_error_titulo),
                texto = stringResource(R.string.perfil_temporada_error),
                etiqueta = ETIQUETA_PERFIL_TEMPORADA_ERROR,
                variante = VarianteVacio.ERROR,
                modifier = Modifier.fillMaxSize(),
            )
        }

        else -> {
            Box(Modifier.fillMaxSize().testTag(ETIQUETA_PERFIL_CARGANDO)) { ListaEsqueletoWrc(filas = 3) }
        }
    }
}

@Composable
private fun ContenidoPerfil(
    estado: PerfilUiState,
    datos: TemporadaPiloto,
    acciones: AccionesPerfil,
    estilo: EstiloConduccion?,
    conduccion: ConduccionPerfil?,
) {
    val temporada = datos.temporada
    val tablero = estado.tablero
    val kpis =
        remember(datos, conduccion, tablero.ritmoKmh, tablero.analisis, estado.periodo) {
            kpisPerfil(datos, conduccion, tablero.ritmoKmh, estado.periodo, tablero.analisis)
        }
    val (carreteras, totalCarreteras) =
        remember(conduccion, datos) {
            carreterasConReferencia(conduccion?.resumen?.vias, datos.carne, CARRETERAS_VISIBLES)
        }
    val records = remember(temporada.records) { filasRecords(temporada.records, RECORDS_VISIBLES) }
    val trofeos = conduccion?.medallas?.count { it.conseguida && !it.medalla.esCaracter }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Espacio.l),
        verticalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        item { CabeceraPiloto(temporada.nivel, temporada.racha.actual, trofeos) }
        item { BloqueKpis(kpis, estado.periodo, acciones.onPeriodo) }
        estado.tablero.ultimoViaje?.let { ultimo ->
            item { FilaUltimoViaje(ultimo, tablero.ritmoUltimoViaje, onClick = { acciones.onVerViaje(ultimo.id) }) }
        }
        if (temporada.kmPorSemana.isNotEmpty()) {
            item { BloqueActividad(temporada.kmPorSemana, estado.analisis.salidas) }
        }
        item { BloqueComoConduces(estilo, conduccion?.resumen?.vias, estado.analisis) }
        if (conduccion != null && conduccion.medallas.isNotEmpty()) {
            item { BloqueVitrina(conduccion, trofeos ?: 0, acciones) }
        }
        if (records.isNotEmpty()) {
            item { BloqueRecords(records, tramosConRecord(temporada.records), acciones.onVerRecords) }
        }
        if (carreteras.isNotEmpty()) {
            item { BloqueCarreteras(carreteras, totalCarreteras, acciones.onVerCarreteras) }
        }
        item { AccesosPerfil(acciones) }
    }
}

/** El estante de trofeos con su encabezado: cuántos hay conseguidos y «Ver» que abre las vitrinas. */
@Composable
private fun BloqueVitrina(
    conduccion: ConduccionPerfil,
    trofeos: Int,
    acciones: AccionesPerfil,
) {
    Column(Modifier.testTag(ETIQUETA_PERFIL_VITRINA), verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        EncabezadoBloque(
            icono = Iconos.Estrella,
            titulo = stringResource(R.string.vitrina_titulo),
            modifier = Modifier.padding(horizontal = Espacio.xs),
            contador = trofeos.toString(),
            onAccion = acciones.onVerVitrinas,
            descripcionAccion = stringResource(R.string.perfil_ver_vitrinas),
            etiquetaAccion = ETIQUETA_PERFIL_VER_VITRINAS,
        )
        EstanteResumen(conduccion.medallas, acciones.onVerVitrinas, onTrofeo = acciones.onVerTrofeo)
    }
}

/** Los tres accesos en una fila: viajes, carreteras y grupos de amigos, cada uno con su icono y una palabra. */
@Composable
private fun AccesosPerfil(acciones: AccionesPerfil) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
        AccesoPerfil(
            Iconos.Cronometro,
            stringResource(R.string.perfil_acceso_viajes),
            ETIQUETA_PERFIL_VER_VIAJES,
            acciones.onVerViajes,
            Modifier.weight(1f),
        )
        AccesoPerfil(
            Iconos.Direcciones,
            stringResource(R.string.perfil_acceso_carreteras),
            ETIQUETA_PERFIL_VER_CARRETERAS,
            acciones.onVerCarreteras,
            Modifier.weight(1f),
        )
        AccesoPerfil(
            IconosComunidad.Grupo,
            stringResource(R.string.perfil_acceso_grupos),
            ETIQUETA_PERFIL_VER_GRUPOS,
            acciones.onVerGrupos,
            Modifier.weight(1f),
            descripcion = stringResource(R.string.comunidad_acceso),
        )
    }
}

@Composable
@Suppress("LongParameterList") // icono, texto, etiqueta de prueba, acción, modificador y descripción accesible
private fun AccesoPerfil(
    icono: ImageVector,
    texto: String,
    etiqueta: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    descripcion: String = texto,
) {
    TarjetaWrc(
        modifier = modifier.heightIn(min = Medidas.zonaTactil).testTag(etiqueta),
        relleno = Espacio.m,
        onClick = onClick,
    ) {
        Column(
            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = descripcion },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Espacio.xs),
        ) {
            Icon(icono, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                text = texto,
                style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

/** «Grupos de amigos»: la entrada a los grupos, también para quien aún no ha hecho ningún viaje. */
@Composable
private fun EnlaceGrupos(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TarjetaWrc(
        modifier = modifier.fillMaxWidth().heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_PERFIL_VER_GRUPOS),
        relleno = Espacio.m,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.m)) {
            Icon(IconosComunidad.Grupo, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                text = stringResource(R.string.comunidad_acceso),
                style = EtiquetaIcono.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Icon(Iconos.FlechaDerecha, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}
