package app.trombito.rallycopilot.data.copia

import android.database.sqlite.SQLiteDatabase
import java.io.File

/**
 * El par de claves de comunidad tal como viaja en la copia de seguridad: clave pública (SPKI, b64u), clave privada
 * (PKCS#8, b64u, **en claro**), seudónimo y color. Secreto: [toString] no lo muestra.
 */
class DatosIdentidadCopia(
    val clavePublica: String,
    val clavePrivada: String,
    val seudonimo: String,
    val color: Int,
) {
    override fun toString(): String = "DatosIdentidadCopia($seudonimo)"
}

/** Quien sabe sacar el par de claves del almacén privado para la copia y volver a guardarlo al restaurar. */
interface IdentidadCopiable {
    /** El par propio listo para la copia, o null si no hay identidad. */
    fun paraCopia(): DatosIdentidadCopia?

    /** Guarda el par de una copia restaurada como identidad de este móvil. */
    fun restaurar(datos: DatosIdentidadCopia)
}

/**
 * La tabla `identidad_respaldo` de la copia. En la base viva está siempre vacía (la clave privada vive cifrada con el
 * Keystore, que no es exportable); [escribir] la rellena solo en el archivo temporal que se comprime, y [extraer] la
 * lee y la borra del temporal antes de que pase a ser la base viva, con `secure_delete` para no dejar la clave en las
 * páginas libres. RIESGO documentado: la copia de seguridad no está cifrada, así que quien consiga el zip puede firmar
 * como este piloto (no puede leer grupos sin su clave, que también viaja en la copia).
 */
internal object TablaIdentidadCopia {
    private const val TABLA = "identidad_respaldo"
    private const val ID = 1

    fun escribir(
        copia: File,
        datos: DatosIdentidadCopia,
    ) {
        SQLiteDatabase.openDatabase(copia.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            if (!InspectorBase.existe(db, TABLA)) return
            db.beginTransaction()
            try {
                db.execSQL("DELETE FROM `$TABLA`")
                db.execSQL(
                    "INSERT INTO `$TABLA` (`id`, `clavePublica`, `clavePrivada`, `seudonimo`, `color`) " +
                        "VALUES (?, ?, ?, ?, ?)",
                    arrayOf<Any>(ID, datos.clavePublica, datos.clavePrivada, datos.seudonimo, datos.color),
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    /** La identidad de la copia (null si no lleva) y la deja vacía en el archivo. */
    fun extraer(copia: File): DatosIdentidadCopia? =
        SQLiteDatabase.openDatabase(copia.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            if (!InspectorBase.existe(db, TABLA)) return null
            val datos =
                db
                    .rawQuery(
                        "SELECT clavePublica, clavePrivada, seudonimo, color FROM `$TABLA` WHERE id = ?",
                        arrayOf(ID.toString()),
                    ).use { c ->
                        if (c.moveToFirst()) {
                            DatosIdentidadCopia(c.getString(0), c.getString(1), c.getString(2), c.getInt(3))
                        } else {
                            null
                        }
                    }
            db.rawQuery("PRAGMA secure_delete = ON", null).use { it.moveToFirst() }
            db.execSQL("DELETE FROM `$TABLA`")
            datos
        }
}
