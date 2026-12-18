package app.trombito.rallycopilot.data.repeticion.rotulos

import android.graphics.Bitmap

private const val MS_A_KMH = 3.6
private const val METROS_KM = 1_000.0
private const val RELLENO_TARJETA = 0.06f

/**
 * Tarjeta final: kilómetros, tiempo, velocidad media (solo si el usuario enseña la velocidad), récords y fuerzas G
 * máximas, con Trombito y la marca al pie. Sin línea de créditos de datos. Una cuadrícula de dos columnas; las medidas
 * son proporcionales a la caja de la tarjeta, así que sirve igual en vertical y horizontal.
 */
internal class RotuloTarjeta(
    private val p: Pizarra,
    g: GeometriaRotulos,
    private val datos: DatosRotulos,
    private val mascota: Bitmap?,
) {
    private val caja = g.tarjeta
    private val textos = datos.textos.tarjeta
    private val relleno = caja.ancho * RELLENO_TARJETA

    /**
     * Dibuja la tarjeta con la opacidad ya fijada en [Pizarra.alfa]; con [conMarca] lleva Trombito y «Rally Copilot» al
     * pie (la opción de logo). Nada si el viaje no trae resumen.
     */
    fun dibujar(conMarca: Boolean) {
        val r = datos.resumen ?: return
        p.zona.set(caja.izq, caja.arriba, caja.der, caja.abajo)
        p.rectanguloRedondo(p.zona, caja.ancho * 0.03f, Paleta.PANEL_OPACO)
        p.lienzo.drawRect(caja.izq, caja.arriba, caja.der, caja.arriba + caja.alto * 0.012f, p.rellenar(Paleta.ROJO))
        p.buf.limpiar().anadir(textos.titulo)
        p.texto(
            p.buf,
            caja.izq + relleno,
            caja.arriba + caja.alto * 0.15f,
            caja.ancho - 2 * relleno,
            p.letra(p.rotulo, caja.alto * 0.085f, Paleta.AMBAR),
        )
        principales(r)
        if (r.fuerzasG.hayAlguna) fuerzas(r.fuerzasG)
        if (conMarca) pie()
    }

    /** Hasta cuatro cifras en dos columnas: distancia, tiempo, velocidad media y récords. */
    private fun principales(r: ResumenFinal) {
        val ancho = (caja.ancho - 2 * relleno) / 2f
        val alto = caja.alto * 0.21f
        var posicion = 0
        for (cifra in 0 until CIFRAS) {
            if (!escribirCifra(cifra, r)) continue
            val columna = posicion % 2
            val fila = posicion / 2
            val x = caja.izq + relleno + columna * ancho
            val y = caja.arriba + caja.alto * 0.2f + fila * alto
            p.zona.set(x, y, x + ancho - relleno / 2f, y + alto)
            celda(etiquetaDe(cifra), unidadDe(cifra), colorDe(cifra, r))
            posicion++
        }
    }

    /** Deja en `aux` el valor de la cifra [cifra]; falso si no procede (velocidad oculta). */
    private fun escribirCifra(
        cifra: Int,
        r: ResumenFinal,
    ): Boolean {
        val v = p.aux.limpiar()
        when (cifra) {
            CIFRA_DISTANCIA -> {
                v.decimal(r.distanciaM / METROS_KM, 1)
            }

            CIFRA_TIEMPO -> {
                v.tiempo(r.tiempoMs, decimas = false)
            }

            CIFRA_MEDIA -> {
                val media = r.velocidadMediaMs
                if (!datos.estilo.mostrarVelocidad || media == null) return false
                v.entero(Math.round(media * MS_A_KMH))
            }

            else -> {
                v.entero(r.records.toLong())
            }
        }
        return true
    }

    private fun etiquetaDe(cifra: Int): String =
        when (cifra) {
            CIFRA_DISTANCIA -> textos.distancia
            CIFRA_TIEMPO -> textos.tiempo
            CIFRA_MEDIA -> textos.velocidadMedia
            else -> textos.records
        }

    private fun unidadDe(cifra: Int): String? =
        when (cifra) {
            CIFRA_DISTANCIA -> datos.textos.unidadKm
            CIFRA_MEDIA -> datos.textos.unidadKmh
            else -> null
        }

    private fun colorDe(
        cifra: Int,
        r: ResumenFinal,
    ): Int = if (cifra == CIFRA_RECORDS && r.records > 0) Paleta.AMBAR else Paleta.TEXTO

    /** Una cifra: etiqueta pequeña arriba y valor (de `aux`) grande debajo, dentro de `zona`. */
    private fun celda(
        etiqueta: String,
        unidad: String?,
        color: Int,
    ) {
        val x = p.zona.left
        val ancho = p.zona.width()
        val alto = p.zona.height()
        p.buf.limpiar().anadir(etiqueta)
        p.texto(p.buf, x, p.zona.top + alto * 0.26f, ancho, p.letra(p.etiqueta, alto * 0.17f, Paleta.TEXTO_SECUNDARIO))
        p.letra(p.cifra, alto * 0.5f, color)
        val base = p.zona.bottom - alto * 0.16f
        if (unidad == null) {
            p.texto(p.aux, x, base, ancho, p.cifra)
        } else {
            p.letra(p.etiqueta, alto * 0.2f, Paleta.TEXTO_SECUNDARIO)
            p.valorConUnidad(p.aux, unidad, x, base, ancho)
        }
    }

    /** Fuerzas G máximas: título pequeño y hasta tres columnas (curva, frenada, aceleración). */
    private fun fuerzas(g: FuerzasG) {
        val y = caja.arriba + caja.alto * 0.2f + caja.alto * 0.44f
        p.buf.limpiar().anadir(textos.fuerzasG)
        p.texto(
            p.buf,
            caja.izq + relleno,
            y,
            caja.ancho - 2 * relleno,
            p.letra(p.etiqueta, caja.alto * 0.035f, Paleta.AMBAR),
        )
        val ancho = (caja.ancho - 2 * relleno) / 3f
        var columna = 0
        for (i in 0 until FUERZAS) {
            val valor =
                when (i) {
                    0 -> g.curva
                    1 -> g.frenada
                    else -> g.aceleracion
                } ?: continue
            val x = caja.izq + relleno + columna * ancho
            p.aux.limpiar().decimal(valor, 2)
            p.zona.set(x, y + caja.alto * 0.015f, x + ancho - relleno / 2f, y + caja.alto * 0.015f + caja.alto * 0.17f)
            celda(
                when (i) {
                    0 -> textos.gCurva
                    1 -> textos.gFrenada
                    else -> textos.gAceleracion
                },
                datos.textos.unidadG,
                Paleta.TEXTO,
            )
            columna++
        }
    }

    /** Pie: la marca a la izquierda y Trombito a la derecha. */
    private fun pie() {
        val lado = caja.alto * 0.11f
        val y = caja.abajo - relleno / 2f
        p.buf.limpiar().anadir(datos.textos.marca)
        p.texto(
            p.buf,
            caja.izq + relleno,
            y - lado * 0.25f,
            caja.ancho * 0.6f,
            p.letra(p.rotulo, lado * 0.5f, Paleta.TEXTO_SECUNDARIO),
        )
        if (mascota != null) {
            p.zona.set(caja.der - relleno - lado, y - lado, caja.der - relleno, y)
            p.lienzo.drawBitmap(mascota, null, p.zona, p.conOpacidad(1f))
        }
    }

    private companion object {
        const val CIFRAS = 4
        const val FUERZAS = 3
        const val CIFRA_DISTANCIA = 0
        const val CIFRA_TIEMPO = 1
        const val CIFRA_MEDIA = 2
        const val CIFRA_RECORDS = 3
    }
}
