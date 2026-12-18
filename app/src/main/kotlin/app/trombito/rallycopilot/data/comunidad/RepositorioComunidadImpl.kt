package app.trombito.rallycopilot.data.comunidad

import android.util.Log
import androidx.room.withTransaction
import app.trombito.rallycopilot.data.comunidad.nostr.SincroNostr
import app.trombito.rallycopilot.data.db.GrupoEntity
import app.trombito.rallycopilot.data.db.MensajeGrupoEntity
import app.trombito.rallycopilot.data.db.MiembroEntity
import app.trombito.rallycopilot.data.db.PasadaCeldaEntity
import app.trombito.rallycopilot.data.db.PasadaGrupoEntity
import app.trombito.rallycopilot.data.db.RallyDatabase
import app.trombito.rallycopilot.data.rejilla.DatosRejilla
import app.trombito.rallycopilot.data.rejilla.FuenteRejilla
import app.trombito.rallycopilot.data.tramos.CodecTramos
import app.trombito.rallycopilot.di.ApplicationScope
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.comunidad.ClasificacionCelda
import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.PuestoCelda
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.ResultadoSync
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.domain.comunidad.TrazaCelda
import app.trombito.rallycopilot.motor.comunidad.ClasificacionGrupo
import app.trombito.rallycopilot.motor.comunidad.ComunidadInvalida
import app.trombito.rallycopilot.motor.comunidad.Firmante
import app.trombito.rallycopilot.motor.comunidad.Identidad
import app.trombito.rallycopilot.motor.comunidad.Invitacion
import app.trombito.rallycopilot.motor.comunidad.MensajeGrupo
import app.trombito.rallycopilot.motor.comunidad.MensajeInvalido
import app.trombito.rallycopilot.motor.comunidad.MiembroFirmado
import app.trombito.rallycopilot.motor.comunidad.PaqueteGrupo
import app.trombito.rallycopilot.motor.comunidad.PaqueteInvalido
import app.trombito.rallycopilot.motor.comunidad.PasadaCompartida
import app.trombito.rallycopilot.motor.comunidad.PasadaFirmada
import app.trombito.rallycopilot.motor.rejilla.CeldaRejilla
import app.trombito.rallycopilot.motor.tramos.Pasada
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Los grupos de amigos en Room (contrato v1, `docs/investigacion/colaborativo.md`). Todo vive en el móvil: lo que
 * sale va cifrado con la clave del grupo y firmado con la identidad propia; lo que entra se descifra, se verifica y
 * se une sin duplicar (la deduplicación es por contenido: la misma pasada cifrada dos veces da textos distintos).
 * Nunca registra claves, invitaciones ni coordenadas.
 */
@Suppress("TooManyFunctions", "LongParameterList") // la interfaz de dominio entera y sus colaboradores inyectables
@Singleton
class RepositorioComunidadImpl internal constructor(
    private val base: RallyDatabase,
    private val rejilla: FuenteRejilla,
    private val identidades: GestorIdentidad,
    private val ajustes: AjustesComunidad,
    private val dispatcher: CoroutineDispatcher,
    private val ahora: () -> Long,
    private val zona: () -> ZoneId,
    /** Se avisa tras cambiar algo que conviene sincronizar fuera (grupo nuevo, identidad, récords); no bloquea. */
    private val alCambiar: () -> Unit = {},
    /** Los autores bloqueados en este móvil. */
    private val bloqueos: AlmacenBloqueados = AlmacenBloqueadosMemoria(),
) : RepositorioComunidad {
    @Inject
    constructor(
        base: RallyDatabase,
        rejilla: FuenteRejilla,
        identidades: GestorIdentidad,
        ajustes: AjustesComunidad,
        @DispatcherIo dispatcher: CoroutineDispatcher,
        @ApplicationScope ambito: CoroutineScope,
        sincro: Provider<SincroNostr>,
        bloqueos: AlmacenBloqueadosPreferencias,
    ) : this(
        base,
        rejilla,
        identidades,
        ajustes,
        dispatcher,
        System::currentTimeMillis,
        ZoneId::systemDefault,
        // Provider (no la instancia): SincroNostr depende de este repositorio y así se rompe el ciclo.
        { ambito.launch { sincro.get().sincronizar() } },
        bloqueos,
    )

    private val dao get() = base.comunidadDao()
    private val cerrojoPublicar = Mutex()
    private val cambiosEstado = MutableStateFlow(0)
    private val bloqueadosActuales by lazy { MutableStateFlow(bloqueos.autores) }

    @Volatile
    private var trazasEnCache: Pair<DatosRejilla, List<TrazaCelda>>? = null

    override val estado: Flow<EstadoComunidad> =
        cambiosEstado
            .map { EstadoComunidad(ajustes.normasAceptadas, identidades.identidad()?.comoMiembro()) }
            .flowOn(dispatcher)
            .distinctUntilChanged()

    override val grupos: Flow<List<Grupo>> by lazy {
        combine(dao.grupos(), dao.miembros()) { grupos, miembros ->
            grupos.mapNotNull { g -> g.comoGrupo(miembros.filter { it.grupoId == g.id }) }
        }.flowOn(dispatcher)
    }

    override suspend fun aceptarNormas(
        seudonimo: String,
        color: Int,
    ): Miembro =
        withContext(dispatcher) {
            val identidad = identidades.cambiar(seudonimo, color)
            ajustes.normasAceptadas = true
            cambiosEstado.update { it + 1 }
            presentarEnTodos(identidad)
            identidad.comoMiembro()
        }

    override suspend fun cambiarIdentidad(
        seudonimo: String,
        color: Int,
    ): Miembro =
        withContext(dispatcher) {
            check(ajustes.normasAceptadas) { "Acepta las normas de los grupos antes de cambiar tu identidad." }
            val identidad = identidades.cambiar(seudonimo, color)
            cambiosEstado.update { it + 1 }
            presentarEnTodos(identidad)
            alCambiar()
            identidad.comoMiembro()
        }

    override suspend fun crearGrupo(nombre: String): Grupo =
        withContext(dispatcher) {
            val identidad = exigirIdentidad()
            val invitacion = Invitacion.nueva(nombre)
            val grupo = GrupoEntity(invitacion.grupo, invitacion.nombre, invitacion.texto(), ahora())
            dao.insertarGrupo(grupo)
            presentarEn(grupo, identidad)
            publicarEn(grupo, identidad)
            alCambiar()
            checkNotNull(grupoDe(grupo.id)) { "El grupo recién creado no se encuentra" }
        }

    override suspend fun unirse(invitacion: Invitacion): Grupo =
        withContext(dispatcher) {
            val identidad = exigirIdentidad()
            if (dao.grupo(invitacion.grupo) == null) {
                val grupo = GrupoEntity(invitacion.grupo, invitacion.nombre, invitacion.texto(), ahora())
                dao.insertarGrupo(grupo)
                presentarEn(grupo, identidad)
                publicarEn(grupo, identidad)
                alCambiar()
            }
            checkNotNull(grupoDe(invitacion.grupo)) { "El grupo no se encuentra tras unirse" }
        }

    override suspend fun salir(grupoId: String) {
        withContext(dispatcher) { dao.borrarGrupo(grupoId) }
    }

    override val bloqueados: Flow<Set<String>> get() = bloqueadosActuales

    override suspend fun bloquear(autor: String) {
        withContext(dispatcher) {
            val yo = identidades.identidad()?.autor
            if (autor != yo) cambiarBloqueados { it + autor }
        }
    }

    override suspend fun desbloquear(autor: String) {
        withContext(dispatcher) { cambiarBloqueados { it - autor } }
    }

    private fun cambiarBloqueados(cambio: (Set<String>) -> Set<String>) {
        bloqueadosActuales.update { actual ->
            cambio(actual).also { nuevo -> if (nuevo != actual) bloqueos.autores = nuevo }
        }
    }

    override suspend fun regenerarInvitacion(grupoId: String): Grupo {
        val viejo = withContext(dispatcher) { requireNotNull(dao.grupo(grupoId)) { "No perteneces a ese grupo" } }
        return crearGrupo(viejo.nombre)
    }

    override fun resumen(grupoId: String): Flow<ResumenGrupo?> =
        combine(
            grupos.map { lista -> lista.firstOrNull { it.id == grupoId } },
            dao.ligerasDeGrupo(grupoId),
            dao.ultimas(grupoId, ULTIMOS * 2),
            bloqueadosActuales,
        ) { grupo, ligeras, ultimas, bloqueados ->
            if (grupo == null) return@combine null
            val datos = rejilla.datos()
            val celdas = datos?.celdas.orEmpty().associateBy { it.id }
            val lideres =
                ligeras
                    .filter { it.autor !in bloqueados }
                    .groupBy { it.celdaId }
                    .toSortedMap()
                    .map { (celdaId, filas) -> clasificarCelda(grupo, celdaId, celdas[celdaId], filas) }
                    .filter { it.puestos.isNotEmpty() }
            val recientes = ultimas.filter { it.autor !in bloqueados }.take(ULTIMOS).mapNotNull { it.comoCompartida() }
            ResumenGrupo(grupo, lideres, recientes, trazasDe(datos))
        }.flowOn(dispatcher)

    /** Las trazas de todas las celdas; se reutiliza la lista mientras sean los mismos datos de rejilla. */
    private fun trazasDe(datos: DatosRejilla?): List<TrazaCelda> {
        if (datos == null) return emptyList()
        val enCache = trazasEnCache?.takeIf { it.first === datos }?.second
        return enCache ?: datos.celdas.map { TrazaCelda(it.id, it.traza) }.also { trazasEnCache = datos to it }
    }

    override fun clasificacion(celdaId: String): Flow<Map<Grupo, ClasificacionCelda>> =
        clasificar(celdaId, dao.ligerasDeCelda(celdaId))

    override fun clasificacionConCurvas(celdaId: String): Flow<Map<Grupo, ClasificacionCelda>> =
        clasificar(celdaId, dao.deCelda(celdaId))

    private fun clasificar(
        celdaId: String,
        pasadas: Flow<List<PasadaGrupoEntity>>,
    ): Flow<Map<Grupo, ClasificacionCelda>> =
        combine(grupos, pasadas, bloqueadosActuales) { grupos, filas, bloqueados ->
            val celda = celdasPorId()[celdaId]
            val visibles = filas.filter { it.autor !in bloqueados }
            grupos.associateWith { g -> clasificarCelda(g, celdaId, celda, visibles.filter { it.grupoId == g.id }) }
        }.flowOn(dispatcher)

    /** Clasifica una celda en un grupo con las filas ya filtradas por grupo; solo cuentan las de la huella vigente. */
    private fun clasificarCelda(
        grupo: Grupo,
        celdaId: String,
        celda: CeldaRejilla?,
        filas: List<PasadaGrupoEntity>,
    ): ClasificacionCelda {
        val huella = celda?.huella ?: filas.groupBy { it.huella }.maxWithOrNull(MAS_COMUN)?.key
        val pasadas = filas.filter { it.huella == huella }.mapNotNull { it.comoCompartida() }
        val puestos =
            ClasificacionGrupo.clasificar(pasadas).map {
                PuestoCelda(
                    puesto = it.posicion,
                    miembro = grupo.miembros.firstOrNull { m -> m.autor == it.autor } ?: it.pasada.comoMiembro(),
                    totalMs = it.pasada.totalMs,
                    distanciaAlLiderMs = it.distanciaAlLiderMs,
                    dia = it.pasada.dia,
                    curva = it.pasada.haciaPasada(),
                )
            }
        return ClasificacionCelda(celdaId, celda?.nombre, puestos)
    }

    private suspend fun celdasPorId(): Map<String, CeldaRejilla> =
        rejilla
            .datos()
            ?.celdas
            .orEmpty()
            .associateBy { it.id }

    // --- Publicación ---------------------------------------------------------------------------------------------

    @Suppress("TooGenericExceptionCaught") // accesorio del cierre del viaje y del arranque: nunca debe romperlos
    override suspend fun publicarRecords(): Int =
        try {
            cerrojoPublicar.withLock { withContext(dispatcher) { publicarTodo() } }.also { alCambiar() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            Log.w(ETIQUETA, "Récords sin publicar en los grupos: ${e.javaClass.simpleName}")
            0
        }

    private suspend fun publicarTodo(): Int {
        if (!ajustes.normasAceptadas) return 0
        val grupos = dao.gruposAhora()
        val identidad = identidades.identidad()
        return if (grupos.isEmpty() || identidad == null) 0 else grupos.sumOf { publicarEn(it, identidad) }
    }

    /** Firma y guarda las mejores pasadas propias por celda que el grupo aún no tiene. Devuelve cuántas. */
    private suspend fun publicarEn(
        grupo: GrupoEntity,
        identidad: Identidad,
    ): Int {
        val firmante = identidades.firmante() ?: return 0
        val clave = Invitacion.decodificar(grupo.invitacion).clave
        var nuevas = 0
        for (mejor in base.rejillaDao().mejoresPorCelda()) {
            val dia =
                Instant
                    .ofEpochMilli(mejor.inicio)
                    .atZone(zona())
                    .toLocalDate()
                    .toString()
            val yaCompartida = dao.contarPasada(grupo.id, identidad.autor, mejor.celdaId, dia, mejor.totalMs) > 0
            val firmada = if (yaCompartida) null else firmarPasada(mejor, dia, identidad, firmante)
            val mensaje = firmada?.let { MensajeGrupo.DePasada(it) }
            if (mensaje != null && incorporar(grupo.id, mensaje, mensaje.cifrar(clave))) nuevas++
        }
        return nuevas
    }

    @Suppress("SwallowedException") // una pasada propia dañada se salta y se registra sin datos
    private fun firmarPasada(
        mejor: PasadaCeldaEntity,
        dia: String,
        identidad: Identidad,
        firmante: Firmante,
    ): PasadaFirmada? =
        try {
            val marcas = CodecTramos.decodificarMarcas(mejor.marcas)
            val pasada = Pasada(mejor.celdaId, marcas, mejor.totalMs)
            val compartida = PasadaCompartida.desde(pasada, mejor.celdaId, mejor.huella, dia, identidad)
            PasadaFirmada.firmar(compartida, firmante)
        } catch (e: ComunidadInvalida) {
            Log.w(ETIQUETA, "Pasada propia no compartible: ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalArgumentException) {
            Log.w(ETIQUETA, "Pasada propia no compartible: ${e.javaClass.simpleName}")
            null
        }

    // --- Presentación de miembros --------------------------------------------------------------------------------

    private fun exigirIdentidad(): Identidad {
        check(ajustes.normasAceptadas) { "Acepta las normas de los grupos antes de usarlos." }
        return checkNotNull(identidades.identidad()) { "Falta tu identidad de grupo: elige seudónimo y color." }
    }

    private suspend fun presentarEnTodos(identidad: Identidad) {
        dao.gruposAhora().forEach { presentarEn(it, identidad) }
        dao.actualizarMiembroEnTodos(identidad.autor, identidad.seudonimo, identidad.color)
    }

    /** Guarda mi presentación firmada en el grupo y mi fila de miembro (aunque la presentación ya estuviera). */
    private suspend fun presentarEn(
        grupo: GrupoEntity,
        identidad: Identidad,
    ) {
        val firmante = identidades.firmante() ?: return
        val clave = Invitacion.decodificar(grupo.invitacion).clave
        val mensaje = MensajeGrupo.DeMiembro(MiembroFirmado.firmar(identidad, firmante))
        incorporar(grupo.id, mensaje, mensaje.cifrar(clave))
        dao.guardarMiembro(identidad.comoFila(grupo.id))
    }

    // --- Sincronización ------------------------------------------------------------------------------------------

    override suspend fun exportar(grupoId: String): String =
        withContext(dispatcher) {
            requireNotNull(dao.grupo(grupoId)) { "No perteneces a ese grupo" }
            PaqueteGrupo(grupoId, dao.textosDeMensajes(grupoId)).json()
        }

    override suspend fun importar(paquete: String): ResultadoSync =
        withContext(dispatcher) {
            if (paquete.length > MAX_PAQUETE) throw PaqueteInvalido("El archivo del grupo es demasiado grande.")
            val leido = PaqueteGrupo.leer(paquete)
            val grupo =
                dao.grupo(leido.grupo)
                    ?: throw PaqueteInvalido("No perteneces a este grupo: únete primero con su invitación.")
            val clave = Invitacion.decodificar(grupo.invitacion).clave
            var rechazados = 0
            // Descifrar y verificar firmas es CPU: fuera de la transacción, que solo guarda lo ya válido.
            val validos =
                leido.mensajes.mapNotNull { texto ->
                    try {
                        texto to MensajeGrupo.descifrar(texto, clave)
                    } catch (e: MensajeInvalido) {
                        Log.i(ETIQUETA, "Mensaje de grupo rechazado: ${e.javaClass.simpleName}")
                        rechazados++
                        null
                    }
                }
            val nuevos =
                base.withTransaction { validos.count { (texto, mensaje) -> incorporar(grupo.id, mensaje, texto) } }
            ResultadoSync(nuevos = nuevos, rechazados = rechazados)
        }

    /** Guarda un mensaje ya verificado y lo que contiene; false si ya estaba (misma clave de contenido). */
    private suspend fun incorporar(
        grupoId: String,
        mensaje: MensajeGrupo,
        texto: String,
    ): Boolean =
        base.withTransaction {
            val instante = ahora()
            val nuevo = dao.insertarMensaje(MensajeGrupoEntity(grupoId, claveDe(mensaje), texto, instante)) != YA_ESTABA
            if (nuevo) {
                when (mensaje) {
                    is MensajeGrupo.DeMiembro -> dao.guardarMiembro(mensaje.miembro.identidad.comoFila(grupoId))
                    is MensajeGrupo.DePasada -> guardarPasada(grupoId, mensaje.pasada, instante)
                }
            }
            nuevo
        }

    private suspend fun guardarPasada(
        grupoId: String,
        firmada: PasadaFirmada,
        instante: Long,
    ) {
        val p = firmada.pasada
        dao.insertarMiembroSiFalta(MiembroEntity(grupoId, p.autor, p.seudonimo, p.color, firmada.clave))
        dao.insertarPasada(
            PasadaGrupoEntity(
                grupoId = grupoId,
                autor = p.autor,
                celdaId = p.celda,
                huella = p.huella,
                dia = p.dia,
                totalMs = p.totalMs,
                marcas = CodecMarcasGrupo.codificar(p.marcas),
                seudonimo = p.seudonimo,
                color = p.color,
                firmaOk = true,
                recibidoEn = instante,
            ),
        )
    }

    private suspend fun grupoDe(id: String): Grupo? = dao.grupo(id)?.comoGrupo(dao.miembrosDe(id))

    private companion object {
        const val ETIQUETA = "Comunidad"
        const val YA_ESTABA = -1L
        const val ULTIMOS = 20
        const val MAX_PAQUETE = 16 * 1024 * 1024
        const val MASCARA_ARGB = 0xFFFFFFFFL
        val MAS_COMUN = compareBy<Map.Entry<String, List<PasadaGrupoEntity>>>({ it.value.size }, { it.key })

        /** Clave de deduplicación por CONTENIDO (no por el texto cifrado, que cambia con cada nonce). */
        fun claveDe(mensaje: MensajeGrupo): String =
            when (mensaje) {
                is MensajeGrupo.DePasada -> {
                    val p = mensaje.pasada.pasada
                    "p|${p.autor}|${p.celda}|${p.dia}|${p.totalMs}"
                }

                is MensajeGrupo.DeMiembro -> {
                    val i = mensaje.miembro.identidad
                    "m|${i.autor}|${i.seudonimo}|${i.color.toLong() and MASCARA_ARGB}"
                }
            }

        fun Identidad.comoMiembro() = Miembro(autor, seudonimo, color)

        fun Identidad.comoFila(grupoId: String) = MiembroEntity(grupoId, autor, seudonimo, color, clave)

        fun PasadaCompartida.comoMiembro() = Miembro(autor, seudonimo, color)

        fun GrupoEntity.comoGrupo(miembros: List<MiembroEntity>): Grupo? =
            try {
                Grupo(
                    id = id,
                    nombre = nombre,
                    invitacion = Invitacion.decodificar(invitacion),
                    miembros = miembros.map { Miembro(it.autor, it.seudonimo, it.color) },
                    creadoEnMs = creadoEn,
                )
            } catch (e: ComunidadInvalida) {
                Log.w(ETIQUETA, "Grupo con invitación dañada, se omite: ${e.javaClass.simpleName}")
                null
            }

        /** La fila como pasada compartida; null si la curva guardada está dañada. */
        fun PasadaGrupoEntity.comoCompartida(): PasadaCompartida? =
            try {
                val curva = CodecMarcasGrupo.decodificar(marcas)
                PasadaCompartida(celdaId, huella, dia, totalMs, curva, autor, seudonimo, color)
            } catch (e: ComunidadInvalida) {
                Log.w(ETIQUETA, "Pasada de grupo dañada, se omite: ${e.javaClass.simpleName}")
                null
            } catch (e: IllegalArgumentException) {
                Log.w(ETIQUETA, "Pasada de grupo dañada, se omite: ${e.javaClass.simpleName}")
                null
            }
    }
}
