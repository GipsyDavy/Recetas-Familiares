package org.gipsybuho.recetasfamiliares.ui

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatSheetTest {
    private val madrid = ZoneId.of("Europe/Madrid")
    private val today = LocalDate.of(2026, 12, 24)

    @Test
    fun cadaDiaLlevaUnRotuloYCadaTurnoUnNombre() {
        val rows = chatRows(
            listOf(
                line("1", "luis", "2026-07-11T09:00:00Z"),
                line("2", "ana", "2026-12-23T10:00:00Z"),
                line("3", "ana", "2026-12-23T10:01:00Z"),
                line("4", "luis", "2026-12-23T10:02:00Z"),
                line("5", "luis", "2026-12-24T08:00:00Z"),
            ),
            myUserId = "luis", today = today, zone = madrid
        )
        assertEquals(listOf("11 de julio", "Ayer", null, null, "Hoy"), rows.map { it.day })
        // El mismo autor vuelve a presentarse al cambiar de día
        assertEquals(listOf(true, true, false, true, true), rows.map { it.first })
        assertEquals(listOf(true, false, false, true, true), rows.map { it.mine })
    }

    @Test
    fun elDiaEsElDeAqui() {
        // Las once y media de la noche en UTC ya son del día siguiente en Madrid
        val rows = chatRows(
            listOf(line("1", "ana", "2026-12-23T22:30:00Z"), line("2", "ana", "2026-12-23T23:30:00Z")), "luis", today, madrid
        )
        assertEquals(listOf("Ayer", "Hoy"), rows.map { it.day })
    }

    @Test
    fun unaFechaQueNoSeEntiendeNoRompeElChat() {
        val rows = chatRows(
            listOf(line("1", "ana", "2026-12-24T08:00:00Z"), line("2", "ana", "sin fecha"), line("3", "ana", "2026-12-24T09:00:00Z")),
            "luis", today, madrid
        )
        assertEquals(listOf("Hoy", null, null), rows.map { it.day })
    }

    @Test
    fun laFotoReservaSuSitioSinDeformarse() {
        assertEquals(240f to 180f, pictureSize(4000, 3000))
        assertEquals(180f to 240f, pictureSize(3000, 4000))
        // Sin medidas, o con medidas absurdas, un hueco normal
        for ((w, h) in listOf(null to null, 0 to 100, -5 to 5, 100 to null)) assertEquals(240f to 180f, pictureSize(w, h))
        // Una tira muy fina sigue pudiéndose tocar
        val (width, height) = pictureSize(10_000, 10)
        assertTrue(width == 240f && height >= 48f)
    }

    private fun line(id: String, author: String, at: String) = ChatLine(id, author, author, "Hola", emptyList(), at, deleted = false)
}
