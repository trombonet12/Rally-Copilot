package app.trombito.rallycopilot.domain.repeticion

/**
 * Las pistas de música (CC BY 4.0, con atribución) que se pueden poner a la repetición. [id] es lo que viaja en
 * `OpcionesRepeticion.musicaId` (null = sin música) y el recurso empaquetado se llama `R.raw.musica_<id>`. Título,
 * atribución y enlace de cada una están en `strings_repeticion.xml` y salen en Ajustes > Acerca de.
 */
enum class PistaMusica(
    val id: String,
) {
    EXHILARATE("exhilarate"),
    READY_AIM_FIRE("ready_aim_fire"),
    BLOWN_AWAY("blown_away"),
    EIGHTIES_ACTION("eighties_action"),
    NEOLITH("neolith"),
    ARPANAUTS("arpanauts"),
    ;

    companion object {
        fun deId(id: String?): PistaMusica? = entries.firstOrNull { it.id == id }
    }
}
