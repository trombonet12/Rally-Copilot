package app.trombito.rallycopilot.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Un grupo de amigos al que pertenece este móvil (H38–H41). [invitacion] es el texto `rc1.…` completo: lleva la clave
 * secreta del grupo, así que viaja con la copia de seguridad y no se registra nunca.
 */
@Entity(tableName = "grupo")
data class GrupoEntity(
    @PrimaryKey val id: String,
    val nombre: String,
    val invitacion: String,
    val creadoEn: Long,
)

/**
 * Un piloto conocido de un grupo: [autor] (16 hex), [seudonimo], [color] ARGB y su clave pública ([clave], SPKI b64u).
 * Se actualiza solo con presentaciones firmadas que no se habían visto.
 */
@Entity(
    tableName = "miembro",
    primaryKeys = ["grupoId", "autor"],
    foreignKeys = [
        ForeignKey(
            entity = GrupoEntity::class,
            parentColumns = ["id"],
            childColumns = ["grupoId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class MiembroEntity(
    val grupoId: String,
    val autor: String,
    val seudonimo: String,
    val color: Int,
    val clave: String,
)

/**
 * Mensaje cifrado de grupo tal como llegó, para reexportarlo. [clave] deduplica por CONTENIDO (no por el texto
 * cifrado, que cambia con cada nonce): `p|autor|celda|dia|totalMs` para pasadas y `m|autor|seudonimo|color` para
 * presentaciones. Lo recibido se queda para siempre.
 */
@Entity(
    tableName = "mensaje_grupo",
    primaryKeys = ["grupoId", "clave"],
    foreignKeys = [
        ForeignKey(
            entity = GrupoEntity::class,
            parentColumns = ["id"],
            childColumns = ["grupoId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class MensajeGrupoEntity(
    val grupoId: String,
    val clave: String,
    val texto: String,
    val recibidoEn: Long,
)

/**
 * Pasada de un miembro (propia o recibida) ya verificada. [marcas] va como `distanciaM:tMs` separadas por `;`. Una
 * pasada que no valida nunca llega aquí (se rechaza al importar), así que [firmaOk] siempre es true: es el seguro de
 * las consultas por si algún día se guardan pasadas en espera. La clave primaria es el contenido (autor, celda, día y
 * tiempo): la misma pasada recibida por dos vías no se duplica.
 */
@Entity(
    tableName = "pasada_grupo",
    primaryKeys = ["grupoId", "autor", "celdaId", "dia", "totalMs"],
    foreignKeys = [
        ForeignKey(
            entity = GrupoEntity::class,
            parentColumns = ["id"],
            childColumns = ["grupoId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["grupoId", "celdaId", "huella"]), Index(value = ["celdaId"])],
)
data class PasadaGrupoEntity(
    val grupoId: String,
    val autor: String,
    val celdaId: String,
    val huella: String,
    val dia: String,
    val totalMs: Long,
    val marcas: String,
    val seudonimo: String,
    val color: Int,
    val firmaOk: Boolean,
    val recibidoEn: Long,
)

/**
 * Par de claves propio para la copia de seguridad: la tabla está SIEMPRE vacía en la base viva (la clave privada vive
 * cifrada con el Keystore) y solo se rellena en la copia exportada, que se lleva el PKCS8 en claro (`b64u`) para
 * poder restaurarlo en otro móvil. Al importar se vuelca al Keystore y se borra de la base. Ver `IdentidadEnCopia`.
 */
@Entity(tableName = "identidad_respaldo")
data class IdentidadRespaldoEntity(
    @PrimaryKey val id: Int,
    val clavePublica: String,
    val clavePrivada: String,
    val seudonimo: String,
    val color: Int,
)
