package app.trombito.rallycopilot.domain.repeticion

/**
 * Las pistas de música CC0 que se pueden poner a la repetición. [id] es lo que viaja en
 * `OpcionesRepeticion.musicaId` (null = sin música) y el recurso empaquetado se llama `R.raw.musica_<id>`. Título,
 * autor y enlace de cada una están en `strings_repeticion.xml` y salen en Ajustes > Acerca de.
 */
enum class PistaMusica(
    val id: String,
) {
    WAR_AROUND_US("war_around_us"),
    FLUX_ROCKER("flux_rocker"),
    HEROIC_CHARGE("heroic_charge"),
    ;

    companion object {
        fun deId(id: String?): PistaMusica? = entries.firstOrNull { it.id == id }
    }
}
