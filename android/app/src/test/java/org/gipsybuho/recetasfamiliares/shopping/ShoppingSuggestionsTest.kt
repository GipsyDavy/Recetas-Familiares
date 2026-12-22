package org.gipsybuho.recetasfamiliares.shopping

import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShoppingSuggestionsTest {

    @Test
    fun `normaliza mayusculas tildes y espacios`() {
        assertEquals("platanos de canarias", ShoppingSuggestions.normalize("  PLÁTANOS  de  Canarias "))
    }

    @Test
    fun `historial manda y rellena la ultima cantidad unidad y nota`() {
        val catalog = ShoppingSuggestions.catalog(
            history = listOf(
                item("i1", "Leche", 1.0, "ud", "entera", "2026-12-01T10:00:00Z"),
                item("i2", "leche", 6.0, "bricks", "desnatada", "2026-12-10T10:00:00Z")
            ),
            stock = emptyList(),
            ingredients = emptyList(),
            excludeListId = null
        )

        val s = catalog.single()
        assertEquals("leche", s.name)
        assertEquals(6.0, s.quantity)
        assertEquals("bricks", s.unit)
        assertEquals("desnatada", s.note)
        assertEquals(2, s.timesUsed)
        assertEquals(SuggestionSource.HISTORY, s.source)
    }

    @Test
    fun `misma clave en despensa y receta no duplica y conserva HISTORY`() {
        val catalog = ShoppingSuggestions.catalog(
            history = listOf(item("i1", "Plátanos", null, null, null, "2026-12-01T10:00:00Z")),
            stock = listOf(stock("PLATANOS ")),
            ingredients = listOf(ingredient("plátanos")),
            excludeListId = null
        )

        assertEquals(1, catalog.size)
        assertEquals(SuggestionSource.HISTORY, catalog.single().source)
        assertEquals("Plátanos", catalog.single().name)
    }

    @Test
    fun `orden por veces usado luego reciente luego alfabetico`() {
        val catalog = ShoppingSuggestions.catalog(
            history = listOf(
                item("a1", "Pan", null, null, null, "2026-12-01T10:00:00Z"),
                item("b1", "Huevos", null, null, null, "2026-12-02T10:00:00Z"),
                item("b2", "Huevos", null, null, null, "2026-12-03T10:00:00Z"),
                item("c1", "Aceite", null, null, null, "2026-12-05T10:00:00Z"),
                item("d1", "Sal", null, null, null, "2026-12-05T10:00:00Z")
            ),
            stock = emptyList(),
            ingredients = emptyList(),
            excludeListId = null
        )

        assertEquals(listOf("Huevos", "Aceite", "Sal", "Pan"), catalog.map { it.name })
    }

    @Test
    fun `despensa antes que receta cuando ninguno tiene historial`() {
        val catalog = ShoppingSuggestions.catalog(
            history = emptyList(),
            stock = listOf(stock("Arroz")),
            ingredients = listOf(ingredient("Ajo")),
            excludeListId = null
        )

        assertEquals(listOf("Arroz", "Ajo"), catalog.map { it.name })
        assertEquals(listOf(SuggestionSource.STOCK, SuggestionSource.RECIPE), catalog.map { it.source })
    }

    @Test
    fun `excluye los productos de la lista abierta del historial`() {
        val catalog = ShoppingSuggestions.catalog(
            history = listOf(
                item("i1", "Leche", null, null, null, "2026-12-01T10:00:00Z", listId = "abierta"),
                item("i2", "Pan", null, null, null, "2026-12-01T10:00:00Z", listId = "vieja")
            ),
            stock = emptyList(),
            ingredients = emptyList(),
            excludeListId = "abierta"
        )

        assertEquals(listOf("Pan"), catalog.map { it.name })
    }

    @Test
    fun `ignora despensa y recetas borradas`() {
        val catalog = ShoppingSuggestions.catalog(
            history = emptyList(),
            stock = listOf(stock("Arroz", deleted = true)),
            ingredients = listOf(ingredient("Ajo", deleted = true)),
            excludeListId = null
        )

        assertTrue(catalog.isEmpty())
    }

    @Test
    fun `matching por prefijo de palabra`() {
        val catalog = ShoppingSuggestions.catalog(emptyList(), listOf(stock("Plátanos de Canarias")), emptyList(), null)

        assertEquals(1, ShoppingSuggestions.matching(catalog, "cana", emptySet()).size)
        assertEquals(1, ShoppingSuggestions.matching(catalog, "PLA", emptySet()).size)
        assertTrue(ShoppingSuggestions.matching(catalog, "ana", emptySet()).isEmpty())
    }

    @Test
    fun `matching excluye lo que ya esta en la lista y limita a 8`() {
        val catalog = ShoppingSuggestions.catalog(
            emptyList(), (1..12).map { stock("Producto $it") }, emptyList(), null
        )

        val found = ShoppingSuggestions.matching(catalog, "prod", setOf(ShoppingSuggestions.normalize("Producto 1")))

        assertEquals(8, found.size)
        assertTrue(found.none { it.name == "Producto 1" })
    }

    @Test
    fun `matching con query vacia devuelve lista vacia`() {
        val catalog = ShoppingSuggestions.catalog(emptyList(), listOf(stock("Arroz")), emptyList(), null)

        assertTrue(ShoppingSuggestions.matching(catalog, "   ", emptySet()).isEmpty())
    }

    @Test
    fun `habituales solo historial y maximo 20`() {
        val catalog = ShoppingSuggestions.catalog(
            history = (1..25).map { item("i$it", "Producto $it", null, null, null, "2026-12-01T10:00:00Z") },
            stock = listOf(stock("Arroz")),
            ingredients = emptyList(),
            excludeListId = null
        )

        val habituales = ShoppingSuggestions.habituales(catalog, emptySet())

        assertEquals(20, habituales.size)
        assertTrue(habituales.all { it.source == SuggestionSource.HISTORY })
    }

    private fun item(
        id: String, name: String, quantity: Double?, unit: String?, note: String?, updatedAt: String,
        listId: String = "lista-vieja"
    ) = ShoppingListItemEntity(id, listId, 1, name, quantity, unit, false, note, updatedAt, updatedAt, 1L, false)

    private fun stock(name: String, deleted: Boolean = false) =
        StockItemEntity("s-$name", "familia", name, null, null, null, null, null, "t", "t", 1L, deleted)

    private fun ingredient(name: String, deleted: Boolean = false) =
        RecipeIngredientEntity("r-$name", "receta", 1, name, null, null, null, "t", "t", 1L, deleted)
}
