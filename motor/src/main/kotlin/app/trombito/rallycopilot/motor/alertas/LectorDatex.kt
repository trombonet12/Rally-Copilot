package app.trombito.rallycopilot.motor.alertas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.LocalizadorPk
import java.io.CharConversionException
import java.io.IOException

/**
 * Lee en streaming el XML DATEX II de incidencias del NAP y devuelve las de la zona pedida (Mallorca por defecto).
 * Entiende los dos dialectos que publica el NAP: el v3.7 de la DGT (`locationReference`, `kilometerPoint`,
 * `municipality`...) y el v1.0 del SCT y de Trafikoa (`groupOfLocations`, `referencePoint`, `roadNumber`, nombres
 * TPEG de población...). Recibe un [LectorXml] sobre el flujo ya descomprimido; no toca disco ni red y no carga el
 * documento entero en memoria (≈ 6 MB sin comprimir). Los registros sin coordenadas (solo carretera y PK, típico del
 * dialecto v1) se sitúan con el [LocalizadorPk] si se da (ejes y hitos de la región); si no se pueden situar, la
 * situación se descarta y queda en [ResultadoDatex.Ok.sinUbicar] con el motivo.
 *
 * - Una [Incidencia] por `situation`; sus registros se fusionan: el tipo es el más grave, los puntos son la unión
 *   (desde, puntuales, hasta), la gravedad la mayor y el fin solo existe si todos los registros lo traen.
 * - Se quedan las situaciones con algún punto en [zona] (por defecto [MALLORCA]; en la app, la caja de la región
 *   activa); se descartan las de prueba (`informationStatus = test`),
 *   los registros `suspended` y los puntos con coordenadas ilegibles.
 * - Los elementos desconocidos se ignoran. Los datos malos nunca lanzan: devuelve [ResultadoDatex.Error] y quien llama
 *   conserva la caché anterior. Los adaptadores de [LectorXml] no resuelven entidades externas. Rechaza (como XML mal
 *   formado) los elementos con más de [TOPE_TEXTO] caracteres de texto y los documentos con más de
 *   [TOPE_PROFUNDIDAD] niveles.
 */
object LectorDatex {
    /** Recuadro de Mallorca (lon 2,30–3,50; lat 39,26–39,97): deja fuera Menorca, Ibiza y Cabrera. */
    val MALLORCA = CajaGeo(latMin = 39.26, lonMin = 2.30, latMax = 39.97, lonMax = 3.50)

    /** Máximo de caracteres de texto acumulado en un elemento; más allá el documento se rechaza. */
    const val TOPE_TEXTO = 64 * 1024

    /** Máximo de elementos anidados; más allá el documento se rechaza. */
    const val TOPE_PROFUNDIDAD = 64

    /** Lee el documento que entrega [xml] y lo cierra. Los fallos de lectura salen como [ResultadoDatex.Error]. */
    fun leer(
        xml: LectorXml,
        zona: CajaGeo = MALLORCA,
        localizador: LocalizadorPk? = null,
    ): ResultadoDatex = leer(xml, localizador, zona::contiene)

    /** Como [leer] pero con varias zonas: se queda lo que caiga en cualquiera de ellas. */
    fun leer(
        xml: LectorXml,
        zonas: List<CajaGeo>,
        localizador: LocalizadorPk? = null,
    ): ResultadoDatex = leer(xml, localizador) { punto -> zonas.any { it.contiene(punto) } }

    private fun leer(
        xml: LectorXml,
        localizador: LocalizadorPk?,
        zona: (PuntoGeo) -> Boolean,
    ): ResultadoDatex =
        try {
            xml.use { Lectura(it, zona, UbicadorSinCoordenadas(localizador)).ejecutar() }
        } catch (e: XmlMalFormadoException) {
            ResultadoDatex.Error(MotivoErrorDatex.XML_MAL_FORMADO, e.message)
        } catch (e: CharConversionException) {
            // Una codificación rota es XML malo, no un fallo del flujo.
            ResultadoDatex.Error(MotivoErrorDatex.XML_MAL_FORMADO, e.message)
        } catch (e: IOException) {
            ResultadoDatex.Error(MotivoErrorDatex.ENTRADA_ILEGIBLE, e.message)
        }

    /** Máquina de estados sobre los eventos del lector; cada hoja se procesa al cerrar su elemento. */
    private class Lectura(
        private val xml: LectorXml,
        private val zona: (PuntoGeo) -> Boolean,
        private val ubicador: UbicadorSinCoordenadas,
    ) {
        private val incidencias = ArrayList<Incidencia>()
        private val sinUbicar = ArrayList<SituacionSinUbicar>()
        private var leidas = 0
        private var esDatex = false
        private var situacion: SituacionDatex? = null
        private var registro: RegistroDatex? = null
        private var enLocalizacion = false
        private var rol: String? = null
        private var enComentario = false
        private var enDescriptor = false
        private var enCausa = false
        private var valorDescriptor: String? = null
        private var idiomaValor: String? = null
        private var lat: Double? = null
        private var lon: Double? = null
        private val texto = StringBuilder()
        private var profundidad = 0

        fun ejecutar(): ResultadoDatex {
            while (true) {
                when (xml.siguiente()) {
                    EventoXml.INICIO -> {
                        if (++profundidad > TOPE_PROFUNDIDAD) throw XmlMalFormadoException("Demasiado anidado")
                        abrir(xml.nombre)
                    }

                    EventoXml.TEXTO -> {
                        texto.append(xml.texto)
                        if (texto.length > TOPE_TEXTO) throw XmlMalFormadoException("Texto demasiado largo")
                    }

                    EventoXml.FIN -> {
                        profundidad--
                        cerrar(xml.nombre, texto.toString().trim())
                        // El texto es de la hoja que se cierra: no debe pegarse al del padre ni crecer sin fin.
                        texto.setLength(0)
                    }

                    EventoXml.FIN_DOCUMENTO -> {
                        break
                    }

                    EventoXml.OTRO -> {
                        Unit
                    }
                }
            }
            return if (esDatex) {
                ResultadoDatex.Ok(incidencias, leidas, sinUbicar)
            } else {
                ResultadoDatex.Error(MotivoErrorDatex.NO_ES_DATEX, "No hay publicationTime ni situation")
            }
        }

        private fun abrir(nombre: String) {
            texto.setLength(0)
            when (nombre) {
                "situation" -> {
                    esDatex = true
                    leidas++
                    situacion = SituacionDatex(xml.atributo("id"), zona, ubicador, sinUbicar)
                }

                "situationRecord" -> {
                    val tipo = xml.atributo("type")?.substringAfter(':')
                    if (situacion != null) registro = RegistroDatex(tipo)
                }

                "locationReference", "groupOfLocations" -> {
                    enLocalizacion = true
                }

                "from", "to", "point" -> {
                    if (enLocalizacion) rol = nombre
                }

                "pointCoordinates" -> {
                    lat = null
                    lon = null
                }

                "generalPublicComment" -> {
                    enComentario = true
                }

                "descriptor" -> {
                    enDescriptor = true
                    valorDescriptor = null
                }

                "causeDescription" -> {
                    enCausa = true
                }

                "value" -> {
                    idiomaValor = xml.atributo("lang")
                }
            }
        }

        private fun cerrar(
            nombre: String,
            valor: String,
        ) {
            when (nombre) {
                "publicationTime" -> esDatex = true
                "latitude" -> lat = valor.toDoubleOrNull()
                "longitude" -> lon = valor.toDoubleOrNull()
                "pointCoordinates" -> registro?.punto(rol, lat, lon)
                "from", "to", "point" -> rol = null
                "locationReference", "groupOfLocations" -> enLocalizacion = false
                "situationRecord" -> cerrarRegistro()
                "situation" -> cerrarSituacion()
                else -> cerrarDatoSituacion(nombre, valor)
            }
        }

        /** Estado, gravedad, comentarios y el resto de hojas de la situación o del registro. */
        private fun cerrarDatoSituacion(
            nombre: String,
            valor: String,
        ) {
            when (nombre) {
                "informationStatus" -> situacion?.prueba = valor == "test"
                "overallSeverity" -> if (registro == null) situacion?.gravedad = valor
                "generalPublicComment" -> enComentario = false
                "causeDescription" -> enCausa = false
                "descriptor" -> enDescriptor = false
                "tpegDescriptorType" -> alTipoDeNombre(valor)
                "value" -> alValor(valor)
                "comment" -> if (enComentario) registro?.comentario(idiomaValor, valor)
                else -> registro?.hoja(nombre, valor)
            }
        }

        /** Un `value`: comentario público, nombre TPEG (se espera a su tipo) o texto de la causa (dialecto v1). */
        private fun alValor(valor: String) {
            when {
                enComentario -> registro?.comentario(idiomaValor, valor)
                enDescriptor -> valorDescriptor = valor
                enCausa -> if (registro?.xsiTipo != "AbnormalTraffic") registro?.comentario(idiomaValor, aFrase(valor))
            }
        }

        /** Un nombre TPEG `townName` es el municipio; el resto (carretera, provincia) ya viene por otro lado. */
        private fun alTipoDeNombre(tipo: String) {
            val nombre = valorDescriptor
            valorDescriptor = null
            if (tipo == "townName" && nombre != null) registro?.hoja("municipality", aNombrePropio(nombre))
        }

        private fun cerrarRegistro() {
            registro?.let { situacion?.registros?.add(it) }
            registro = null
        }

        private fun cerrarSituacion() {
            situacion?.aIncidencia()?.let(incidencias::add)
            situacion = null
        }
    }

    /** Una `situation` en construcción. */
    private class SituacionDatex(
        val id: String?,
        private val zona: (PuntoGeo) -> Boolean,
        private val ubicador: UbicadorSinCoordenadas,
        private val sinUbicar: MutableList<SituacionSinUbicar>,
    ) {
        var prueba = false
        var gravedad: String? = null
        val registros = ArrayList<RegistroDatex>()

        /**
         * Los puntos del feed o, si ningún registro trae coordenadas, los situados por carretera y PK (todos los de la
         * situación; si un solo PK falla se descarta entera y queda en [sinUbicar]). Si algunos registros traen
         * coordenadas y otros solo PK, valen las coordenadas y los demás se ignoran.
         */
        private fun puntosDe(
            id: String,
            vigentes: List<RegistroDatex>,
        ): List<PuntoGeo>? {
            val propios = vigentes.flatMap { it.puntos }.distinct()
            if (propios.isNotEmpty()) return propios
            return when (val r = ubicador.ubicar(vigentes)) {
                is UbicadorSinCoordenadas.Resultado.Situados -> {
                    r.puntos
                }

                is UbicadorSinCoordenadas.Resultado.Fallo -> {
                    sinUbicar.add(SituacionSinUbicar(id, r.carretera, r.pkKm, r.motivo))
                    null
                }
            }
        }

        /** Sin otro matiz, un límite temporal de velocidad es el matiz de la incidencia. */
        private fun matizDelLimite(limiteKmh: Int?): MatizIncidencia? =
            if (limiteKmh != null) MatizIncidencia.LIMITE_TEMPORAL else null

        /** `null` si no sirve: de prueba, sin registros vigentes, sin id, sin puntos o sin ninguno en la zona. */
        fun aIncidencia(): Incidencia? {
            val vigentes = registros.filter { it.vigente }
            val puntos = if (id == null || prueba || vigentes.isEmpty()) null else puntosDe(id, vigentes)
            if (id == null || puntos == null || !puntos.any(zona)) return null
            val tipos = vigentes.map(ClasificadorDatex::tipo)
            val tipo = ClasificadorDatex.masGrave(tipos)
            val principal = vigentes[tipos.indexOf(tipo)]
            val inicios = vigentes.mapNotNull { ClasificadorDatex.instante(it.hojas["overallStartTime"]) }
            val fines = vigentes.map { ClasificadorDatex.instante(it.hojas["overallEndTime"]) }
            val gravedades =
                (vigentes.map { it.hojas["severity"] } + gravedad).mapNotNull(ClasificadorDatex::gravedad) +
                    vigentes.mapNotNull { ClasificadorDatex.gravedadDelImpacto(it.hojas["impactOnTraffic"]) }
            val extra = DetallesDatex.de(vigentes)
            return Incidencia(
                id = id,
                tipo = tipo,
                puntos = puntos,
                carretera = vigentes.firstNotNullOfOrNull { ClasificadorDatex.carretera(it.hojas) },
                descripcion = ClasificadorDatex.descripcion(principal, tipo),
                inicio = inicios.minOrNull(),
                fin = if (fines.all { it != null }) fines.filterNotNull().maxOrNull() else null,
                gravedad = gravedades.maxOrNull(),
                pkDesde = extra.pkDesde,
                pkHasta = extra.pkHasta,
                sentido = extra.sentido,
                municipio = extra.municipio,
                carrilesAfectados = extra.carrilesAfectados,
                limiteTemporalKmh = extra.limiteTemporalKmh,
                comentario = extra.comentario,
                subtipo = SubtiposDatex.subtipo(principal, tipo),
                matiz = SubtiposDatex.matiz(principal) ?: matizDelLimite(extra.limiteTemporalKmh),
            )
        }
    }
}
