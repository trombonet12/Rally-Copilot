package app.trombito.rallycopilot.di

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import app.trombito.rallycopilot.data.audio.RutaAudio
import app.trombito.rallycopilot.data.comunidad.GestorIdentidad
import app.trombito.rallycopilot.data.comunidad.nostr.AbridorRelay
import app.trombito.rallycopilot.data.comunidad.nostr.FuenteRelays
import app.trombito.rallycopilot.data.comunidad.radio.AjustesRadio
import app.trombito.rallycopilot.data.comunidad.radio.AjustesRadioPreferencias
import app.trombito.rallycopilot.data.comunidad.radio.DecodificadorAac
import app.trombito.rallycopilot.data.comunidad.radio.FuenteMiembro
import app.trombito.rallycopilot.data.comunidad.radio.FuenteMiembroGestor
import app.trombito.rallycopilot.data.comunidad.radio.GrabadorMediaRecorder
import app.trombito.rallycopilot.data.comunidad.radio.GrabadorNota
import app.trombito.rallycopilot.data.comunidad.radio.RadioGrupoImpl
import app.trombito.rallycopilot.data.comunidad.radio.SalidaRadio
import app.trombito.rallycopilot.data.comunidad.radio.SalidaRadioAndroid
import app.trombito.rallycopilot.data.escucha.PausaMicrofono
import app.trombito.rallycopilot.data.escucha.PuertoMicrofono
import app.trombito.rallycopilot.data.escucha.ReproductorTic
import app.trombito.rallycopilot.data.voz.GestorFocoAudio
import app.trombito.rallycopilot.data.voz.ReproductorPcm
import app.trombito.rallycopilot.domain.comunidad.PreferenciasRadio
import app.trombito.rallycopilot.domain.comunidad.RadioGrupo
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.SesionVivo
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.voz.Locutor
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton

/** La UI de Ajustes ve las preferencias de la radio por la interfaz de dominio, sin conocer `data`. */
@Module
@InstallIn(SingletonComponent::class)
interface RadioEnlaces {
    @Binds
    fun preferenciasRadio(ajustes: AjustesRadio): PreferenciasRadio
}

/**
 * La radio del grupo (H47): grabación AAC con `MediaRecorder`, reproducción por la ruta de audio del copiloto
 * (altavoz o canal SCO del casco) con su propio foco de audio, y el reparto del micrófono con la escucha de «Copiloto».
 */
@Module
@InstallIn(SingletonComponent::class)
object RadioModule {
    @Provides
    @Singleton
    fun puertoMicrofono(pausa: PausaMicrofono): PuertoMicrofono = pausa

    @Provides
    @Singleton
    fun grabadorNota(
        @ApplicationContext contexto: Context,
        ruta: RutaAudio,
    ): GrabadorNota =
        GrabadorMediaRecorder(
            contexto = contexto,
            ruta = ruta,
            permiso = { tienePermisoMicrofono(contexto) },
            reloj = SystemClock::elapsedRealtime,
        )

    /** Ajustes de la radio (efecto walkie): la UI los lee y cambia por la interfaz [AjustesRadio]. */
    @Provides
    @Singleton
    fun ajustesRadio(
        @ApplicationContext contexto: Context,
        @ApplicationScope ambito: CoroutineScope,
        @DispatcherIo dispatcher: CoroutineDispatcher,
    ): AjustesRadio = AjustesRadioPreferencias(contexto, ambito, dispatcher)

    /** Foco propio (el del copiloto es compartido): la nota y el copiloto no se sueltan el foco el uno al otro. */
    @Provides
    @Singleton
    fun salidaRadio(
        @ApplicationContext contexto: Context,
        ruta: RutaAudio,
        reproductor: ReproductorPcm,
        ajustes: AjustesRadio,
        @DispatcherIo dispatcher: CoroutineDispatcher,
    ): SalidaRadio =
        SalidaRadioAndroid(
            decodificador = DecodificadorAac(),
            reproductor = reproductor,
            foco = GestorFocoAudio(contexto, ruta),
            dispatcher = dispatcher,
            efectoWalkie = { ajustes.efectoWalkie.value },
        )

    @Provides
    @Singleton
    fun fuenteMiembro(
        gestor: GestorIdentidad,
        @DispatcherIo dispatcher: CoroutineDispatcher,
    ): FuenteMiembro = FuenteMiembroGestor(gestor, dispatcher)

    @Provides
    @Singleton
    @Suppress("LongParameterList") // proveedor de Hilt: cada colaborador llega inyectado
    fun radioGrupo(
        sesion: SesionVivo,
        relays: FuenteRelays,
        abridor: AbridorRelay,
        miembro: FuenteMiembro,
        grabador: GrabadorNota,
        microfono: PuertoMicrofono,
        salida: SalidaRadio,
        locutor: Locutor,
        ruta: RutaAudio,
        registro: RegistroDiagnostico,
        comunidad: RepositorioComunidad,
        @ApplicationScope ambito: CoroutineScope,
        @DispatcherIo dispatcher: CoroutineDispatcher,
    ): RadioGrupo =
        RadioGrupoImpl(
            sesion = sesion,
            relays = relays,
            abridor = abridor,
            miembro = miembro,
            grabador = grabador,
            microfono = microfono,
            salida = salida,
            copilotoHablando = locutor.hablando,
            ambito = ambito,
            dispatcherIo = dispatcher,
            senalInicio = ReproductorTic(ruta)::sonar,
            registro = registro,
            bloqueados = comunidad.bloqueados,
        )

    private fun tienePermisoMicrofono(contexto: Context): Boolean =
        ContextCompat.checkSelfPermission(contexto, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
}
