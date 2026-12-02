package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Conecta el escáner con [unirse] (el ViewModel de toda la actividad): el texto leído pasa a la confirmación «Unirte a
 * <nombre>» (o al aviso de invitación no válida) y se vuelve a la lista de grupos, donde se enseña.
 */
@Composable
fun EscanearRoute(
    unirse: UnirseViewModel,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EscanearScreen(
        permiso = rememberPermisoCamara(),
        onLeido = { texto ->
            unirse.recibir(texto)
            onVolver()
        },
        onVolver = onVolver,
        modifier = modifier,
    )
}
