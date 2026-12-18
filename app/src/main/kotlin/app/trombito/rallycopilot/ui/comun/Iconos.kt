package app.trombito.rallycopilot.ui.comun

import androidx.compose.ui.graphics.vector.ImageVector

// Iconos propios de la interfaz (sistema de iconos 2.5): trazo de 2 sobre rejilla de 24, extremos redondos, contorno
// por defecto. Un solo icono por significado; el color lo pone quien lo pinta (tint). Dibujos de la maqueta aprobada.

/**
 * Catálogo de iconos de la interfaz. Los de mapa, avisos, notas y canales de voz son drawables (`ic_alerta_*`,
 * `ic_nota_*`, `ic_modo_*`); los trofeos y las maniobras tienen su propio origen.
 */
object Iconos {
    /** Velocímetro: la velocidad (aviso de exceso, límite, velocidad media). */
    val Velocimetro: ImageVector by lazy {
        iconoTrazo("Velocimetro", grosor = 2.5f) {
            linea("M5.64 18.36A9 9 0 1 1 18.36 18.36M12 12l4-4.5")
            macizo("M10.6 12a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z")
        }
    }

    /** Altavoz con ondas: el volumen del copiloto. */
    val Volumen: ImageVector by lazy {
        iconoTrazo("Volumen") {
            linea("M4 9.5v5h3.5L12 19V5L7.5 9.5zM15.5 9a4 4 0 0 1 0 6M18 6.5a8 8 0 0 1 0 11")
        }
    }

    /** Auricular: la salida de audio. */
    val Auricular: ImageVector by lazy {
        iconoTrazo("Auricular") {
            linea("M4 14v-2a8 8 0 0 1 16 0v2M4 14h3v6H5a1 1 0 0 1-1-1zM20 14h-3v6h2a1 1 0 0 0 1-1z")
        }
    }

    /** Walkie: la radio del grupo. */
    val Radio: ImageVector by lazy {
        iconoTrazo("Radio") {
            linea(
                "M8 8h8a1 1 0 0 1 1 1v11a1 1 0 0 1-1 1H8a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1zM10 8V3M10 12h4M10.5 16.5" +
                    "a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0z",
            )
        }
    }

    /** Tres líneas: la hoja de notas. */
    val Notas: ImageVector by lazy {
        iconoTrazo("Notas") {
            linea("M4 6h16M4 12h16M4 18h10")
        }
    }

    /** Nota grande sobre dos pequeñas: el modo roadbook de notas enormes. */
    val NotasGrandes: ImageVector by lazy {
        iconoTrazo("NotasGrandes") {
            linea("M3 4h18v10H3zM3 17.5h7.5V21H3zM13.5 17.5H21V21h-7.5z")
        }
    }

    /** Bifurcación: «buscando camino». */
    val Explorar: ImageVector by lazy {
        iconoTrazo("Explorar") {
            linea("M12 21v-7M12 14L6 8V4M12 14l6-6V4M3.5 6.5L6 4l2.5 2.5M15.5 6.5L18 4l2.5 2.5")
        }
    }

    /** Mira: centrar el mapa en mi ubicación. */
    val MiUbicacion: ImageVector by lazy {
        iconoTrazo("MiUbicacion") {
            linea("M5.5 12a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0z")
            macizo("M10 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z")
            linea("M12 2v3.5M12 18.5V22M2 12h3.5M18.5 12H22")
        }
    }

    /** Capas apiladas: el selector de capas. */
    val Capas: ImageVector by lazy {
        iconoTrazo("Capas") {
            linea("M12 3.5l9 5-9 5-9-5zM3 13l9 5 9-5")
        }
    }

    /** Mapa plegado: la capa de mapa. */
    val Mapa: ImageVector by lazy {
        iconoTrazo("Mapa") {
            linea("M3 6.5l6-2.5 6 2.5 6-2.5v13.5l-6 2.5-6-2.5-6 2.5zM9 4v13.5M15 6.5V20")
        }
    }

    /** Satélite con paneles solares: la capa de satélite. */
    val Satelite: ImageVector by lazy {
        iconoTrazo("Satelite") {
            linea(
                "M12 8.5l3.5 3.5-3.5 3.5L8.5 12zM3 7l4-4 3 3-4 4zM14 18l4-4 3 3-4 4zM8 8l2.2 2.2M13.8 13.8L16 16" +
                    "M15.5 5a4.5 4.5 0 0 1 3.5 3.5",
            )
        }
    }

    /** Montañas: la capa de relieve. */
    val Relieve: ImageVector by lazy {
        iconoTrazo("Relieve") {
            linea("M2.5 19l6.5-11 4 6.5 2.5-3.5 6 8z")
        }
    }

    /** Llama: la capa de calor de las carreteras conducidas. */
    val Calor: ImageVector by lazy {
        iconoTrazo("Calor") {
            linea("M12 3c1 4 5 5.5 5 10.5a5 5 0 0 1-10 0c0-2 1-3.5 2-4.5.5 1.5 1 2 2 2.5-.5-3 0-6 1-8.5z")
        }
    }

    /** Flecha de navegación: rumbo arriba. */
    val Rumbo: ImageVector by lazy {
        iconoTrazo("Rumbo") {
            linea("M12 3l7 17-7-3.5L5 20z")
        }
    }

    /** Brújula: norte arriba. */
    val Brujula: ImageVector by lazy {
        iconoTrazo("Brujula") {
            linea("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0zM15.5 8.5l-2 5-5 2 2-5z")
        }
    }

    /** Lupa: buscar. */
    val Lupa: ImageVector by lazy {
        iconoTrazo("Lupa") {
            linea("M4 10.5a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0zM15.5 15.5L21 21")
        }
    }

    /** Pin: un lugar o destino. */
    val Lugar: ImageVector by lazy {
        iconoTrazo("Lugar") {
            linea(
                "M12 21.5s7-6.2 7-12a7 7 0 0 0-14 0c0 5.8 7 12 7 12zM9.5 9.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0" +
                    "z",
            )
        }
    }

    /** Pin con un más: añadir parada. */
    val AnadirLugar: ImageVector by lazy {
        iconoTrazo("AnadirLugar") {
            linea("M12 21.5s7-6.2 7-12a7 7 0 0 0-14 0c0 5.8 7 12 7 12zM12 6.5v6M9 9.5h6")
        }
    }

    /** Casa. */
    val Casa: ImageVector by lazy {
        iconoTrazo("Casa") {
            linea("M3 11.5L12 4l9 7.5M5.5 10v10h13V10M10 20v-5h4v5")
        }
    }

    /** Maletín: el trabajo. */
    val Trabajo: ImageVector by lazy {
        iconoTrazo("Trabajo") {
            linea(
                "M4 8h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1zM9 8V5.5a1 1 0 0 1 1-1h4" +
                    "a1 1 0 0 1 1 1V8M3 13h18",
            )
        }
    }

    /** Rayo: la ruta más rápida. */
    val Rayo: ImageVector by lazy {
        iconoTrazo("Rayo") {
            linea("M13 2.5L5 14h6l-1 7.5L18 10h-6z")
        }
    }

    /** Carretera con una curva suave: la ruta equilibrada. */
    val CurvasSuaves: ImageVector by lazy {
        iconoTrazo("CurvasSuaves") {
            linea("M9 21c0-6 6-6 6-18")
        }
    }

    /** Carretera con curvas: la ruta sinuosa. */
    val Curvas: ImageVector by lazy {
        iconoTrazo("Curvas") {
            linea("M8 21c0-5 8-4 8-9s-8-4-8-9")
        }
    }

    /** Línea quebrada con nodos: dibujar una ruta. */
    val Dibujar: ImageVector by lazy {
        iconoTrazo("Dibujar") {
            linea(
                "M3 18a2 2 0 1 0 4 0a2 2 0 1 0 -4 0zM8 9a2 2 0 1 0 4 0a2 2 0 1 0 -4 0zM13 14a2 2 0 1 0 4 0" +
                    "a2 2 0 1 0 -4 0zM18 6a2 2 0 1 0 4 0a2 2 0 1 0 -4 0zM6 16.2l3-5.4M11.5 10.5l2 2M16.3 12.5l2.6-4.8",
            )
        }
    }

    /** Flechas en círculo: recalculando la ruta. */
    val Recalcular: ImageVector by lazy {
        iconoTrazo("Recalcular") {
            linea("M20 12a8 8 0 0 1-14 5.3M4 12a8 8 0 0 1 14-5.3M18.5 2.7V7h-4.3M5.5 21.3V17h4.3")
        }
    }

    /** Bandera ondeando: la salida del tramo y «Salir juntos». */
    val BanderaSalida: ImageVector by lazy {
        iconoTrazo("BanderaSalida") {
            linea("M5 21.5V3M5 4c3-1.5 5 1.5 8 0s4-.5 6 0v8.5c-2-.5-3-1.5-6 0s-5-1.5-8 0")
        }
    }

    /** Bandera a cuadros: la meta, terminar el tramo. */
    val Bandera: ImageVector by lazy {
        iconoTrazo("Bandera") {
            linea("M5 21.5V3M5 4h14v9H5")
            macizo("M5 4h4.67v4.5H5zM14.33 4H19v4.5h-4.67zM9.67 8.5h4.66V13H9.67z")
        }
    }

    /** Semáforo de salida en horizontal: la cuenta atrás de la salida manual. */
    val Semaforo: ImageVector by lazy {
        iconoTrazo("Semaforo") {
            linea("M6 8h12a4 4 0 0 1 0 8H6a4 4 0 0 1 0-8z")
            macizo(
                "M5.4 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0zM10.4 12a1.6 1.6 0 1 0 3.2 0" +
                    "a1.6 1.6 0 1 0 -3.2 0zM15.4 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0z",
            )
        }
    }

    /** Cronómetro: el tiempo del tramo. */
    val Cronometro: ImageVector by lazy {
        iconoTrazo("Cronometro") {
            linea("M4.5 13.5a7.5 7.5 0 1 0 15 0a7.5 7.5 0 1 0 -15 0zM12 13.5v-4M9.5 2.5h5M12 2.5V6M18.2 6.8l1.3-1.3")
        }
    }

    /** Reloj: hora de llegada y datos antiguos. */
    val Reloj: ImageVector by lazy {
        iconoTrazo("Reloj") {
            linea("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0zM12 7v5l3.5 2.5")
        }
    }

    /** Regla: la distancia en kilómetros. */
    val Regla: ImageVector by lazy {
        iconoTrazo("Regla") {
            linea("M3 8h18v8H3zM7 8v3M12 8v4M17 8v3")
        }
    }

    /** Línea con picos: ver el análisis. */
    val Grafico: ImageVector by lazy {
        iconoTrazo("Grafico") {
            linea("M3 17l6-6 4 4 8-9M16.5 6H21v4.5")
        }
    }

    /** Flechas en bucle: las pasadas por una carretera. */
    val Repetir: ImageVector by lazy {
        iconoTrazo("Repetir") {
            linea("M17 3l3 3-3 3M4 11V9a3 3 0 0 1 3-3h13M7 21l-3-3 3-3M20 13v2a3 3 0 0 1-3 3H4")
        }
    }

    /** Estrella llena: favorito (el relleno significa activado). */
    val Estrella: ImageVector by lazy {
        iconoTrazo("Estrella") {
            lleno("M12 3l2.7 5.8 6.3.7-4.7 4.3 1.3 6.2L12 17l-5.6 3 1.3-6.2L3 9.5l6.3-.7z")
        }
    }

    /** Estrella con borde: no favorito. */
    val EstrellaVacia: ImageVector by lazy {
        iconoTrazo("EstrellaVacia") {
            linea("M12 3l2.7 5.8 6.3.7-4.7 4.3 1.3 6.2L12 17l-5.6 3 1.3-6.2L3 9.5l6.3-.7z")
        }
    }

    /** Doble galón hacia delante: aceleración. */
    val Aceleracion: ImageVector by lazy {
        iconoTrazo("Aceleracion") {
            linea("M6 12l6-6 6 6M6 18l6-6 6 6")
        }
    }

    /** Doble galón hacia atrás: frenada. */
    val Frenada: ImageVector by lazy {
        iconoTrazo("Frenada") {
            linea("M6 6l6 6 6-6M6 12l6 6 6-6")
        }
    }

    /** Dos caminos que se unen en uno: fusionar con la siguiente. */
    val Fusionar: ImageVector by lazy {
        iconoTrazo("Fusionar") {
            linea("M6 20l6-7V4M18 20l-6-7M8.5 7.5L12 4l3.5 3.5")
        }
    }

    /** Un camino que se parte en dos: dividir. */
    val Dividir: ImageVector by lazy {
        iconoTrazo("Dividir") {
            linea("M12 20v-7L6 6M12 13l6-7M6 10V6h4M18 10V6h-4")
        }
    }

    /** Flecha a la izquierda: atrás. */
    val Atras: ImageVector by lazy {
        iconoTrazo("Atras") {
            linea("M20 12H4M10 6l-6 6 6 6")
        }
    }

    /** Aspa: cerrar. */
    val Cerrar: ImageVector by lazy {
        iconoTrazo("Cerrar") {
            linea("M6 6l12 12M18 6L6 18")
        }
    }

    /** Chevron a la derecha: una fila que abre otra pantalla. */
    val Siguiente: ImageVector by lazy {
        iconoTrazo("Siguiente") {
            linea("M9 6l6 6-6 6")
        }
    }

    /** Flecha a la derecha: el botón «IR». */
    val FlechaDerecha: ImageVector by lazy {
        iconoTrazo("FlechaDerecha") {
            linea("M4 12h16M14 6l6 6-6 6")
        }
    }

    /** Flecha hacia arriba. */
    val FlechaArriba: ImageVector by lazy {
        iconoTrazo("FlechaArriba") {
            linea("M12 20V4M6 10l6-6 6 6")
        }
    }

    /** Flecha hacia abajo. */
    val FlechaAbajo: ImageVector by lazy {
        iconoTrazo("FlechaAbajo") {
            linea("M12 4v16M6 14l6 6 6-6")
        }
    }

    /** Chevron hacia abajo: desplegar. */
    val ExpandirMas: ImageVector by lazy {
        iconoTrazo("ExpandirMas") {
            linea("M6 9l6 6 6-6")
        }
    }

    /** Chevron hacia arriba: plegar. */
    val ExpandirMenos: ImageVector by lazy {
        iconoTrazo("ExpandirMenos") {
            linea("M6 15l6-6 6 6")
        }
    }

    /** Signo más. */
    val Mas: ImageVector by lazy {
        iconoTrazo("Mas") {
            linea("M12 5v14M5 12h14")
        }
    }

    /** Signo menos. */
    val Menos: ImageVector by lazy {
        iconoTrazo("Menos") {
            linea("M5 12h14")
        }
    }

    /** Marca de verificación: guardar o confirmar. */
    val Hecho: ImageVector by lazy {
        iconoTrazo("Hecho") {
            linea("M4.5 12.5l5 5L19.5 7")
        }
    }

    /** Flecha curva hacia atrás: deshacer. */
    val Deshacer: ImageVector by lazy {
        iconoTrazo("Deshacer") {
            linea("M4 9h10a5.5 5.5 0 0 1 0 11H8M8 5L4 9l4 4")
        }
    }

    /** Lápiz: editar. */
    val Editar: ImageVector by lazy {
        iconoTrazo("Editar") {
            linea("M4 20l1-4.5L16.5 4 20 7.5 8.5 19zM14 6.5l3.5 3.5")
        }
    }

    /** Papelera: borrar. */
    val Borrar: ImageVector by lazy {
        iconoTrazo("Borrar") {
            linea("M4 7h16M9 7V4.5h6V7M6.5 7l1 13h9l1-13M10 11v5.5M14 11v5.5")
        }
    }

    /** Tres nodos unidos: compartir. */
    val Compartir: ImageVector by lazy {
        iconoTrazo("Compartir") {
            linea(
                "M15.5 5.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM3.5 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z" +
                    "M15.5 18.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM8.2 10.8l7.6-4.1M8.2 13.2l7.6 4.1",
            )
        }
    }

    /** Flecha hacia una bandeja: descargar o guardar. */
    val Descarga: ImageVector by lazy {
        iconoTrazo("Descarga") {
            linea("M12 4v11M7 10.5l5 5 5-5M5 20h14")
        }
    }

    /** Documento con flecha hacia arriba: importar un archivo. */
    val Importar: ImageVector by lazy {
        iconoTrazo("Importar") {
            linea(
                "M6 3h8l5 5v12a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1zM14 3v5h5M12 18v-6M9.5 14.2" +
                    "l2.5-2.5 2.5 2.5",
            )
        }
    }

    /** Eslabones: enlace de invitación. */
    val Enlace: ImageVector by lazy {
        iconoTrazo("Enlace") {
            linea(
                "M10 14a4 4 0 0 0 5.7 0l3-3A4 4 0 0 0 13 5.3l-1.2 1.2M14 10a4 4 0 0 0-5.7 0l-3 3" +
                    "a4 4 0 0 0 5.7 5.7l1.2-1.2",
            )
        }
    }

    /** Puerta con flecha: salir del grupo. */
    val Salir: ImageVector by lazy {
        iconoTrazo("Salir") {
            linea("M10 4H6a1 1 0 0 0-1 1v14a1 1 0 0 0 1 1h4M10 12h10M16 8l4 4-4 4")
        }
    }

    /** Candado: lo privado. */
    val Candado: ImageVector by lazy {
        iconoTrazo("Candado") {
            linea(
                "M6 11h12a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-8a1 1 0 0 1 1-1zM8 11V7.5a4 4 0 0 1 8 0" +
                    "V11",
            )
        }
    }

    /** Círculo con barra diagonal: bloquear a un miembro. */
    val Bloquear: ImageVector by lazy {
        iconoTrazo("Bloquear") {
            linea("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0zM5.6 5.6l12.8 12.8")
        }
    }

    /** Tres deslizadores: ajustes rápidos. */
    val Deslizadores: ImageVector by lazy {
        iconoTrazo("Deslizadores") {
            linea(
                "M4 6h9M17 6h3M13 6a2 2 0 1 0 4 0a2 2 0 1 0 -4 0zM4 12h3M11 12h9M7 12a2 2 0 1 0 4 0" +
                    "a2 2 0 1 0 -4 0zM4 18h9M17 18h3M13 18a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z",
            )
        }
    }

    /** Interrogación: ayuda. */
    val Ayuda: ImageVector by lazy {
        iconoTrazo("Ayuda") {
            linea("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0zM9.5 9.5a2.5 2.5 0 1 1 3.7 2.2c-.8.5-1.2 1-1.2 1.8")
            macizo("M10.9 16.8a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0z")
        }
    }

    /** Información. */
    val Informacion: ImageVector by lazy {
        iconoTrazo("Informacion") {
            linea("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0zM12 11v6")
            macizo("M10.8 7.6a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z")
        }
    }

    /** Triángulo de play: empezar la ruta o reproducir. */
    val Empezar: ImageVector by lazy {
        iconoTrazo("Empezar") {
            linea("M8 5v14l11-7z")
        }
    }

    /** Dos barras: pausar. */
    val Pausa: ImageVector by lazy {
        iconoTrazo("Pausa") {
            linea("M8 5v14M16 5v14")
        }
    }

    /** Un cuadrado: parar. */
    val Parar: ImageVector by lazy {
        iconoTrazo("Parar") {
            linea("M7 7h10v10H7z")
        }
    }

    /** Busto: el piloto, el perfil. */
    val Piloto: ImageVector by lazy {
        iconoTrazo("Piloto") {
            linea("M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0zM4 21a8 8 0 0 1 16 0")
        }
    }

    /** Varias personas: el grupo. */
    val Grupo: ImageVector by lazy {
        iconoTrazo("Grupo") {
            linea(
                "M5.5 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0zM2.5 20a6.5 6.5 0 0 1 13 0M16 4.8" +
                    "a3.5 3.5 0 0 1 0 6.4M18.5 14.2a6.5 6.5 0 0 1 3 5.8",
            )
        }
    }

    /** Código QR. */
    val Qr: ImageVector by lazy {
        iconoTrazo("Qr") {
            linea("M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14v2.5h2.5M20 14v6h-3M14 20h.01")
        }
    }

    /** Cámara: escanear un QR. */
    val Camara: ImageVector by lazy {
        iconoTrazo("Camara") {
            linea(
                "M4 8h3.5L9 5.5h6L16.5 8H20a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1zM8.5 13" +
                    "a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0z",
            )
        }
    }

    /** Tres arcos y un punto: Wi-Fi. */
    val Wifi: ImageVector by lazy {
        iconoTrazo("Wifi") {
            linea("M2.5 9a14 14 0 0 1 19 0M5.5 12.5a9.5 9.5 0 0 1 13 0M8.5 16a5 5 0 0 1 7 0")
            macizo("M10.7 19.5a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z")
        }
    }

    /** Claqueta de cine: la repetición en vídeo. */
    val Claqueta: ImageVector by lazy {
        iconoTrazo("Claqueta") {
            linea("M3.5 10h17v9.5a1 1 0 0 1-1 1h-15a1 1 0 0 1-1-1zM3.5 10V6h17v4M8 6l-2 4M13 6l-2 4M18 6l-2 4")
        }
    }

    /** Nota musical. */
    val Musica: ImageVector by lazy {
        iconoTrazo("Musica") {
            linea(
                "M9 18V5l10-2v13M4 18a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM14 16a2.5 2.5 0 1 0 5 0" +
                    "a2.5 2.5 0 1 0 -5 0z",
            )
        }
    }

    /** Tijeras: recortar. */
    val Tijeras: ImageVector by lazy {
        iconoTrazo("Tijeras") {
            linea(
                "M3.5 6.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM3.5 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z" +
                    "M8 8l12 10M8 16L20 6",
            )
        }
    }

    /** Vídeo en vertical. */
    val Vertical: ImageVector by lazy {
        iconoTrazo("Vertical") {
            linea("M8 3h8a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H8a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z")
        }
    }

    /** Vídeo en horizontal. */
    val Horizontal: ImageVector by lazy {
        iconoTrazo("Horizontal") {
            linea("M4 7h16a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1z")
        }
    }

    /** Sol: tema claro. */
    val TemaClaro: ImageVector by lazy {
        iconoTrazo("TemaClaro") {
            linea(
                "M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0zM12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4" +
                    "M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4",
            )
        }
    }

    /** Luna: tema oscuro. */
    val TemaOscuro: ImageVector by lazy {
        iconoTrazo("TemaOscuro") {
            linea("M20 14.5A8.5 8.5 0 1 1 9.5 4 6.5 6.5 0 0 0 20 14.5z")
        }
    }

    /** Móvil: tema del sistema. */
    val TemaSistema: ImageVector by lazy {
        iconoTrazo("TemaSistema") {
            linea("M8 2.5h8a1 1 0 0 1 1 1v17a1 1 0 0 1-1 1H8a1 1 0 0 1-1-1v-17a1 1 0 0 1 1-1zM10.5 18.5h3")
        }
    }

    /** Disco con la mitad llena: día y noche según el sol. */
    val TemaSol: ImageVector by lazy {
        iconoTrazo("TemaSol") {
            linea("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z")
            macizo("M12 3a9 9 0 0 1 0 18z")
        }
    }

    /** Medio sol sobre el horizonte con una flecha hacia arriba. */
    val Amanecer: ImageVector by lazy {
        iconoTrazo("Amanecer") {
            linea("M3 19h18M6.5 19a5.5 5.5 0 0 1 11 0M12 10V3.5M9 6.5l3-3 3 3")
        }
    }

    /** Medio sol sobre el horizonte con una flecha hacia abajo. */
    val Atardecer: ImageVector by lazy {
        iconoTrazo("Atardecer") {
            linea("M3 19h18M6.5 19a5.5 5.5 0 0 1 11 0M12 3.5V10M9 7l3 3 3-3")
        }
    }

    /** Micrófono: escuchar y órdenes de voz. */
    val Microfono: ImageVector by lazy {
        iconoTrazo("Microfono") {
            linea("M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM6 11a6 6 0 0 0 12 0M12 17v4M9 21h6")
        }
    }

    /** Un giro: indicaciones de ruta, «Ir aquí» y órdenes de navegación. */
    val Direcciones: ImageVector by lazy {
        iconoTrazo("Direcciones") {
            linea("M7 20v-7a3 3 0 0 1 3-3h8M14.5 6l4 4-4 4")
        }
    }

    /** Dos triángulos en contorno: voz a velocidad rápida (▶▶). */
    val AvanceRapido: ImageVector by lazy { iconoTrazo("AvanceRapido") { linea("M4 6l7 6-7 6zM13 6l7 6-7 6z") } }
}
