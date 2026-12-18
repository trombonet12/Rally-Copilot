package app.trombito.rallycopilot.data.region

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import app.trombito.rallycopilot.data.datosmapa.ClienteHttp
import app.trombito.rallycopilot.data.datosmapa.ConfigDatosMapa
import app.trombito.rallycopilot.data.datosmapa.DescargadorArchivo
import app.trombito.rallycopilot.data.datosmapa.HashIncorrectoException
import app.trombito.rallycopilot.di.ApplicationScope
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.motor.datos.ArchivoDatos
import app.trombito.rallycopilot.motor.region.ArchivoRegion
import app.trombito.rallycopilot.motor.region.CapaRegion
import app.trombito.rallycopilot.motor.region.IndiceRegiones
import app.trombito.rallycopilot.motor.region.LectorRegiones
import app.trombito.rallycopilot.motor.region.Region
import app.trombito.rallycopilot.motor.region.RegionesInvalidas
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Regiones de datos disponibles, instaladas y descarga de cada una (contrato de regiones v1,
 * `docs/investigacion/espana.md`). El índice es `regiones.json` de la release de datos ([refrescarIndice]); cada región
 * son los archivos que lista, más el pack base nacional (`es-base`) siempre que haya alguna región.
 *
 * - Cada archivo se baja a `.nuevo-regiones/` con reanudación (`Range`), verificado por tamaño y SHA-256 (los
 *   archivos de más de 2 GiB van en partes, cada una verificada y reensambladas al final) y solo entonces se instala;
 *   lo que ya está al día (mismo SHA-256 registrado) no se vuelve a bajar.
 * - Lo opcional (relieve, curvas...) solo se baja si se pide. Una orden automática solo lo baja con Wi-Fi (red no
 *   medida); una que el usuario confirma con el tamaño a la vista (`permitirMedida`) también con datos. Lo opcional que
 *   ya está instalado se actualiza con el resto, y se puede quitar solo ([quitarOpcionales]).
 * - Los datos de Mallorca ya descargados cuentan como `es-ib` instalada: no se redescargan.
 * - Una descarga a la vez. Lo instalado consta en [RegistroRegiones].
 *
 * La interfaz observa [estado]. No es un trabajo de WorkManager: la descarga vive en el alcance de la app y, si el
 * proceso muere, los `.part` permiten reanudar al volver a pedirla.
 */
@Singleton
@Suppress("TooManyFunctions", "LargeClass", "LongParameterList") // una función por orden y cada paso de la descarga
class GestorRegiones internal constructor(
    private val config: ConfigDatosMapa,
    private val activa: RegionActiva,
    private val alcance: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    /** True si la red activa es de datos móviles (medida): solo Wi-Fi para lo opcional. */
    private val redMedida: () -> Boolean,
    /** Se llama al cambiar las regiones instaladas (el seguimiento de regiones se reevalúa). */
    private val alCambiar: () -> Unit,
    private val ahora: () -> Long,
) {
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
        config: ConfigDatosMapa,
        activa: RegionActiva,
        seguimiento: SeguimientoRegiones,
        @ApplicationScope alcance: CoroutineScope,
        @DispatcherIo dispatcher: CoroutineDispatcher,
    ) : this(
        config,
        activa,
        alcance,
        dispatcher,
        { esRedMedida(contexto) },
        seguimiento::refrescar,
        System::currentTimeMillis,
    )

    /** Un grupo de archivos que se instalan juntos: una región o el pack base. */
    private class Grupo(
        val id: String,
        val archivos: List<ArchivoRegion>,
        /** Solo se tocan los opcionales: lo imprescindible ya está (datos de Mallorca de antes del contrato). */
        val soloOpcionales: Boolean = false,
    )

    private class Pendiente(
        val grupo: String,
        val archivo: ArchivoRegion,
    )

    private class Plan(
        val pendientes: List<Pendiente>,
        val opcionalesOmitidos: Boolean,
    )

    private val http = ClienteHttp(config)
    private val descargador = DescargadorArchivo(http)
    private val cerrojo = Mutex()
    private val cerrojoIndice = Mutex()

    /** True mientras se baja `regiones.json`; [construirEstado] lo copia al estado. */
    @Volatile
    private var buscandoIndice = false
    private val mapa: File get() = config.directorioMapa
    private val trabajo: File get() = File(mapa, DIRECTORIO_TRABAJO)

    private var tarea: Job? = null

    private val _estado = MutableStateFlow(EstadoRegiones())

    /** Regiones disponibles e instaladas, la descarga en curso y el último error. */
    val estado: StateFlow<EstadoRegiones> = _estado

    init {
        refrescarEstado()
    }

    /** Vuelve a leer el índice y lo instalado (al abrir la pantalla, o si algo cambió fuera del gestor). */
    fun refrescarEstado() {
        _estado.update { construirEstado(it.descarga, it.error, it.errorEnRegion) }
    }

    /**
     * Baja `regiones.json` de la release de datos, comprueba que es válido y lo guarda de forma atómica. Un fallo
     * deja el que hubiera y se anota en [estado]. @return true si quedó instalado el índice nuevo.
     */
    suspend fun refrescarIndice(): Boolean =
        cerrojoIndice.withLock {
            withContext(dispatcher) {
                buscandoIndice = true
                _estado.update { it.copy(buscandoIndice = true) }
                val fallo =
                    try {
                        val texto = http.texto(config.urlRegiones)
                        LectorRegiones.leer(texto)
                        guardarIndice(texto)
                        null
                    } catch (e: IOException) {
                        Log.w(ETIQUETA, "Sin regiones.json: ${e.javaClass.simpleName}")
                        ErrorRegiones.SIN_RED
                    } catch (e: RegionesInvalidas) {
                        Log.w(ETIQUETA, "regiones.json no válido: ${e.message}")
                        ErrorRegiones.SIN_INDICE
                    } finally {
                        buscandoIndice = false
                    }
                _estado.update { construirEstado(it.descarga, fallo, null) }
                fallo == null
            }
        }

    private fun guardarIndice(texto: String) {
        mapa.mkdirs()
        val temporal = File(mapa, "${ManifestRegiones.NOMBRE}.tmp")
        temporal.writeText(texto, Charsets.UTF_8)
        val destino = File(mapa, ManifestRegiones.NOMBRE)
        val previa = destino.lastModified()
        Files.move(temporal.toPath(), destino.toPath(), StandardCopyOption.REPLACE_EXISTING)
        // `ManifestRegiones` se relee si cambia la fecha: que sea distinta de la del índice anterior aunque se escriba
        // en el mismo instante (o con un reloj de segundos).
        destino.setLastModified(maxOf(ahora(), destino.lastModified(), previa + MARGEN_FECHA_MS))
    }

    /**
     * Lanza [instalar] en segundo plano. @return false si ya hay una descarga en marcha (solo se hace una a la vez).
     */
    @Synchronized
    fun descargar(
        id: String,
        conOpcionales: Boolean = false,
        permitirMedida: Boolean = false,
    ): Boolean {
        if (tarea?.isActive == true) return false
        tarea = alcance.launch { instalar(id, conOpcionales, permitirMedida = permitirMedida) }
        return true
    }

    /**
     * Instala la región [id] con las capas elegidas: con [conOpcionales] baja también el relieve (con cualquier red:
     * quien lo pide ya vio el tamaño) y con [actualizar] reemplaza los datos de Mallorca de antes. @return false si ya
     * hay una descarga en marcha.
     */
    @Synchronized
    fun descargarCapas(
        id: String,
        conOpcionales: Boolean,
        actualizar: Boolean = false,
    ): Boolean {
        if (tarea?.isActive == true) return false
        tarea = alcance.launch { instalar(id, conOpcionales, reemplazarLegado = actualizar, permitirMedida = true) }
        return true
    }

    /** Actualiza la región [id] (incluso si son los datos de Mallorca de antes) y sus opcionales ya instalados. */
    @Synchronized
    fun actualizar(id: String): Boolean {
        if (tarea?.isActive == true) return false
        tarea = alcance.launch { instalar(id, conOpcionales = false, reemplazarLegado = true) }
        return true
    }

    /** Para la descarga en curso. Los `.part` se conservan: volver a pedirla reanuda. */
    @Synchronized
    fun cancelar() {
        tarea?.cancel()
    }

    /** Quita el aviso de error del [estado]. */
    fun descartarError() {
        _estado.update { it.copy(error = null, errorEnRegion = null) }
    }

    /** Cuántos bytes se bajarían ahora al instalar [id] (nada de lo que ya está al día), o null si no se sabe. */
    fun bytesADescargar(
        id: String,
        conOpcionales: Boolean = false,
    ): Long? {
        val indice = activa.indice()
        val region = indice?.region(id)
        return if (indice == null || region == null) {
            null
        } else {
            val legado = id == Region.ID_ES_IB && activa.esLegadoMallorca()
            val plan = planificar(gruposDe(indice, id, region.archivos, legado, conOpcionales), conOpcionales, true)
            plan.pendientes.sumOf { it.archivo.bytes }
        }
    }

    /**
     * Instala o actualiza la región [id] y el pack base, y espera a que acabe. Con [conOpcionales] baja también sus
     * archivos opcionales (solo con Wi-Fi). Si `es-ib` ya consta por los datos de Mallorca de antes no se redescarga
     * (solo se asegura el pack base) salvo que [reemplazarLegado] sea true.
     */
    suspend fun instalar(
        id: String,
        conOpcionales: Boolean = false,
        reemplazarLegado: Boolean = false,
        permitirMedida: Boolean = false,
    ): ResultadoRegiones =
        cerrojo.withLock {
            _estado.update { it.copy(error = null, errorEnRegion = null) }
            try {
                val resultado =
                    withContext(dispatcher) { ejecutar(id, conOpcionales, reemplazarLegado, permitirMedida) }
                _estado.update {
                    val fallo = (resultado as? ResultadoRegiones.Fallo)?.motivo
                    construirEstado(null, fallo, if (fallo != null) id else null)
                }
                if (resultado is ResultadoRegiones.Instalada) alCambiar()
                resultado
            } finally {
                _estado.update { it.copy(descarga = null) }
            }
        }

    /**
     * Pone al día todo lo instalado (cada región con su pack base y sus opcionales ya instalados). Una comprobación
     * [automatico] (al abrir la app) solo actúa con Wi-Fi. Usa el índice nuevo si se puede bajar.
     */
    suspend fun actualizarInstaladas(automatico: Boolean = false): Map<String, ResultadoRegiones> {
        if (automatico && redMedida()) return emptyMap()
        refrescarIndice()
        val indice = activa.indice()
        val registradas =
            activa
                .registro()
                .leer()
                .keys
                .filter { it != RegistroRegiones.ID_BASE }
        val ids = registradas.filter { indice?.region(it) != null }
        val legado = Region.ID_ES_IB.takeIf { indice != null && activa.esLegadoMallorca() }
        val objetivos = ids.ifEmpty { listOfNotNull(legado) }
        return objetivos.associateWith { instalar(it) }
    }

    /**
     * Al abrir la app: con Wi-Fi pone al día el índice y lo instalado ([actualizarInstaladas]); con datos móviles solo
     * baja el índice (`regiones.json` es pequeño) para que la lista de regiones y los avisos estén al día.
     */
    suspend fun alAbrir(): Map<String, ResultadoRegiones> {
        if (!redMedida()) return actualizarInstaladas(automatico = true)
        refrescarIndice()
        return emptyMap()
    }

    /**
     * Borra los archivos de la región [id]; si no queda ninguna región, también el pack base. Los datos de Mallorca de
     * antes del contrato no se tocan (la app los sigue usando). @return false si no había nada registrado que borrar.
     */
    suspend fun borrar(id: String): Boolean {
        if (id == RegistroRegiones.ID_BASE) return false
        tarea?.cancelAndJoin()
        return cerrojo.withLock {
            val borrada = withContext(dispatcher) { borrarRegistrada(id) }
            refrescarEstado()
            if (borrada) alCambiar()
            borrada
        }
    }

    /**
     * Quita solo el relieve (los archivos opcionales) de la región [id] y deja lo demás instalado. @return false si no
     * había ningún archivo opcional registrado que quitar. Los datos de Mallorca de antes no se tocan.
     */
    suspend fun quitarOpcionales(id: String): Boolean {
        if (id == RegistroRegiones.ID_BASE) return false
        tarea?.cancelAndJoin()
        return cerrojo.withLock {
            val quitado = withContext(dispatcher) { quitarOpcionalesRegistrados(id) }
            refrescarEstado()
            if (quitado) alCambiar()
            quitado
        }
    }

    private fun quitarOpcionalesRegistrados(id: String): Boolean {
        val registro = activa.registro().leer()
        val region = registro[id]
        val idsOpcionales =
            activa
                .indice()
                ?.region(id)
                ?.archivos
                ?.filter { it.opcional }
                ?.map { it.id }
                .orEmpty()
        val (quitar, conservar) = region?.archivos.orEmpty().partition { it.id in idsOpcionales }
        if (region != null && quitar.isNotEmpty()) {
            activa.registro().guardar(registro + (id to region.copy(archivos = conservar)))
            quitar.forEach { borrarSeguro(it.nombre) }
            trabajo.deleteRecursively()
        }
        return quitar.isNotEmpty()
    }

    private fun borrarRegistrada(id: String): Boolean {
        val registro = activa.registro().leer()
        val region = registro[id] ?: return false
        val restante = (registro - id).toMutableMap()
        activa.registro().guardar(restante)
        region.archivos.forEach { borrarSeguro(it.nombre) }
        if (activa.instaladas().isEmpty()) {
            restante.remove(RegistroRegiones.ID_BASE)?.archivos?.forEach { borrarSeguro(it.nombre) }
            activa.registro().guardar(restante)
        }
        trabajo.deleteRecursively()
        return true
    }

    // ---- Planificación ----

    /**
     * Los grupos a instalar. Con [legado] (la región ya está por los datos de Mallorca de antes) no se redescarga lo
     * imprescindible: la región solo entra si se piden [conOpcionales], y entonces solo con lo opcional.
     */
    private fun gruposDe(
        indice: IndiceRegiones,
        id: String,
        archivos: List<ArchivoRegion>,
        legado: Boolean,
        conOpcionales: Boolean,
    ): List<Grupo> =
        buildList {
            if (!legado) {
                add(Grupo(id, archivos))
            } else if (conOpcionales) {
                add(Grupo(id, archivos, soloOpcionales = true))
            }
            if (indice.base.isNotEmpty()) add(Grupo(RegistroRegiones.ID_BASE, indice.base))
        }

    /**
     * Lo que falta de [grupos]: lo imprescindible, lo opcional ya instalado y lo opcional pedido (con Wi-Fi, o con
     * cualquier red si [permitirMedida]).
     */
    private fun planificar(
        grupos: List<Grupo>,
        conOpcionales: Boolean,
        permitirMedida: Boolean = false,
    ): Plan {
        val registro = activa.registro().leer()
        val medida = redMedida() && !permitirMedida
        val pendientes = ArrayList<Pendiente>()
        var omitidos = false
        for (grupo in grupos) {
            val instalados = registro[grupo.id]?.archivos.orEmpty()
            for (archivo in grupo.archivos) {
                val instalado = instalados.firstOrNull { it.id == archivo.id }
                val pedido = archivo.opcional && instalado == null && conOpcionales
                if (pedido && medida) omitidos = true
                val imprescindible = !archivo.opcional && !grupo.soloOpcionales
                val quiere = imprescindible || instalado != null || (pedido && !medida)
                if (quiere && !alDia(archivo, instalado)) pendientes += Pendiente(grupo.id, archivo)
            }
        }
        return Plan(pendientes, omitidos)
    }

    private fun alDia(
        archivo: ArchivoRegion,
        instalado: ArchivoRegistrado?,
    ): Boolean =
        instalado != null &&
            instalado.sha256 == archivo.sha256 &&
            File(mapa, instalado.nombre).let { it.isFile && it.length() == archivo.bytes }

    // ---- Descarga e instalación ----

    private suspend fun ejecutar(
        id: String,
        conOpcionales: Boolean,
        reemplazarLegado: Boolean,
        permitirMedida: Boolean,
    ): ResultadoRegiones {
        val indice = activa.indice()
        val region = indice?.region(id)
        return when {
            indice == null -> ResultadoRegiones.Fallo(ErrorRegiones.SIN_INDICE)
            region == null || !region.disponible -> ResultadoRegiones.Fallo(ErrorRegiones.REGION_DESCONOCIDA)
            else -> instalarRegion(indice, region.id, region.archivos, conOpcionales, reemplazarLegado, permitirMedida)
        }
    }

    private suspend fun instalarRegion(
        indice: IndiceRegiones,
        id: String,
        archivos: List<ArchivoRegion>,
        conOpcionales: Boolean,
        reemplazarLegado: Boolean,
        permitirMedida: Boolean,
    ): ResultadoRegiones {
        val legado = !reemplazarLegado && id == Region.ID_ES_IB && activa.esLegadoMallorca()
        val plan = planificar(gruposDe(indice, id, archivos, legado, conOpcionales), conOpcionales, permitirMedida)
        val porCapa = plan.pendientes.flatMap { p -> unidadesDe(p.archivo).map { it to capaDe(p.archivo) } }
        val unidades = porCapa.map { it.first }
        val totales = unidades.sumOf { it.bytes }
        val extra = plan.pendientes.filter { it.archivo.partes.isNotEmpty() }.maxOfOrNull { it.archivo.bytes } ?: 0L
        return when {
            plan.pendientes.isEmpty() -> {
                ResultadoRegiones.Instalada(plan.opcionalesOmitidos)
            }

            config.bytesLibres() + unidades.sumOf { bytesEnCurso(it) } < totales + extra -> {
                ResultadoRegiones.Fallo(ErrorRegiones.SIN_ESPACIO)
            }

            else -> {
                descargarEInstalar(id, plan, porCapa, totales)
            }
        }
    }

    private suspend fun descargarEInstalar(
        id: String,
        plan: Plan,
        unidades: List<Pair<ArchivoDatos, CapaRegion>>,
        totales: Long,
    ): ResultadoRegiones =
        try {
            descargarTodo(id, unidades, totales)
            try {
                instalarArchivos(plan.pendientes)
                ResultadoRegiones.Instalada(plan.opcionalesOmitidos)
            } catch (e: IOException) {
                Log.w(ETIQUETA, "No se pudo instalar la región $id: ${e.javaClass.simpleName}")
                ResultadoRegiones.Fallo(ErrorRegiones.DISCO)
            } catch (e: HashIncorrectoException) {
                Log.w(ETIQUETA, "Ensamblado incorrecto en la región $id: ${e.message}")
                ResultadoRegiones.Fallo(ErrorRegiones.HASH_INCORRECTO)
            }
        } catch (e: IOException) {
            Log.w(ETIQUETA, "Descarga de la región $id interrumpida: ${e.javaClass.simpleName}")
            ResultadoRegiones.Fallo(ErrorRegiones.SIN_RED)
        } catch (e: HashIncorrectoException) {
            Log.w(ETIQUETA, "Descarga de la región $id corrupta: ${e.message}")
            ResultadoRegiones.Fallo(ErrorRegiones.HASH_INCORRECTO)
        }

    /** La capa a la que pertenece un archivo: lo opcional es el relieve; lo demás, mapa y vías. */
    private fun capaDe(archivo: ArchivoRegion) = if (archivo.opcional) CapaRegion.RELIEVE else CapaRegion.DATOS

    /** Un archivo, o sus partes si va partido: lo que se baja y verifica de una vez. */
    private fun unidadesDe(archivo: ArchivoRegion): List<ArchivoDatos> =
        if (archivo.partes.isEmpty()) {
            listOf(datosDe(archivo.id, archivo.nombre, archivo.bytes, archivo.sha256))
        } else {
            archivo.partes.map { datosDe(archivo.id, it.nombre, it.bytes, it.sha256) }
        }

    private fun datosDe(
        id: String,
        nombre: String,
        bytes: Long,
        sha256: String,
    ) = ArchivoDatos(
        id = id,
        nombre = nombre,
        url = config.urlArchivosRegiones + nombre,
        bytes = bytes,
        sha256 = sha256,
        version = "regiones",
        atribucion = "",
        licencia = "",
    )

    private fun parcial(unidad: ArchivoDatos) = File(trabajo, "${unidad.nombre}.part")

    private fun verificado(unidad: ArchivoDatos) = File(trabajo, "${unidad.nombre}.${unidad.sha256}.ok")

    private fun bytesEnCurso(unidad: ArchivoDatos): Long {
        val ok = verificado(unidad)
        val parte = parcial(unidad)
        return when {
            ok.isFile -> ok.length()
            parte.isFile -> parte.length()
            else -> 0L
        }
    }

    private suspend fun descargarTodo(
        id: String,
        unidades: List<Pair<ArchivoDatos, CapaRegion>>,
        totales: Long,
    ) {
        var hechos = 0L
        var avisado = -1L
        val totalesCapa = LinkedHashMap<CapaRegion, Long>()
        unidades.forEach { (unidad, capa) -> totalesCapa[capa] = (totalesCapa[capa] ?: 0L) + unidad.bytes }
        val hechosCapa = HashMap<CapaRegion, Long>()

        suspend fun avanzar(
            valor: Long,
            capa: CapaRegion?,
            parcialCapa: Long,
        ) {
            val paso = valor * PASOS_PROGRESO / totales.coerceAtLeast(1)
            if (paso == avisado && valor < totales) return
            avisado = paso
            val capas = progresoPorCapa(totalesCapa, hechosCapa, capa, parcialCapa)
            _estado.update { it.copy(descarga = DescargaRegion(id, valor, totales, capas)) }
        }
        avanzar(0, null, 0L)
        for ((unidad, capa) in unidades) {
            if (!verificado(unidad).let { it.isFile && it.length() == unidad.bytes }) {
                val base = hechos
                descargador.descargar(unidad, parcial(unidad)) { avanzar(base + it, capa, it) }
                Files.move(parcial(unidad).toPath(), verificado(unidad).toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            hechos += unidad.bytes
            hechosCapa[capa] = (hechosCapa[capa] ?: 0L) + unidad.bytes
            avanzar(hechos, null, 0L)
        }
    }

    /** Con todo verificado: mueve (o reensambla) cada archivo a `mapa/`, borra los nombres viejos y registra. */
    private fun instalarArchivos(pendientes: List<Pendiente>) {
        mapa.mkdirs()
        val nuevos = LinkedHashMap<String, MutableList<ArchivoRegistrado>>()
        for (p in pendientes) {
            val a = p.archivo
            val destino = File(mapa, a.nombre)
            if (a.partes.isEmpty()) {
                val unidad = datosDe(a.id, a.nombre, a.bytes, a.sha256)
                Files.move(verificado(unidad).toPath(), destino.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } else {
                reensamblar(a, destino)
            }
            nuevos.getOrPut(p.grupo) { ArrayList() } += ArchivoRegistrado(a.id, a.nombre, a.bytes, a.sha256)
        }
        val registro = activa.registro().leer().toMutableMap()
        for ((grupo, instalados) in nuevos) {
            val previos = registro[grupo]?.archivos.orEmpty()
            previos
                .filter { v -> instalados.any { it.id == v.id } && instalados.none { it.nombre == v.nombre } }
                .forEach { borrarSeguro(it.nombre) }
            val conservados = previos.filter { v -> instalados.none { it.id == v.id } }
            registro[grupo] = RegionRegistrada(conservados + instalados, ahora())
        }
        activa.registro().guardar(registro)
        if (trabajo.list().isNullOrEmpty()) trabajo.deleteRecursively()
    }

    /** Une las partes (ya verificadas) en un archivo temporal y lo mueve al destino; las partes se borran al final. */
    private fun reensamblar(
        archivo: ArchivoRegion,
        destino: File,
    ) {
        val temporal = File(trabajo, "${archivo.nombre}.ensamblando")
        temporal.outputStream().buffered().use { salida ->
            for (parte in archivo.partes) {
                val unidad = datosDe(archivo.id, parte.nombre, parte.bytes, parte.sha256)
                verificado(unidad).inputStream().use { it.copyTo(salida) }
            }
        }
        if (temporal.length() != archivo.bytes) {
            temporal.delete()
            throw HashIncorrectoException("El archivo reensamblado ${archivo.nombre} no mide lo esperado")
        }
        Files.move(temporal.toPath(), destino.toPath(), StandardCopyOption.REPLACE_EXISTING)
        archivo.partes.forEach { verificado(datosDe(archivo.id, it.nombre, it.bytes, it.sha256)).delete() }
    }

    private fun borrarSeguro(nombre: String) {
        val sinSeparadores = '/' !in nombre && '\\' !in nombre
        if (nombre.isNotBlank() && sinSeparadores && ".." !in nombre) File(mapa, nombre).delete()
    }

    // ---- Estado ----

    private fun construirEstado(
        descarga: DescargaRegion?,
        error: ErrorRegiones?,
        errorEnRegion: String?,
    ): EstadoRegiones {
        val indice = activa.indice()
        val registro = activa.registro().leer()
        val disponibles =
            indice?.regiones.orEmpty().map { r ->
                RegionDisponible(
                    id = r.id,
                    nombre = r.nombre,
                    bytesObligatorios = r.archivos.filter { !it.opcional }.sumOf { it.bytes },
                    bytesOpcionales = r.archivos.filter { it.opcional }.sumOf { it.bytes },
                    instalacion = instalacionDe(r.id, r.archivos, registro[r.id]),
                    disponible = r.disponible,
                )
            }
        val base =
            registro[RegistroRegiones.ID_BASE]?.let {
                instalacionDe(RegistroRegiones.ID_BASE, indice?.base.orEmpty(), it)
            }
        return EstadoRegiones(indice != null, disponibles, base, descarga, error, errorEnRegion, buscandoIndice)
    }

    private fun instalacionDe(
        id: String,
        archivos: List<ArchivoRegion>,
        registrada: RegionRegistrada?,
    ): InstalacionRegion? =
        when {
            registrada != null -> {
                val tieneOpcionales = archivos.any { it.opcional }
                val pendientes = archivos.any { a -> a.opcional && registrada.archivos.none { it.id == a.id } }
                InstalacionRegion(
                    version = registrada.version,
                    bytes = registrada.bytes,
                    instaladaEn = registrada.instaladaEn,
                    actualizable = hayCambios(archivos, registrada),
                    legado = false,
                    opcionalesPendientes = pendientes,
                    relieveInstalado = tieneOpcionales && !pendientes,
                )
            }

            id == Region.ID_ES_IB && activa.esLegadoMallorca() -> {
                InstalacionRegion(
                    version = VERSION_LEGADO,
                    bytes = bytesDeMallorca(),
                    instaladaEn = null,
                    actualizable = false,
                    legado = true,
                    opcionalesPendientes = archivos.any { it.opcional } && !relieveDeMallorca(archivos),
                    relieveInstalado = relieveDeMallorca(archivos),
                )
            }

            else -> {
                null
            }
        }

    private fun hayCambios(
        archivos: List<ArchivoRegion>,
        registrada: RegionRegistrada,
    ): Boolean =
        archivos.any { a ->
            val instalado = registrada.archivos.firstOrNull { it.id == a.id }
            (instalado != null || !a.opcional) && instalado?.sha256 != a.sha256
        }

    /** El relieve de Mallorca ya está en disco: el de las releases anteriores o el del contrato. */
    private fun relieveDeMallorca(archivos: List<ArchivoRegion>): Boolean =
        File(mapa, RELIEVE_LEGADO).isFile ||
            archivos.any { it.opcional && it.id == ID_RELIEVE && File(mapa, it.nombre).isFile }

    /** Tamaño de los archivos de Mallorca de antes del contrato (`*-mallorca.*`, `mallorca.pmtiles`). */
    private fun bytesDeMallorca(): Long =
        mapa
            .listFiles { f -> f.isFile && f.name.contains("mallorca") && !f.name.endsWith(".part") }
            ?.sumOf { it.length() } ?: 0L

    private companion object {
        const val ETIQUETA = "GestorRegiones"
        const val DIRECTORIO_TRABAJO = ".nuevo-regiones"
        const val VERSION_LEGADO = "anterior"
        const val RELIEVE_LEGADO = "relieve-mallorca.pmtiles"
        const val ID_RELIEVE = "relieve"
        const val PASOS_PROGRESO = 200L
        const val MARGEN_FECHA_MS = 1_000L

        fun esRedMedida(contexto: Context): Boolean =
            contexto.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true
    }
}
