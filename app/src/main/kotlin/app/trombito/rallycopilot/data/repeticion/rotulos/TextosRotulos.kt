package app.trombito.rallycopilot.data.repeticion.rotulos

import android.content.res.Resources
import app.trombito.rallycopilot.R

/** Todas las palabras fijas de los rótulos del vídeo, ya leídas de `strings_rotulos_video.xml` (solo español). */
@Suppress("LongParameterList")
class TextosRotulos(
    val marca: String,
    val viaje: String,
    val tramo: String,
    val meta: String,
    val salida: String,
    val record: String,
    val sector: String,
    val picoG: String,
    val cota: String,
    val unidadKmh: String,
    val unidadKm: String,
    val unidadM: String,
    val unidadG: String,
    val unidadS: String,
    val tarjeta: TextosTarjeta,
) {
    companion object {
        /** Lee los textos de los recursos de la app. */
        fun desde(recursos: Resources): TextosRotulos =
            TextosRotulos(
                marca = recursos.getString(R.string.rotulos_marca),
                viaje = recursos.getString(R.string.rotulos_viaje),
                tramo = recursos.getString(R.string.rotulos_tramo),
                meta = recursos.getString(R.string.rotulos_meta),
                salida = recursos.getString(R.string.rotulos_salida),
                record = recursos.getString(R.string.rotulos_record),
                sector = recursos.getString(R.string.rotulos_sector),
                picoG = recursos.getString(R.string.rotulos_pico_g),
                cota = recursos.getString(R.string.rotulos_cota),
                unidadKmh = recursos.getString(R.string.rotulos_unidad_kmh),
                unidadKm = recursos.getString(R.string.rotulos_unidad_km),
                unidadM = recursos.getString(R.string.rotulos_unidad_m),
                unidadG = recursos.getString(R.string.rotulos_unidad_g),
                unidadS = recursos.getString(R.string.rotulos_unidad_s),
                tarjeta =
                    TextosTarjeta(
                        titulo = recursos.getString(R.string.rotulos_llegada),
                        distancia = recursos.getString(R.string.rotulos_distancia),
                        tiempo = recursos.getString(R.string.rotulos_tiempo),
                        velocidadMedia = recursos.getString(R.string.rotulos_velocidad_media),
                        records = recursos.getString(R.string.rotulos_records),
                        fuerzasG = recursos.getString(R.string.rotulos_fuerzas_g),
                        gCurva = recursos.getString(R.string.rotulos_g_curva),
                        gFrenada = recursos.getString(R.string.rotulos_g_frenada),
                        gAceleracion = recursos.getString(R.string.rotulos_g_aceleracion),
                    ),
            )
    }
}

/** Textos de la tarjeta final. */
@Suppress("LongParameterList")
class TextosTarjeta(
    val titulo: String,
    val distancia: String,
    val tiempo: String,
    val velocidadMedia: String,
    val records: String,
    val fuerzasG: String,
    val gCurva: String,
    val gFrenada: String,
    val gAceleracion: String,
)
