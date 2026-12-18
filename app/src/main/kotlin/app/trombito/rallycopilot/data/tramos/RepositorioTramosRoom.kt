package app.trombito.rallycopilot.data.tramos

import app.trombito.rallycopilot.data.db.FilaResumenTramo
import app.trombito.rallycopilot.data.db.PasadaEntity
import app.trombito.rallycopilot.data.db.PasadaSeccionEntity
import app.trombito.rallycopilot.data.db.SubtramoEntity
import app.trombito.rallycopilot.data.db.SubtramosDao
import app.trombito.rallycopilot.data.db.TIPO_VIA
import app.trombito.rallycopilot.data.db.TIPO_VIAJE
import app.trombito.rallycopilot.data.db.TramosDao
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.datos.PrecargaDetalle
import app.trombito.rallycopilot.domain.tramos.DatosVia
import app.trombito.rallycopilot.domain.tramos.EstadisticasPerfil
import app.trombito.rallycopilot.domain.tramos.FiltroTramos
import app.trombito.rallycopilot.domain.tramos.NombreAutomatico
import app.trombito.rallycopilot.domain.tramos.OrigenPasada
import app.trombito.rallycopilot.domain.tramos.PasadaDeSeccion
import app.trombito.rallycopilot.domain.tramos.PasadaDeSector
import app.trombito.rallycopilot.domain.tramos.PasadaDetallada
import app.trombito.rallycopilot.domain.tramos.PuntoPasada
import app.trombito.rallycopilot.domain.tramos.RepositorioTramos
import app.trombito.rallycopilot.domain.tramos.ResumenTramo
import app.trombito.rallycopilot.domain.tramos.SubtramoGuardado
import app.trombito.rallycopilot.domain.tramos.TipoTramo
import app.trombito.rallycopilot.domain.tramos.TramoCronometrable
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.tramos.SubtramoHecho
import app.trombito.rallycopilot.motor.tramos.Tramo
import app.trombito.rallycopilot.motor.vias.SentidoVia
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Tramos y pasadas en Room. Una fila ilegible (datos dañados) se ignora en las lecturas. */
@Suppress("TooManyFunctions") // implementa el contrato completo del almacén de tramos
class RepositorioTramosRoom
    @Inject
    constructor(
        private val dao: TramosDao,
        private val subtramos: SubtramosDao,
        @DispatcherIo private val dispatcher: CoroutineDispatcher,
        /** Se avisa al crear un tramo para bajar el satélite de detalle de su corredor. */
        private val precarga: PrecargaDetalle = PrecargaDetalle.Ninguna,
    ) : RepositorioTramos {
        override fun observarResumenes(filtro: FiltroTramos): Flow<List<ResumenTramo>> =
            dao.observarFilasResumen().map { filas ->
                filas
                    .filter {
                        when (filtro) {
                            FiltroTramos.TODOS -> true
                            FiltroTramos.REPETIDOS -> it.pasadas >= PASADAS_PARA_REPETIDO
                            FiltroTramos.FAVORITOS -> it.favorito
                            FiltroTramos.VIAJES -> it.tipo != TIPO_VIA
                        }
                    }.map { it.aResumen(idealDe(it)) }
            }

        override fun observarPerfil(): Flow<EstadisticasPerfil> =
            combine(dao.observarTotalesRecorridos(), dao.observarContadores()) { recorridos, contadores ->
                EstadisticasPerfil(
                    recorridos = recorridos.recorridos,
                    distanciaTotalM = recorridos.distanciaM,
                    primerRecorridoMs = recorridos.primeroMs,
                    ultimoRecorridoMs = recorridos.ultimoMs,
                    tramos = contadores.tramos,
                    pasadas = contadores.pasadas,
                )
            }

        override fun observarMejorPasada(tramoId: String): Flow<Pasada?> =
            dao.observarMejorPasada(tramoId).map { fila -> fila?.let { leer(it) } }

        /**
         * Los tramos que se cronometran y se pintan en vivo: solo los de vía (`VIA`). Los tramos-viaje (`VIAJE`) son
         * solo historial desde la H34 y no salen aquí (Mis tramos > Viajes los sigue mostrando, por
         * [observarResumenes]).
         */
        override suspend fun cronometrables(): List<TramoCronometrable> =
            withContext(dispatcher) {
                val mejores = dao.mejoresPasadas().associateBy { it.tramoId }
                dao.tramosPorTipo(TIPO_VIA).mapNotNull { fila ->
                    fila.aTramo()?.let { t ->
                        TramoCronometrable(t, mejores[fila.id]?.aPasada(t.cortesExactosM()), fila.aTipo())
                    }
                }
            }

        override suspend fun mejorPasada(tramoId: String): Pasada? =
            withContext(dispatcher) { dao.mejorPasada(tramoId)?.let { leer(it) } }

        override suspend fun viajes(): List<Tramo> =
            withContext(dispatcher) { dao.tramosPorTipo(TIPO_VIAJE).mapNotNull { it.aTramo() } }

        override suspend fun pasadasDeSector(tramoId: String): List<PasadaDeSector> =
            withContext(dispatcher) {
                dao.pasadasSector(tramoId).mapNotNull { fila ->
                    try {
                        val marcas = CodecTramos.decodificarMarcas(fila.marcas)
                        PasadaDeSector(fila.desdeM, fila.hastaM, Pasada(fila.tramoId, marcas, fila.totalMs))
                    } catch (_: IllegalArgumentException) {
                        null
                    }
                }
            }

        override suspend fun pasadasDeSeccion(): Map<String, List<PasadaDeSeccion>> =
            withContext(dispatcher) {
                dao
                    .pasadasSeccion()
                    .mapNotNull { fila ->
                        try {
                            val marcas =
                                CodecTramos.decodificarMarcas(fila.marcas, listOf(Tramo.metaDe(fila.longitudM)))
                            PasadaDeSeccion(fila.clave, fila.longitudM, Pasada(fila.clave, marcas, fila.totalMs))
                        } catch (_: IllegalArgumentException) {
                            null
                        }
                    }.groupBy { it.clave }
            }

        override suspend fun guardarPasadaDeSeccion(
            seccion: PasadaDeSeccion,
            inicioMs: Long,
        ) {
            val pasada = seccion.pasada
            val obligatorias = listOf(0.0, Tramo.metaDe(seccion.longitudM))
            withContext(dispatcher) {
                dao.anadirPasadaSeccion(
                    PasadaSeccionEntity(
                        clave = seccion.clave,
                        longitudM = seccion.longitudM,
                        inicio = inicioMs,
                        totalMs = pasada.totalMs,
                        marcas = CodecTramos.codificarMarcas(CodecTramos.compactar(pasada.tiempos, obligatorias)),
                    ),
                )
            }
        }

        override suspend fun pasadasParaSubtramos(): Map<String, List<Pasada>> =
            withContext(dispatcher) {
                dao
                    .todasLasMarcasDePasadas()
                    .mapNotNull { fila ->
                        try {
                            Pasada(fila.tramoId, CodecTramos.decodificarMarcas(fila.marcas), fila.totalMs)
                        } catch (_: IllegalArgumentException) {
                            null
                        }
                    }.groupBy { it.tramoId }
            }

        override suspend fun guardarSubtramo(
            recorridoId: Long?,
            hecho: SubtramoHecho,
            inicioEpochMs: Long,
        ) {
            withContext(dispatcher) {
                subtramos.insertar(
                    SubtramoEntity(
                        recorridoId = recorridoId,
                        tramoRefId = hecho.tramoRefId,
                        desdeM = hecho.desdeM,
                        hastaM = hecho.hastaM,
                        longitudM = hecho.longitudM,
                        inicio = inicioEpochMs,
                        tiempoMs = hecho.tiempoMs,
                        mejorMs = hecho.mejorMs,
                        latDesde = hecho.desde.lat,
                        lonDesde = hecho.desde.lon,
                        latHasta = hecho.hasta.lat,
                        lonHasta = hecho.hasta.lon,
                    ),
                )
            }
        }

        override fun observarSubtramosDeRecorrido(recorridoId: Long): Flow<List<SubtramoGuardado>> =
            subtramos.observarDeRecorrido(recorridoId).map { filas -> filas.map { it.aGuardado() } }

        override fun observarSubtramosDeTramo(tramoId: String): Flow<List<SubtramoGuardado>> =
            subtramos.observarDeTramo(tramoId).map { filas -> filas.map { it.aGuardado() } }

        private fun SubtramoEntity.aGuardado() =
            SubtramoGuardado(tramoRefId, desdeM, hastaM, longitudM, inicio, tiempoMs, mejorMs)

        override suspend fun tramo(tramoId: String): Tramo? = withContext(dispatcher) { dao.tramo(tramoId)?.aTramo() }

        override suspend fun pasadasDetalladas(tramoId: String): List<PasadaDetallada> =
            withContext(dispatcher) {
                val tramo = dao.tramo(tramoId)?.aTramo() ?: return@withContext emptyList()
                val filas = dao.pasadas(tramoId)
                val mejorId = filas.minWithOrNull(compareBy({ it.totalMs }, { it.id }))?.id
                filas.mapNotNull { fila ->
                    fila.aPasada(tramo.cortesExactosM())?.let { pasada ->
                        PasadaDetallada(
                            fila.id,
                            fila.inicio,
                            pasada,
                            puntosDe(fila),
                            fila.id == mejorId,
                            fila.recorridoId,
                        )
                    }
                }
            }

        override suspend fun mejorPasadaDetallada(tramoId: String): PasadaDetallada? =
            pasadasDetalladas(tramoId).firstOrNull { it.esMejor }

        override suspend fun crear(
            tramo: Tramo,
            nombre: String?,
            nombreAutomatico: String?,
            creadoEnMs: Long,
            primera: Pasada,
            origen: OrigenPasada,
        ) {
            require(primera.tramoId == tramo.id) { "La pasada es de otro tramo" }
            withContext(dispatcher) {
                dao.crear(
                    tramo.aEntidad(nombre?.takeIf { it.isNotBlank() }, creadoEnMs, nombreAutomatico),
                    primera.aEntidad(origen, tramo.cortesExactosM()),
                )
            }
            precarga.precargarTramos()
        }

        override suspend fun crearSinPasadas(
            tramo: Tramo,
            nombre: String?,
            nombreAutomatico: String?,
            creadoEnMs: Long,
        ) {
            withContext(dispatcher) {
                dao.insertarTramo(
                    tramo
                        .aEntidad(
                            nombre?.takeIf { it.isNotBlank() },
                            creadoEnMs,
                            nombreAutomatico,
                        ).copy(ultimoUso = creadoEnMs),
                )
            }
            precarga.precargarTramos()
        }

        override suspend fun guardarPasada(
            pasada: Pasada,
            origen: OrigenPasada,
        ): Long =
            withContext(dispatcher) {
                val tramo = checkNotNull(dao.tramo(pasada.tramoId)?.aTramo()) { "El tramo de la pasada no existe" }
                dao.anadirPasada(pasada.aEntidad(origen, tramo.cortesExactosM()))
            }

        override suspend fun renombrar(
            tramoId: String,
            nombre: String?,
        ) {
            val limpio = nombre?.trim()?.takeIf { it.isNotEmpty() }
            withContext(dispatcher) { check(dao.renombrar(tramoId, limpio) > 0) { "El tramo no existe" } }
        }

        override suspend fun marcarFavorito(
            tramoId: String,
            favorito: Boolean,
        ) {
            withContext(dispatcher) { check(dao.marcarFavorito(tramoId, favorito) > 0) { "El tramo no existe" } }
        }

        override suspend fun guardarCortes(
            tramoId: String,
            sectores: List<Double>,
            microsectores: List<Double>,
        ) {
            val actual = checkNotNull(tramo(tramoId)) { "El tramo no existe" }
            // `copy` valida los cortes (dentro de la meta y crecientes): uno inválido no llega a la base.
            val nuevo = actual.copy(sectores = sectores, microsectores = microsectores)
            withContext(dispatcher) {
                dao.guardarCortes(
                    tramoId,
                    CodecTramos.codificarCortes(nuevo.sectores),
                    CodecTramos.codificarCortes(nuevo.microsectores),
                )
            }
        }

        override suspend fun borrar(tramoId: String) {
            withContext(dispatcher) { dao.borrarTramo(tramoId) }
        }

        private suspend fun leer(fila: PasadaEntity): Pasada? =
            dao.tramo(fila.tramoId)?.aTramo()?.let { fila.aPasada(it.cortesExactosM()) }

        /**
         * Los puntos del recorrido que caen en el intervalo de la pasada; vacío si no se guardó de dónde salió. Las
         * pasadas en vivo de antes de la 2.2 guardaron ese intervalo en el reloj de las fijaciones (no en el epoch
         * de los puntos) y no encuentran nada: se vuelve a buscar por su salida epoch (`inicio`) y su duración.
         */
        private suspend fun puntosDe(fila: PasadaEntity): List<PuntoPasada> {
            val recorrido = fila.recorridoId
            val desde = fila.puntosDesdeMs
            val hasta = fila.puntosHastaMs
            if (recorrido == null || desde == null || hasta == null) return emptyList()
            val filas =
                dao.puntosEntre(recorrido, desde, hasta).ifEmpty {
                    dao.puntosEntre(recorrido, fila.inicio, fila.inicio + fila.totalMs)
                }
            return filas.map { PuntoPasada(it.lat, it.lon, it.tiempoMs, it.velocidadMs) }
        }

        /**
         * El tiempo ideal de un tramo de vía que ha crecido y aún no tiene pasada completa (suma del mejor tiempo de
         * cada sector); null en cualquier otro caso o si los sectores no cubren el tramo.
         */
        private suspend fun idealDe(fila: FilaResumenTramo): Long? {
            if (fila.tipo != TIPO_VIA || fila.pasadas > 0 || fila.pasadasSector == 0) return null
            val tramo = withContext(dispatcher) { dao.tramo(fila.id)?.aTramo() }
            return tramo?.let { ReferenciaIdealSectores.de(it, pasadasDeSector(fila.id))?.totalMs }
        }

        private fun FilaResumenTramo.aResumen(idealMs: Long?): ResumenTramo {
            val propio = nombre?.takeIf { it.isNotBlank() }
            val automatico = nombreAutomatico?.takeIf { it.isNotBlank() }
            return ResumenTramo(
                id = id,
                nombre = propio ?: automatico?.let(NombreAutomatico::titulo)?.ifEmpty { null } ?: NOMBRE_POR_DEFECTO,
                nombrePropio = propio,
                longitudM = longitudM,
                pasadas = pasadas,
                mejorTotalMs = mejorMs,
                ultimoUsoMs = ultimoUso,
                favorito = favorito,
                subtitulo = automatico?.let(NombreAutomatico::subtitulo),
                tipo = if (tipo == TIPO_VIA) TipoTramo.VIA else TipoTramo.VIAJE,
                via = aDatosVia(),
                mediaMs = mediaMs,
                carretera = carreteraDe(automatico),
                pasadasSector = pasadasSector,
                idealMs = idealMs,
            )
        }

        /** La carretera tal como la escribió el nombre automático de un tramo `VIA` («Ma-15 · km 20,1→32,4 · …»). */
        private fun FilaResumenTramo.carreteraDe(automatico: String?): String? =
            if (tipo == TIPO_VIA) {
                automatico
                    ?.let(NombreAutomatico::titulo)
                    ?.substringBefore(SEPARADOR_NOMBRE_VIA)
                    ?.trim()
                    ?.ifEmpty { null }
            } else {
                null
            }

        /** La posición en su carretera de un tramo `VIA` (null en un viaje o si le falta la carretera). */
        private fun FilaResumenTramo.aDatosVia(): DatosVia? {
            if (tipo != TIPO_VIA || viaRef == null) return null
            val sentidoVia = SentidoVia.entries.firstOrNull { it.name == sentido } ?: SentidoVia.DESCONOCIDO
            return DatosVia(viaRef, pkDesde, pkHasta, sentidoVia, destino, recorridoOrigenId)
        }

        private companion object {
            const val PASADAS_PARA_REPETIDO = 2
            const val NOMBRE_POR_DEFECTO = "Tramo sin nombre"
            const val SEPARADOR_NOMBRE_VIA = " · "
        }
    }
