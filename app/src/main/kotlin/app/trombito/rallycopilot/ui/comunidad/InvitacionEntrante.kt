package app.trombito.rallycopilot.ui.comunidad

import android.content.Intent
import android.net.Uri
import app.trombito.rallycopilot.motor.comunidad.Invitacion

/**
 * El texto de invitación (`rc1.…`) de un enlace web de grupo abierto desde otra app: el enlace https de la página de
 * invitación, con la invitación en el fragmento. Null si el intent no es ese enlace (el arranque normal, un GPX, un
 * atajo o la invitación con esquema propio `rallycopilot://`, que atiende `ProveedorInvitacionEntrante`). Un enlace sin
 * fragmento da texto vacío, para que se avise de que no es válido en vez de ignorarlo.
 */
fun Intent.textoDeEnlaceWeb(): String? {
    if (action != Intent.ACTION_VIEW) return null
    val uri = data ?: return null
    return if (esEnlaceWeb(uri)) uri.fragment.orEmpty() else null
}

private fun esEnlaceWeb(uri: Uri): Boolean {
    val enlace = Uri.parse(Invitacion.ENLACE)
    return uri.scheme == enlace.scheme &&
        uri.host == enlace.host &&
        uri.path.orEmpty().trimEnd('/') == enlace.path.orEmpty().trimEnd('/')
}
