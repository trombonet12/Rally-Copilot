package app.trombito.rallycopilot.data.repeticion.rotulos

import android.graphics.Paint
import app.trombito.rallycopilot.domain.carreteras.TipoPlaca
import app.trombito.rallycopilot.domain.carreteras.tipoPlaca
import app.trombito.rallycopilot.motor.repeticion.Destacado
import app.trombito.rallycopilot.motor.repeticion.EstadoRotulos
import app.trombito.rallycopilot.motor.repeticion.EstadoTramo
import app.trombito.rallycopilot.motor.repeticion.TipoDestacado

private const val ENTRADA_MS = 450f
private const val MS_A_KMH = 3.6
private const val DECIMA_MS = 100L

/** Colores de la bolita de cada grado de la nota (1 = la más cerrada, 6 = casi recta). */
private val COLORES_GRADO =
    intArrayOf(
        Paleta.ROJO_DELTA,
        0xFFFF9F43.toInt(),
        Paleta.AVISO,
        0xFFE2E85C.toInt(),
        0xFFA6E06B.toInt(),
        Paleta.VERDE,
    )

/**
 * Los rótulos de conducción de § 1.3: crono, delta, tramo (nombre, placa de carretera, sector), velocidad, nota de
 * pacenote y la placa del momento destacado. Cada uno es una placa inclinada de retransmisión con acento rojo.
 */
@Suppress("TooManyFunctions")
internal class RotulosJuego(
    private val p: Pizarra,
    private val g: GeometriaRotulos,
    private val datos: DatosRotulos,
) {
    private val textos = datos.textos
    private val tramos = Array(datos.tramos.size) { TramoPreparado(datos.tramos[it]) }
    private val filaAlto = g.tramo.alto * 0.28f
    private val filaBase = g.tramo.abajo - g.tramo.alto * 0.12f - filaAlto * 0.22f

    /** Un tramo con su placa y sectores ya listos (se prepara una vez, no en cada fotograma). */
    private class TramoPreparado(
        tramo: DatosTramo,
    ) {
        val nombre = tramo.nombre
        val ref = tramo.refCarretera?.trim()?.takeIf { it.isNotEmpty() }
        val tipo: TipoPlaca? = ref?.let { tipoPlaca(it) }
        val sectores = tramo.sectores.toTypedArray()
    }

    private fun tramoPreparado(nombre: String): TramoPreparado? {
        for (i in tramos.indices) if (tramos[i].nombre == nombre) return tramos[i]
        return null
    }

    fun dibujar(estado: EstadoRotulos) {
        val tramo = estado.tramo
        val entrada = if (tramo != null && !tramo.terminado) entradaSuave(tramo.cronoMs / ENTRADA_MS) else 1f
        // Al entrar en el tramo, crono y delta deslizan desde la izquierda y el tramo desde la derecha.
        // Los paneles emergen desde el borde de la zona segura, nunca desde fuera del vídeo.
        val salto = 1f - entrada
        p.lienzo.save()
        if (salto > 0f) recortarZonaSegura()
        p.lienzo.translate(-salto * g.crono.der, 0f)
        crono(estado, tramo)
        delta(tramo)
        p.lienzo.restore()
        p.lienzo.save()
        if (salto > 0f) recortarZonaSegura()
        p.lienzo.translate(salto * (g.ancho - g.tramo.izq), 0f)
        panelTramo(estado, tramo)
        p.lienzo.restore()
        velocidad(estado)
        nota(estado)
        estado.destacado?.let { destacado(it) }
    }

    private fun recortarZonaSegura() {
        val z = g.zonaSegura
        p.lienzo.clipRect(z.izq, z.arriba, z.der, z.abajo)
    }

    private fun crono(
        estado: EstadoRotulos,
        tramo: EstadoTramo?,
    ) {
        val caja = g.crono
        val inc = caja.alto * INCLINACION
        val margen = caja.alto * MARGEN_INTERIOR
        p.placa(caja, inc, Paleta.PANEL)
        p.barraAcento(caja, inc, caja.alto * GROSOR_ACENTO, Paleta.ROJO)
        val x = caja.izq + inc + margen
        val ancho = caja.der - inc - margen - x
        val etiqueta =
            when {
                tramo == null -> textos.viaje
                tramo.terminado -> textos.meta
                else -> textos.tramo
            }
        p.buf.limpiar().anadir(etiqueta)
        p.texto(
            p.buf,
            x,
            caja.arriba + caja.alto * 0.27f,
            ancho * 0.5f,
            p.letra(p.etiqueta, caja.alto * 0.18f, Paleta.AMBAR),
        )
        if (tramo != null && tramo.terminado && tramo.esRecord) sello(caja, inc, margen)
        p.buf.limpiar()
        if (tramo != null) p.buf.tiempo(tramo.cronoMs) else p.buf.tiempo(estado.relojMs, decimas = false)
        val color = if (tramo != null && tramo.terminado && tramo.esRecord) Paleta.AMBAR else Paleta.TEXTO
        p.texto(p.buf, x, caja.abajo - caja.alto * 0.14f, ancho, p.letra(p.cifra, caja.alto * 0.5f, color))
    }

    /** Sello RÉCORD en la esquina superior derecha del crono. */
    private fun sello(
        caja: Caja,
        inc: Float,
        margen: Float,
    ) {
        val alto = caja.alto * 0.26f
        val der = caja.der - inc - margen
        p.zona.set(der - caja.ancho * 0.36f, caja.arriba + caja.alto * 0.1f, der, caja.arriba + caja.alto * 0.1f + alto)
        p.rectanguloRedondo(p.zona, alto * 0.2f, Paleta.AMBAR)
        p.buf.limpiar().anadir(textos.record)
        p.texto(
            p.buf,
            p.zona.centerX(),
            p.zona.bottom - alto * 0.26f,
            p.zona.width() - margen,
            p.letra(p.etiqueta, alto * 0.62f, Paleta.SOBRE_CLARO, Paint.Align.CENTER),
        )
    }

    private fun delta(tramo: EstadoTramo?) {
        val ms = tramo?.deltaMs ?: return
        val caja = g.delta
        val inc = caja.alto * INCLINACION
        val margen = caja.alto * MARGEN_INTERIOR
        val decimas = Math.round(Math.abs(ms) / DECIMA_MS.toDouble())
        val fondo =
            when {
                decimas == 0L -> Paleta.TEXTO
                ms < 0 -> Paleta.VERDE
                else -> Paleta.ROJO_DELTA
            }
        p.placa(caja, inc, fondo)
        val x = caja.izq + inc + margen
        p.buf.limpiar().delta(ms)
        p.letra(p.cifra, caja.alto * 0.62f, Paleta.SOBRE_CLARO)
        p.letra(p.etiqueta, caja.alto * 0.3f, Paleta.SOBRE_CLARO)
        p.valorConUnidad(p.buf, textos.unidadS, x, caja.abajo - caja.alto * 0.2f, caja.ancho * 0.6f)
        if (decimas != 0L) {
            // Flecha de retransmisión: ▼ si ganas tiempo contra el récord, ▲ si lo pierdes.
            val radio = caja.alto * 0.2f
            p.triangulo(caja.der - inc - margen - radio, caja.centroY, radio, ms < 0, Paleta.SOBRE_CLARO)
        }
    }

    /** Nombre del tramo, placa de su carretera y parcial de su último sector. Nada fuera de un tramo. */
    private fun panelTramo(
        estado: EstadoRotulos,
        tramo: EstadoTramo?,
    ) {
        if (tramo == null) return
        val caja = g.tramo
        val preparado = tramoPreparado(tramo.nombre)
        val inc = caja.alto * 0.12f
        val margen = caja.alto * 0.07f
        p.placa(caja, inc, Paleta.PANEL)
        p.barraAcento(caja, inc, caja.alto * 0.04f, Paleta.ROJO)
        val x = caja.izq + inc + margen
        val derecha = caja.der - inc - margen
        p.buf.limpiar().anadir(tramo.nombre, mayusculas = true)
        p.texto(
            p.buf,
            x,
            caja.arriba + caja.alto * 0.42f,
            derecha - x,
            p.letra(p.rotulo, caja.alto * 0.3f, Paleta.TEXTO),
        )
        if (preparado == null) return
        sector(preparado, estado.distanciaM, placaCarretera(preparado, x), derecha)
    }

    /** Pinta la placa de la carretera del tramo con su borde izquierdo en [izquierda]; devuelve dónde acaba. */
    private fun placaCarretera(
        tramo: TramoPreparado,
        izquierda: Float,
    ): Float {
        val ref = tramo.ref
        val tipo = tramo.tipo
        if (ref == null || tipo == null) return izquierda
        val alto = filaAlto
        val relleno = alto * 0.3f
        p.buf.limpiar().anadir(ref)
        val letra = p.letra(p.rotulo, alto * 0.7f, tipo.textoArgb, Paint.Align.CENTER)
        val ancho = minOf(letra.measureText(p.buf.chars, 0, p.buf.largo) + 2 * relleno, g.tramo.ancho * 0.4f)
        val arriba = filaBase - alto * 0.78f
        p.zona.set(izquierda, arriba, izquierda + ancho, arriba + alto)
        p.rectanguloRedondo(p.zona, alto * 0.2f, tipo.fondoArgb)
        p.texto(p.buf, p.zona.centerX(), arriba + alto * 0.76f, ancho - relleno, letra)
        return izquierda + ancho
    }

    /** Parcial del último sector ya cortado del tramo, con el color de cómo fue, a la derecha de la fila inferior. */
    private fun sector(
        tramo: TramoPreparado,
        s: Double,
        izquierda: Float,
        derecha: Float,
    ) {
        val sectores = tramo.sectores
        var elegido: SectorRotulo? = null
        for (i in sectores.indices) {
            if (s >= sectores[i].visibleDesdeM && s < sectores[i].visibleHastaM) elegido = sectores[i]
        }
        val sector = elegido ?: return
        val alto = filaAlto
        p.buf
            .limpiar()
            .anadir(textos.sector)
            .entero(sector.numero.toLong())
            .anadir(' ')
            .tiempo(sector.parcialMs)
        val relleno = alto * 0.3f
        val letra = p.letra(p.rotulo, alto * 0.72f, Paleta.SOBRE_CLARO, Paint.Align.CENTER)
        val ancho = minOf(letra.measureText(p.buf.chars, 0, p.buf.largo) + 2 * relleno, derecha - izquierda - relleno)
        val color =
            when (sector.estado) {
                EstadoSector.MEJOR -> Paleta.MORADO
                EstadoSector.MEJORA -> Paleta.VERDE
                EstadoSector.PEOR -> Paleta.AVISO
            }
        val arriba = filaBase - alto * 0.78f
        p.zona.set(derecha - ancho, arriba, derecha, arriba + alto)
        p.rectanguloRedondo(p.zona, alto * 0.2f, color)
        p.texto(p.buf, p.zona.centerX(), filaBase, ancho - relleno, letra)
    }

    private fun velocidad(estado: EstadoRotulos) {
        val v = estado.velocidadMs
        if (!datos.estilo.mostrarVelocidad || v == null) return
        val caja = g.velocidad
        val inc = caja.alto * INCLINACION
        val margen = caja.alto * MARGEN_INTERIOR
        p.placa(caja, inc, Paleta.PANEL)
        p.barraAcento(caja, inc, caja.alto * GROSOR_ACENTO, Paleta.ROJO)
        val x = caja.izq + inc + margen
        val ancho = caja.der - inc - margen - x
        p.buf.limpiar().entero(Math.round(v * MS_A_KMH))
        p.letra(p.cifra, caja.alto * 0.56f, Paleta.TEXTO)
        p.letra(p.etiqueta, caja.alto * 0.2f, Paleta.TEXTO_SECUNDARIO)
        p.valorConUnidad(p.buf, textos.unidadKmh, x, caja.arriba + caja.alto * 0.62f, ancho)
        val grosor = caja.alto * 0.09f
        val abajo = caja.abajo - caja.alto * 0.12f
        p.zona.set(x, abajo - grosor, x + ancho, abajo)
        p.rectanguloRedondo(p.zona, grosor / 2f, Paleta.PISTA)
        val fraccion = (v / datos.estilo.velocidadMaximaMs).toFloat().coerceIn(0f, 1f)
        p.zona.right = x + ancho * fraccion
        if (p.zona.width() > 0f) p.rectanguloRedondo(p.zona, grosor / 2f, Paleta.AMBAR)
    }

    private fun nota(estado: EstadoRotulos) {
        val nota = estado.nota ?: return
        val caja = g.nota
        val inc = caja.alto * INCLINACION
        val margen = caja.alto * MARGEN_INTERIOR
        val color = COLORES_GRADO[(nota.grado - 1).coerceIn(0, COLORES_GRADO.lastIndex)]
        p.placa(caja, inc, Paleta.PANEL)
        p.barraAcento(caja, inc, caja.alto * GROSOR_ACENTO, color)
        val radio = caja.alto * 0.33f
        val cx = caja.izq + inc + margen + radio
        p.lienzo.drawCircle(cx, caja.centroY, radio, p.rellenar(color))
        p.buf.limpiar().entero(nota.grado.toLong())
        p.texto(
            p.buf,
            cx,
            caja.centroY + radio * 0.38f,
            radio * 1.5f,
            p.letra(p.cifra, radio * 1.15f, Paleta.SOBRE_CLARO, Paint.Align.CENTER),
        )
        val x = cx + radio + margen
        p.buf.limpiar().anadir(nota.texto, mayusculas = true)
        // Letra fija para todas las notas (la peor frase, «horquilla derecha muy larga cierra», cabe en dos líneas).
        p.textoEnDosLineas(
            p.buf,
            x,
            caja.centroY,
            caja.der - inc - margen - x,
            p.letra(p.rotulo, caja.alto * 0.32f, Paleta.TEXTO),
        )
    }

    private fun destacado(d: Destacado) {
        if (d.tipo == TipoDestacado.SALIDA_TRAMO || d.tipo == TipoDestacado.META_TRAMO) return
        val caja = g.destacado
        val inc = caja.alto * INCLINACION
        val margen = caja.alto * MARGEN_INTERIOR
        p.placa(caja, inc, Paleta.PANEL)
        p.barraAcento(caja, inc, caja.alto * GROSOR_ACENTO, Paleta.AMBAR)
        val x = caja.izq + inc + margen
        val ancho = caja.der - inc - margen - x
        p.buf.limpiar().anadir(d.etiqueta, mayusculas = true)
        val valor = d.valor
        if (valor == null || !escribirValor(d.tipo, valor)) {
            p.texto(
                p.buf,
                x,
                caja.centroY + caja.alto * 0.14f,
                ancho,
                p.letra(p.rotulo, caja.alto * 0.36f, Paleta.TEXTO),
            )
            return
        }
        p.texto(p.buf, x, caja.arriba + caja.alto * 0.34f, ancho, p.letra(p.etiqueta, caja.alto * 0.2f, Paleta.AMBAR))
        p.letra(p.cifra, caja.alto * 0.46f, Paleta.TEXTO)
        p.letra(p.etiqueta, caja.alto * 0.22f, Paleta.TEXTO_SECUNDARIO)
        p.valorConUnidad(p.aux, unidadDe(d.tipo), x, caja.abajo - caja.alto * 0.18f, ancho)
    }

    /** Deja en `aux` la cifra del destacado; falso si ese tipo no lleva cifra (o es la velocidad y está oculta). */
    @Suppress("ReturnCount")
    private fun escribirValor(
        tipo: TipoDestacado,
        valor: Double,
    ): Boolean {
        val salida = p.aux.limpiar()
        when (tipo) {
            TipoDestacado.PICO_G -> {
                salida.decimal(valor, 2)
            }

            TipoDestacado.VELOCIDAD_MAXIMA -> {
                if (datos.estilo.mostrarVelocidad) salida.entero(Math.round(valor * MS_A_KMH)) else return false
            }

            TipoDestacado.CUMBRE -> {
                salida.entero(Math.round(valor))
            }

            else -> {
                return false
            }
        }
        return true
    }

    private fun unidadDe(tipo: TipoDestacado): String =
        when (tipo) {
            TipoDestacado.PICO_G -> textos.unidadG
            TipoDestacado.VELOCIDAD_MAXIMA -> textos.unidadKmh
            else -> textos.unidadM
        }

    private companion object {
        const val MARGEN_INTERIOR = 0.12f
        const val GROSOR_ACENTO = 0.06f
    }
}
