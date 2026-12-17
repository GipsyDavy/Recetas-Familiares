package org.gipsybuho.recetasfamiliares.shopping

import java.text.Normalizer
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity

/** Orden de prioridad: el historial de listas manda sobre la despensa, y esta sobre las recetas. */
enum class SuggestionSource { HISTORY, STOCK, RECIPE }

data class ShoppingSuggestion(
    val name: String,
    val quantity: Double?,
    val unit: String?,
    val note: String?,
    val source: SuggestionSource,
    val timesUsed: Int,
    val lastUsedAt: String?
)

/**
 * Sugerencias para la lista de la compra, calculadas en local con datos de la familia activa.
 * El llamador entrega el historial ya sin productos ni listas borrados.
 */
object ShoppingSuggestions {

    private val diacritics = Regex("\\p{Mn}+")
    private val spaces = Regex("\\s+")

    fun normalize(name: String): String =
        Normalizer.normalize(name, Normalizer.Form.NFD)
            .replace(diacritics, "")
            .lowercase()
            .replace(spaces, " ")
            .trim()

    fun catalog(
        history: List<ShoppingListItemEntity>,
        stock: List<StockItemEntity>,
        ingredients: List<RecipeIngredientEntity>,
        excludeListId: String?
    ): List<ShoppingSuggestion> {
        val byKey = LinkedHashMap<String, ShoppingSuggestion>()

        history
            .filter { !it.deleted && it.shoppingListId != excludeListId }
            .groupBy { normalize(it.name) }
            .filterKeys { it.isNotEmpty() }
            .forEach { (key, items) ->
                val latest = items.maxBy { it.updatedAt }
                byKey[key] = ShoppingSuggestion(
                    name = display(latest.name),
                    quantity = latest.quantity,
                    unit = latest.unit,
                    note = latest.note,
                    source = SuggestionSource.HISTORY,
                    timesUsed = items.size,
                    lastUsedAt = latest.updatedAt
                )
            }

        stock.filter { !it.deleted }.forEach { addNameOnly(byKey, it.name, SuggestionSource.STOCK) }
        ingredients.filter { !it.deleted }.forEach { addNameOnly(byKey, it.name, SuggestionSource.RECIPE) }

        return byKey.values.sortedWith(
            compareByDescending<ShoppingSuggestion> { it.timesUsed }
                .thenByDescending { it.lastUsedAt ?: "" }
                .thenBy { it.source.ordinal }
                .thenBy { normalize(it.name) }
        )
    }

    fun matching(
        catalog: List<ShoppingSuggestion>,
        query: String,
        alreadyInList: Set<String>,
        limit: Int = 8
    ): List<ShoppingSuggestion> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        return catalog.asSequence()
            .filter { normalize(it.name) !in alreadyInList }
            .filter { val n = normalize(it.name); n.startsWith(q) || n.contains(" $q") }
            .take(limit)
            .toList()
    }

    fun habituales(
        catalog: List<ShoppingSuggestion>,
        alreadyInList: Set<String>,
        limit: Int = 20
    ): List<ShoppingSuggestion> =
        catalog.asSequence()
            .filter { it.source == SuggestionSource.HISTORY && normalize(it.name) !in alreadyInList }
            .take(limit)
            .toList()

    private fun addNameOnly(byKey: MutableMap<String, ShoppingSuggestion>, name: String, source: SuggestionSource) {
        val key = normalize(name)
        if (key.isEmpty() || key in byKey) return
        byKey[key] = ShoppingSuggestion(display(name), null, null, null, source, 0, null)
    }

    private fun display(name: String): String = name.replace(spaces, " ").trim()
}
