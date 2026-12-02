package app.trombito.rallycopilot.motor.alertas

import org.junit.Assert.assertEquals
import org.junit.Test

class TextoDatexTest {
    @Test
    fun `un nombre en mayusculas pasa a nombre propio con las particulas en minuscula`() {
        assertEquals("Sant Julià de Ramis", aNombrePropio("SANT JULIÀ DE RAMIS"))
        assertEquals("L'Hospitalet de Llobregat", aNombrePropio("L'HOSPITALET DE LLOBREGAT"))
        assertEquals("Kurtxes(Berango)", aNombrePropio("KURTXES(BERANGO)"))
        assertEquals("Malabrigo (por Zalla)", aNombrePropio("MALABRIGO (POR ZALLA)"))
    }

    @Test
    fun `un nombre con minusculas o vacio queda como esta`() {
        assertEquals("Gernika-Lumo", aNombrePropio("Gernika-Lumo"))
        assertEquals("", aNombrePropio(""))
        assertEquals("N-340", aNombrePropio("N-340"))
    }

    @Test
    fun `una frase en mayusculas pasa a frase normal y conserva las referencias de carretera`() {
        assertEquals(
            "Reparación del vano 14 viaducto ramal N-I (sur) entre la AP-1 / AP-8",
            aFrase("REPARACIÓN DEL VANO 14 VIADUCTO RAMAL N-I (SUR) ENTRE LA AP-1 / AP-8"),
        )
        assertEquals("Limpieza de cunetas", aFrase("LIMPIEZA DE CUNETAS"))
        assertEquals("Ya viene bien escrita", aFrase("Ya viene bien escrita"))
    }
}
