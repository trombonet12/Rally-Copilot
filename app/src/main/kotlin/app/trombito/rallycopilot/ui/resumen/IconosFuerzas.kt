package app.trombito.rallycopilot.ui.resumen

import androidx.compose.ui.graphics.vector.ImageVector
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.Maniobra
import app.trombito.rallycopilot.ui.comun.iconoTrazo

/** Maniobras del análisis de fuerzas G: doble galón atrás al frenar, adelante al acelerar, flechas al girar. */
internal object IconosFuerzas {
    val CurvaIzquierda: ImageVector by lazy {
        iconoTrazo("CurvaIzquierda") { linea("M18 20V12Q18 7 13 7H6M10 3L6 7L10 11") }
    }

    val CurvaDerecha: ImageVector by lazy {
        iconoTrazo("CurvaDerecha") { linea("M6 20V12Q6 7 11 7H18M14 3L18 7L14 11") }
    }

    fun de(maniobra: Maniobra): ImageVector =
        when (maniobra) {
            Maniobra.FRENANDO -> Iconos.Frenada
            Maniobra.ACELERANDO -> Iconos.Aceleracion
            Maniobra.CURVA_IZQUIERDA -> CurvaIzquierda
            Maniobra.CURVA_DERECHA -> CurvaDerecha
        }
}
