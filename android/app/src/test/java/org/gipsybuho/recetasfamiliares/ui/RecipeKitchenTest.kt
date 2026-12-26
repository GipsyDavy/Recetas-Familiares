package org.gipsybuho.recetasfamiliares.ui

import java.time.LocalDate
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.ui.PantryState.EXPIRED
import org.gipsybuho.recetasfamiliares.ui.PantryState.HOME
import org.gipsybuho.recetasfamiliares.ui.PantryState.LOW
import org.gipsybuho.recetasfamiliares.ui.PantryState.MISSING
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeKitchenTest {
    private val today = LocalDate.of(2026, 12, 23)

    @Test
    fun quantitiesReadLikeInARecipe() {
        assertEquals("½", quantityLabel(0.5, "ud"))
        assertEquals("1½ l", quantityLabel(1.5, "l"))
        assertEquals("¼ kg", quantityLabel(0.25, " kg "))
        assertEquals("2", quantityLabel(2.0, "unidades"))
        assertEquals("0,4 l", quantityLabel(0.4, "l"))
        assertEquals("66,67 g", quantityLabel(66.6666, "g"))
        assertEquals("1000 g", quantityLabel(1000.0, "g"))
        assertEquals("al gusto", quantityLabel(null, "al gusto"))
        assertEquals("", quantityLabel(null, null))
        assertEquals("<0,01 g", quantityLabel(0.001, "g"))
    }

    @Test
    fun quantitiesFollowTheServings() {
        assertEquals(150.0, scaled(100.0, from = 4, to = 6)!!, 0.0001)
        assertEquals(100.0, scaled(100.0, from = null, to = 6)!!, 0.0001)
        assertEquals(100.0, scaled(100.0, from = 0, to = 6)!!, 0.0001)
        assertNull(scaled(null, from = 4, to = 6))
    }

    @Test
    fun anIngredientIsLookedUpInThePantry() {
        val stock = listOf(
            stock("Leche entera", 2.0, "l"), stock("Harína", 50.0, "g"), stock("Sal", null, null), stock("Huevos", 12.0, "ud", low = 12.0),
            stock("Yogur", 4.0, "ud", expires = "2026-12-22"), stock("Pan", 0.0, "ud"), stock("Aceite", 1.0, "l"),
        )
        fun state(name: String, quantity: Double?, unit: String?) = pantryState(name, quantity, unit, stock, today)
        assertEquals(HOME, state("leche  entera", 1.0, "L"))
        assertEquals(LOW, state("Harina", 100.0, "g"))
        assertEquals(HOME, state("Sal", 3.0, "g"))
        assertEquals(LOW, state("Huevos", 2.0, "ud"))
        assertEquals(EXPIRED, state("Yogur", 1.0, "ud"))
        assertEquals(MISSING, state("Pan", 1.0, "ud"))
        assertEquals(MISSING, state("Mantequilla", 80.0, "g"))
        // Unidades distintas no se comparan: hay, y ya se verá cuánto
        assertEquals(HOME, state("Aceite", 100.0, "ml"))
    }

    @Test
    fun severalLotsOfTheSameThingAddUpWithoutTheExpiredOne() {
        val stock = listOf(stock("Arroz", 200.0, "g"), stock("Arroz", 300.0, "g"), stock("Arroz", 900.0, "g", expires = "2026-12-01"))
        assertEquals(HOME, pantryState("Arroz", 500.0, "g", stock, today))
        assertEquals(LOW, pantryState("Arroz", 600.0, "g", stock, today))
    }

    @Test
    fun theExpiryIsSaidInPlainWords() {
        fun label(date: String?) = expiryLabel(date, today)
        assertEquals("Caducado", label("2026-12-22"))
        assertEquals("Caduca hoy", label("2026-12-23T00:00:00Z"))
        assertEquals("Caduca mañana", label("2026-12-24"))
        assertEquals("Caduca en 7 días", label("2026-12-30"))
        assertEquals("Caduca el 31 de diciembre", label("2026-12-31"))
        assertEquals("Caduca el 11 de julio de 2027", label("2027-07-11"))
        assertNull(label(null))
        assertNull(label("pronto"))
        assertEquals("hoy", dayLabel("2026-12-23T10:00:00Z", today))
        assertEquals("ayer", dayLabel("2026-12-22", today))
        assertEquals("4 de mayo", dayLabel("2026-05-04", today))
        assertEquals("4 de mayo de 2025", dayLabel("2025-05-04", today))
    }

    @Test
    fun theDrawingFollowsTheDish() {
        assertEquals(Sketch.RING, sketchFor("Rosquillas de anís"))
        assertEquals(Sketch.POT, sketchFor("Puré de calabacín"))
        assertEquals(Sketch.POT, sketchFor("LENTEJAS"))
        assertEquals(Sketch.PLATE, sketchFor("Croquetas de jamón"))
    }

    private var lot = 0
    private fun stock(name: String, quantity: Double?, unit: String?, low: Double? = null, expires: String? = null) =
        StockItemEntity("${name}${lot++}", "f1", name, quantity, unit, low, expires, null, "", "", 1, false)
}
