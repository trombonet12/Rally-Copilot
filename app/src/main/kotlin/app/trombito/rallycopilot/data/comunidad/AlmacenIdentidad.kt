package app.trombito.rallycopilot.data.comunidad

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import app.trombito.rallycopilot.motor.comunidad.FirmanteSoftware
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject

/** Cifrado de bytes con una clave que no sale del dispositivo. */
interface CifradorLocal {
    /** `iv ‖ AES-256-GCM(plano)`. */
    fun cifrar(plano: ByteArray): ByteArray

    /** @throws GeneralSecurityException si la clave ya no existe o el contenido está alterado. */
    fun descifrar(cifrado: ByteArray): ByteArray
}

/**
 * [CifradorLocal] con una clave AES-256 del Android Keystore (no exportable, sin Google Play Services). El IV lo
 * genera el Keystore en cada cifrado.
 */
class CifradorKeystore(
    private val alias: String = ALIAS,
) : CifradorLocal {
    private fun clave(): SecretKey {
        val almacen = KeyStore.getInstance(PROVEEDOR).apply { load(null) }
        (almacen.getKey(alias, null) as? SecretKey)?.let { return it }
        val generador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVEEDOR)
        generador.init(
            KeyGenParameterSpec
                .Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(TAMANO_CLAVE_BITS)
                .build(),
        )
        return generador.generateKey()
    }

    override fun cifrar(plano: ByteArray): ByteArray {
        val cifrador = Cipher.getInstance(TRANSFORMACION).apply { init(Cipher.ENCRYPT_MODE, clave()) }
        return cifrador.iv + cifrador.doFinal(plano)
    }

    override fun descifrar(cifrado: ByteArray): ByteArray {
        if (cifrado.size <= LARGO_IV) throw GeneralSecurityException("Contenido demasiado corto")
        val cifrador =
            Cipher.getInstance(TRANSFORMACION).apply {
                init(Cipher.DECRYPT_MODE, clave(), GCMParameterSpec(LARGO_ETIQUETA_BITS, cifrado, 0, LARGO_IV))
            }
        return cifrador.doFinal(cifrado, LARGO_IV, cifrado.size - LARGO_IV)
    }

    private companion object {
        const val PROVEEDOR = "AndroidKeyStore"
        const val ALIAS = "rallycopilot_comunidad_v1"
        const val TRANSFORMACION = "AES/GCM/NoPadding"
        const val TAMANO_CLAVE_BITS = 256
        const val LARGO_IV = 12
        const val LARGO_ETIQUETA_BITS = 128
    }
}

/** Dónde vive el par de claves del móvil (la clave privada, siempre cifrada). */
interface AlmacenIdentidad {
    /** El par guardado, o null si no hay ninguno o ya no se puede descifrar (clave del Keystore perdida). */
    fun leer(): FirmanteSoftware?

    fun guardar(firmante: FirmanteSoftware)

    fun borrar()
}

/**
 * [AlmacenIdentidad] en un archivo del almacenamiento privado de la app: `[largo de la pública: 2 B] ‖ SPKI ‖ PKCS8`
 * cifrado con el [cifrador]. Con `allowBackup=false` el archivo no sale del móvil; la copia de seguridad lleva el par
 * por otra vía (`IdentidadEnCopia`). Se escribe a un temporal y se renombra: nunca queda a medias.
 */
class AlmacenIdentidadArchivo(
    private val archivo: File,
    private val cifrador: CifradorLocal,
) : AlmacenIdentidad {
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
        cifrador: CifradorLocal,
    ) : this(File(File(contexto.filesDir, "comunidad"), "identidad.bin"), cifrador)

    override fun leer(): FirmanteSoftware? {
        if (!archivo.isFile) return null
        return try {
            val plano = cifrador.descifrar(archivo.readBytes())
            val buffer = ByteBuffer.wrap(plano)
            val spki = ByteArray(buffer.short.toInt() and MASCARA_LARGO).also { buffer.get(it) }
            val pkcs8 = ByteArray(buffer.remaining()).also { buffer.get(it) }
            FirmanteSoftware.deClaves(spki, pkcs8)
        } catch (e: GeneralSecurityException) {
            perdida(e)
        } catch (e: IOException) {
            perdida(e)
        } catch (e: IllegalArgumentException) {
            perdida(e)
        } catch (e: BufferUnderflowException) {
            perdida(e)
        }
    }

    private fun perdida(causa: Exception): FirmanteSoftware? {
        Log.w(ETIQUETA, "Identidad de comunidad ilegible (${causa.javaClass.simpleName}): hay que crear otra")
        return null
    }

    override fun guardar(firmante: FirmanteSoftware) {
        val spki = firmante.clavePublicaSpki()
        val plano = ByteBuffer.allocate(Short.SIZE_BYTES + spki.size + firmante.clavePrivadaPkcs8().size)
        plano.putShort(spki.size.toShort()).put(spki).put(firmante.clavePrivadaPkcs8())
        archivo.parentFile?.mkdirs()
        val temporal = File(archivo.path + ".tmp")
        temporal.writeBytes(cifrador.cifrar(plano.array()))
        Files.move(temporal.toPath(), archivo.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    override fun borrar() {
        archivo.delete()
    }

    private companion object {
        const val ETIQUETA = "AlmacenIdentidad"
        const val MASCARA_LARGO = 0xFFFF
    }
}
