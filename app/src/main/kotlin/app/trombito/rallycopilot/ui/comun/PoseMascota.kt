package app.trombito.rallycopilot.ui.comun

import androidx.annotation.DrawableRes
import app.trombito.rallycopilot.R

/**
 * Las poses de Trombito con casco, sin brazos ni guante blanco: [SALUDANDO] (bienvenida y diálogos), [BANDERA] (metas
 * y finales) y [DORMIDO] (estados vacíos). Se pintan con [TrombitoAnimado]; nunca sobre el mapa en marcha.
 * [recurso] es la pose entera y estática (también la usan el póster del mes y el modo sin animaciones).
 */
enum class PoseMascota(
    @DrawableRes val recurso: Int,
) {
    SALUDANDO(R.drawable.mascota_saludando),
    BANDERA(R.drawable.mascota_bandera),
    DORMIDO(R.drawable.mascota_dormido),
}
