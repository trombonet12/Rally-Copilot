package app.trombito.rallycopilot.data.comunidad

import app.trombito.rallycopilot.data.copia.DatosIdentidadCopia
import app.trombito.rallycopilot.data.copia.IdentidadCopiable
import app.trombito.rallycopilot.motor.comunidad.Base64Url
import app.trombito.rallycopilot.motor.comunidad.FirmanteSoftware
import app.trombito.rallycopilot.motor.comunidad.Identidad
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import javax.inject.Inject
import javax.inject.Singleton

/**
 * La identidad de este móvil en los grupos: par ECDSA P-256 (en el [AlmacenIdentidad], clave privada cifrada con el
 * Keystore) más el seudónimo y color elegidos ([AjustesComunidad]). Es también el [IdentidadCopiable] de la copia de
 * seguridad. Llamadas bloqueantes (Keystore y disco): hacerlas fuera del hilo principal.
 */
@Singleton
class GestorIdentidad
    @Inject
    constructor(
        private val almacen: AlmacenIdentidad,
        private val ajustes: AjustesComunidad,
    ) : IdentidadCopiable {
        @Volatile private var cache: FirmanteSoftware? = null

        /** El par guardado, o null si no hay identidad (o se perdió la clave del Keystore). */
        @Synchronized
        fun firmante(): FirmanteSoftware? = cache ?: almacen.leer().also { cache = it }

        /** El par guardado o uno nuevo. */
        @Synchronized
        fun asegurar(): FirmanteSoftware = firmante() ?: FirmanteSoftware.generar().also(::guardar)

        private fun guardar(firmante: FirmanteSoftware) {
            almacen.guardar(firmante)
            cache = firmante
        }

        /** Identidad pública (clave, seudónimo, color); null sin par. Sin ajustes, «Piloto» y el color del autor. */
        fun identidad(): Identidad? {
            val firmante = firmante() ?: return null
            val spki = firmante.clavePublicaSpki()
            val color = ajustes.color?.takeIf(PaletaMiembros::contiene)
            return Identidad.crear(spki, ajustes.seudonimo.orEmpty(), color)
        }

        /** Guarda seudónimo (saneado) y color (de la paleta; otro da el color del autor) y devuelve la identidad. */
        @Synchronized
        fun cambiar(
            seudonimo: String,
            color: Int,
        ): Identidad {
            val firmante = asegurar()
            val spki = firmante.clavePublicaSpki()
            val elegido = color.takeIf(PaletaMiembros::contiene) ?: PaletaMiembros.colorDe(Identidad.autorDe(spki))
            val nombre = Identidad.sanearSeudonimo(seudonimo)
            ajustes.seudonimo = nombre
            ajustes.color = elegido
            return Identidad.crear(spki, nombre, elegido)
        }

        override fun paraCopia(): DatosIdentidadCopia? {
            val firmante = firmante()
            val identidad = identidad()
            return if (firmante == null || identidad == null) {
                null
            } else {
                DatosIdentidadCopia(
                    clavePublica = identidad.clave,
                    clavePrivada = Base64Url.codificar(firmante.clavePrivadaPkcs8()),
                    seudonimo = identidad.seudonimo,
                    color = identidad.color,
                )
            }
        }

        /**
         * Sustituye la identidad de este móvil por la de la copia y da por aceptadas las normas.
         * @throws IllegalArgumentException si las claves de la copia no son válidas (no se toca nada).
         */
        @Synchronized
        override fun restaurar(datos: DatosIdentidadCopia) {
            val spki = requireNotNull(Base64Url.decodificarONulo(datos.clavePublica)) { "Clave pública no válida" }
            val pkcs8 = requireNotNull(Base64Url.decodificarONulo(datos.clavePrivada)) { "Clave privada no válida" }
            guardar(FirmanteSoftware.deClaves(spki, pkcs8))
            ajustes.seudonimo = Identidad.sanearSeudonimo(datos.seudonimo)
            ajustes.color = datos.color.takeIf(PaletaMiembros::contiene)
            ajustes.normasAceptadas = true
        }
    }
