package app.trombito.rallycopilot.data.ajustes

import app.trombito.rallycopilot.data.db.AjustesConduccionDao
import app.trombito.rallycopilot.data.db.AjustesConduccionEntity
import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.ajustes.EstiloManiobras
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.ajustes.Orientacion
import app.trombito.rallycopilot.domain.ajustes.RepositorioAjustesConduccion
import app.trombito.rallycopilot.domain.ajustes.TamanoTextoConduccion
import app.trombito.rallycopilot.domain.ajustes.Tema
import app.trombito.rallycopilot.domain.datos.CapaMapa
import app.trombito.rallycopilot.domain.voz.VelocidadHabla
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.notas.NivelAnticipacion
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Ajustes de conducción en Room (una fila). Sin fila, o con valores desconocidos, valen los por defecto.
 *
 * Migración única del tema (2026-11-08): el predeterminado pasó de Oscuro a Día y noche. Como una fila con `OSCURO` no
 * distingue «por defecto» de «elegido», la primera vez que se lee (hasta que [marca] dice que ya se hizo) esa fila pasa
 * a `SOL`; después, cualquier elección de Joan (también Oscuro) se respeta. Sin fila o con otro tema, solo se marca.
 *
 * Migración única del icono de posición (2.5): el predeterminado pasó de `FLECHA_WRC` a `FLECHA`. `guardar` escribe la
 * fila entera, así que `FLECHA_WRC` en disco no distingue «nunca lo cambió» de «lo eligió»: la primera vez que se lee
 * (hasta que [marca] dice que ya se hizo) esa fila pasa a `FLECHA`. Quien eligió otro icono (`FLECHA`, `COCHE_RALLY`,
 * `CASCO`) lo conserva, y después cualquier elección, también `FLECHA_WRC`, se respeta. Sin fila o con otro icono,
 * solo se marca. Los iconos de 2.5 (11 dibujos): `FLECHA_WRC` ya no es un valor del enum y se lee como `GALONES` (ver
 * `IconoPosicion.desdeCodigo`); lo que se escribe es siempre el nombre nuevo.
 */
class RepositorioAjustesConduccionImpl
    @Inject
    constructor(
        private val dao: AjustesConduccionDao,
        private val marca: MarcaMigracionTema,
    ) : RepositorioAjustesConduccion {
        override val ajustes: Flow<AjustesConduccion> =
            dao
                .observar()
                .map { migrarIcono(migrarTema(it)) }
                .map { it?.aDominio() ?: AjustesConduccion() }
                .distinctUntilChanged()

        private suspend fun migrarTema(fila: AjustesConduccionEntity?): AjustesConduccionEntity? {
            if (marca.hecha()) return fila
            val migrada = fila?.takeIf { it.tema == Tema.OSCURO.name }?.copy(tema = Tema.SOL.name)
            if (migrada != null) dao.guardar(migrada)
            marca.marcar()
            return migrada ?: fila
        }

        private suspend fun migrarIcono(fila: AjustesConduccionEntity?): AjustesConduccionEntity? {
            if (marca.iconoFlechaHecha()) return fila
            val migrada =
                fila?.takeIf { it.icono == IconoPosicion.CODIGO_FLECHA_WRC }?.copy(icono = IconoPosicion.FLECHA.name)
            if (migrada != null) dao.guardar(migrada)
            marca.marcarIconoFlecha()
            return migrada ?: fila
        }

        override suspend fun guardar(ajustes: AjustesConduccion) {
            dao.guardar(ajustes.aEntidad())
        }
    }

internal fun AjustesConduccionEntity.aDominio(): AjustesConduccion {
    val defecto = AjustesConduccion()
    return AjustesConduccion(
        nivelZoom = nivelZoom.coerceIn(AjustesConduccion.NIVEL_MIN, AjustesConduccion.NIVEL_MAX),
        icono = IconoPosicion.desdeCodigo(icono) ?: defecto.icono,
        orientacion = enumOrNull<Orientacion>(orientacion) ?: defecto.orientacion,
        capa = enumOrNull<CapaMapa>(capa) ?: defecto.capa,
        relieve = relieve,
        estiloManiobras = enumOrNull<EstiloManiobras>(estiloManiobras) ?: defecto.estiloManiobras,
        anticipacion = enumOrNull<NivelAnticipacion>(anticipacion) ?: defecto.anticipacion,
        notasSimplificadas = notasSimplificadas,
        modoCopiloto = ModoCopiloto.desdeCodigo(canalesVoz) ?: defecto.modoCopiloto,
        voz = voz?.let { enumOrNull<VozCopiloto>(it) },
        activarConCopiloto = activarConCopiloto,
        volumenVoz = volumenVoz.coerceIn(AjustesConduccion.VOLUMEN_VOZ_MIN, AjustesConduccion.VOLUMEN_VOZ_MAX),
        tema = enumOrNull<Tema>(tema) ?: defecto.tema,
        cronometrar = cronometrar,
        notasGrandes = notasGrandes,
        avisarCruces = avisarCruces,
        avisarSalidasAutopista = avisarSalidasAutopista,
        avisarRotondas = avisarRotondas,
        casa = casaValida(),
        avisarRadares = avisarRadares,
        avisarIncidencias = avisarIncidencias,
        avisarVelocidad = avisarVelocidad,
        velocidadHabla = enumOrNull<VelocidadHabla>(velocidadHabla) ?: defecto.velocidadHabla,
        avisarPuentes = avisarPuentes,
        avisarResaltos = avisarResaltos,
        avisarRasantes = avisarRasantes,
        audioCasco = audioCasco,
        escuchaCascoSiempre = escuchaCascoSiempre,
        trabajo = puntoValido(trabajoLat, trabajoLon),
        tiposAvisoOcultos = tiposDeAviso(tiposAvisoOcultos),
        ocultarRadaresMapa = ocultarRadaresMapa,
        ocultarIncidenciasMapa = ocultarIncidenciasMapa,
        mostrarExploracion = mostrarExploracion,
        tamanoTexto = TamanoTextoConduccion.desdeCodigo(tamanoTextoConduccion) ?: defecto.tamanoTexto,
    )
}

/** La casa guardada, o `null` si falta una de las dos coordenadas o están fuera de rango (copia dañada). */
private fun AjustesConduccionEntity.casaValida(): PuntoGeo? = puntoValido(casaLat, casaLon)

private fun puntoValido(
    latitud: Double?,
    longitud: Double?,
): PuntoGeo? {
    val lat = latitud?.takeIf { it in LAT_RANGO }
    val lon = longitud?.takeIf { it in LON_RANGO }
    return if (lat != null && lon != null) PuntoGeo(lat, lon) else null
}

/** Los tipos de aviso de un texto con códigos separados por comas; lo desconocido o vacío se ignora. */
internal fun tiposDeAviso(texto: String): Set<TipoAviso> =
    texto
        .split(',')
        .mapNotNull { enumOrNull<TipoAviso>(it.trim()) }
        .toSet()

/** Los tipos de aviso como texto estable: códigos en el orden del enum separados por comas (vacío: ninguno). */
internal fun Set<TipoAviso>.codificar(): String = sortedBy { it.ordinal }.joinToString(",") { it.name }

private val LAT_RANGO = -90.0..90.0
private val LON_RANGO = -180.0..180.0

internal fun AjustesConduccion.aEntidad() =
    AjustesConduccionEntity(
        nivelZoom = nivelZoom,
        icono = icono.name,
        orientacion = orientacion.name,
        capa = capa.name,
        relieve = relieve,
        estiloManiobras = estiloManiobras.name,
        anticipacion = anticipacion.name,
        notasSimplificadas = notasSimplificadas,
        canalesVoz = modoCopiloto.codigo(),
        voz = voz?.name,
        activarConCopiloto = activarConCopiloto,
        volumenVoz = volumenVoz,
        tema = tema.name,
        cronometrar = cronometrar,
        notasGrandes = notasGrandes,
        avisarCruces = avisarCruces,
        avisarSalidasAutopista = avisarSalidasAutopista,
        avisarRotondas = avisarRotondas,
        casaLat = casa?.lat,
        casaLon = casa?.lon,
        avisarRadares = avisarRadares,
        avisarIncidencias = avisarIncidencias,
        avisarVelocidad = avisarVelocidad,
        velocidadHabla = velocidadHabla.name,
        avisarPuentes = avisarPuentes,
        avisarResaltos = avisarResaltos,
        avisarRasantes = avisarRasantes,
        audioCasco = audioCasco,
        escuchaCascoSiempre = escuchaCascoSiempre,
        trabajoLat = trabajo?.lat,
        trabajoLon = trabajo?.lon,
        tiposAvisoOcultos = tiposAvisoOcultos.codificar(),
        ocultarRadaresMapa = ocultarRadaresMapa,
        ocultarIncidenciasMapa = ocultarIncidenciasMapa,
        mostrarExploracion = mostrarExploracion,
        tamanoTextoConduccion = tamanoTexto.name,
    )

private inline fun <reified E : Enum<E>> enumOrNull(nombre: String): E? =
    enumValues<E>().firstOrNull {
        it.name ==
            nombre
    }
