package app.trombito.rallycopilot.motor.geo

/**
 * Relieve: altura del terreno (metros sobre el nivel del mar) en un punto, o `null` si no hay dato allí.
 * La implementan el muestreador de DEM (`motor/teselas`) y los dobles de test; la consume el guion de la repetición 3D.
 */
fun interface FuenteAltura {
    fun altura(
        lat: Double,
        lon: Double,
    ): Double?
}
