package app.trombito.rallycopilot.motor.comunidad.nostr

import java.math.BigInteger

/**
 * Aritmética de la curva secp256k1 (`y² = x³ + 7` sobre el cuerpo de orden [P]) con `BigInteger`, en coordenadas
 * jacobianas. Solo lo que necesita BIP-340: multiplicar por un escalar, sumar y levantar una `x` a un punto de `y`
 * par. **No es de tiempo constante**: vale para firmar en el propio móvil con una clave derivada del grupo, no para
 * servidores expuestos a medidas de tiempo.
 */
internal object Secp256k1 {
    val P = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F", 16)
    val N = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141", 16)
    private val GX = BigInteger("79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798", 16)
    private val GY = BigInteger("483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8", 16)
    private const val BITS_POR_OCHO = 3 // multiplicar por 8 es desplazar 3 bits
    private val SIETE = BigInteger.valueOf(7)
    private val TRES = BigInteger.valueOf(3)
    private val RAIZ_EXP = P.add(BigInteger.ONE).shiftRight(2)

    /** Punto afín (nunca el infinito: ese se representa con null). */
    class Punto(
        val x: BigInteger,
        val y: BigInteger,
    ) {
        val yPar: Boolean get() = !y.testBit(0)
    }

    private class Jac(
        val x: BigInteger,
        val y: BigInteger,
        val z: BigInteger,
    ) {
        val infinito: Boolean get() = z.signum() == 0
    }

    private val INFINITO = Jac(BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)
    private val GENERADOR = Jac(GX, GY, BigInteger.ONE)

    private fun BigInteger.cuadrado(): BigInteger = multiply(this).mod(P)

    private fun duplicar(p: Jac): Jac {
        if (p.infinito || p.y.signum() == 0) return INFINITO
        val a = p.x.cuadrado()
        val b = p.y.cuadrado()
        val c = b.cuadrado()
        val d =
            p.x
                .add(b)
                .cuadrado()
                .subtract(a)
                .subtract(c)
                .shiftLeft(1)
                .mod(P)
        val e = a.multiply(TRES).mod(P)
        val f = e.cuadrado()
        val x3 = f.subtract(d.shiftLeft(1)).mod(P)
        val y3 = e.multiply(d.subtract(x3)).subtract(c.shiftLeft(BITS_POR_OCHO)).mod(P)
        val z3 =
            p.y
                .multiply(p.z)
                .shiftLeft(1)
                .mod(P)
        return Jac(x3, y3, z3)
    }

    private fun sumar(
        p: Jac,
        q: Jac,
    ): Jac =
        when {
            p.infinito -> q
            q.infinito -> p
            else -> sumarFinitos(p, q)
        }

    private fun sumarFinitos(
        p: Jac,
        q: Jac,
    ): Jac {
        val z1z1 = p.z.cuadrado()
        val z2z2 = q.z.cuadrado()
        val u1 = p.x.multiply(z2z2).mod(P)
        val u2 = q.x.multiply(z1z1).mod(P)
        val s1 =
            p.y
                .multiply(q.z)
                .mod(P)
                .multiply(z2z2)
                .mod(P)
        val s2 =
            q.y
                .multiply(p.z)
                .mod(P)
                .multiply(z1z1)
                .mod(P)
        val h = u2.subtract(u1).mod(P)
        val r = s2.subtract(s1).shiftLeft(1).mod(P)
        if (h.signum() == 0) return if (r.signum() == 0) duplicar(p) else INFINITO
        val i = h.shiftLeft(1).cuadrado()
        val j = h.multiply(i).mod(P)
        val v = u1.multiply(i).mod(P)
        val x3 =
            r
                .cuadrado()
                .subtract(j)
                .subtract(v.shiftLeft(1))
                .mod(P)
        val y3 = r.multiply(v.subtract(x3)).subtract(s1.multiply(j).shiftLeft(1)).mod(P)
        val z3 =
            p.z
                .add(q.z)
                .cuadrado()
                .subtract(z1z1)
                .subtract(z2z2)
                .multiply(h)
                .mod(P)
        return Jac(x3, y3, z3)
    }

    private fun multiplicar(
        escalar: BigInteger,
        base: Jac,
    ): Jac {
        val k = escalar.mod(N)
        var resultado = INFINITO
        for (bit in k.bitLength() - 1 downTo 0) {
            resultado = duplicar(resultado)
            if (k.testBit(bit)) resultado = sumar(resultado, base)
        }
        return resultado
    }

    private fun aAfin(p: Jac): Punto? {
        if (p.infinito) return null
        val zInv = p.z.modInverse(P)
        val zInv2 = zInv.cuadrado()
        return Punto(
            p.x.multiply(zInv2).mod(P),
            p.y
                .multiply(zInv2)
                .mod(P)
                .multiply(zInv)
                .mod(P),
        )
    }

    private fun desdeAfin(p: Punto) = Jac(p.x, p.y, BigInteger.ONE)

    /** `escalar · G`, o null si es el infinito (escalar múltiplo de N). */
    fun multiplicarG(escalar: BigInteger): Punto? = aAfin(multiplicar(escalar, GENERADOR))

    /** `a·G + b·punto`, o null si es el infinito. */
    fun combinar(
        a: BigInteger,
        b: BigInteger,
        punto: Punto,
    ): Punto? = aAfin(sumar(multiplicar(a, GENERADOR), multiplicar(b, desdeAfin(punto))))

    /** El punto de `y` par con esa [x], o null si [x] no es una coordenada de la curva (`lift_x` de BIP-340). */
    fun levantarX(x: BigInteger): Punto? {
        if (x.signum() < 0 || x >= P) return null
        val c =
            x
                .multiply(x)
                .multiply(x)
                .add(SIETE)
                .mod(P)
        val y = c.modPow(RAIZ_EXP, P)
        return if (y.cuadrado() == c) Punto(x, if (y.testBit(0)) P.subtract(y) else y) else null
    }
}
