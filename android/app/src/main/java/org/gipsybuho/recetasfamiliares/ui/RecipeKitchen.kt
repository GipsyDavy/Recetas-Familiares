package org.gipsybuho.recetasfamiliares.ui

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.shopping.ShoppingSuggestions

// Cuentas del detalle de receta: cantidades por raciones y qué hay en casa.

internal fun scaled(quantity: Double?, from: Int?, to: Int?): Double? =
    if (quantity == null || from == null || to == null || from <= 0) quantity else quantity * to / from

private val fractions = mapOf("0.25" to "¼", "0.5" to "½", "0.75" to "¾")
private val countUnits = setOf("ud", "uds", "ud.", "uds.", "unidad", "unidades")

/** «½», «1½ l», «66,67 g». Lo que se cuenta por piezas va sin unidad, como en un recetario. */
internal fun quantityLabel(quantity: Double?, unit: String?): String {
    val shownUnit = unit?.trim()?.takeIf { it.isNotEmpty() && (quantity == null || it.lowercase() !in countUnits) }
    return listOfNotNull(quantity?.let(::numberLabel), shownUnit).joinToString(" ")
}

private fun numberLabel(quantity: Double): String {
    val rounded = BigDecimal.valueOf(quantity).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
    if (rounded.signum() == 0 && quantity > 0) return "<0,01"
    val whole = rounded.toBigInteger()
    val fraction = fractions[(rounded - whole.toBigDecimal()).stripTrailingZeros().toPlainString()]
    return when {
        fraction == null    -> rounded.toPlainString().replace('.', ',')
        whole.signum() == 0 -> fraction
        else                -> "$whole$fraction"
    }
}

/** La despensa y lo que ya está en la lista abierta de una familia. */
data class Household(val familyId: String, val stock: List<StockItemEntity>, val listed: Set<String>)

internal enum class PantryState(val note: String?) { HOME(null), LOW("queda poco"), EXPIRED("caducado"), MISSING("falta") }

/** Solo compara cantidades cuando la unidad es la misma: con unidades distintas basta con que haya. */
internal fun pantryState(name: String, quantity: Double?, unit: String?, stock: List<StockItemEntity>, today: LocalDate): PantryState {
    val wanted = ShoppingSuggestions.normalize(name)
    val found = stock.filter { ShoppingSuggestions.normalize(it.name) == wanted && (it.quantity == null || it.quantity > 0) }
    val usable = found.filterNot { it.isExpired(today) }
    if (usable.isEmpty()) return if (found.isEmpty()) PantryState.MISSING else PantryState.EXPIRED
    val lot = usable.filter { ShoppingSuggestions.normalize(it.unit.orEmpty()) == ShoppingSuggestions.normalize(unit.orEmpty()) }
    val notEnough = quantity != null && lot.size == usable.size && lot.all { it.quantity != null } && lot.sumOf { it.quantity ?: 0.0 } < quantity
    val runningLow = usable.all { it.quantity != null && it.lowStockThreshold != null && it.quantity <= it.lowStockThreshold }
    return if (notEnough || runningLow) PantryState.LOW else PantryState.HOME
}

private fun StockItemEntity.isExpired(today: LocalDate): Boolean =
    (daysToExpiry(expiresAt, today) ?: 0) < 0

internal fun daysToExpiry(expiresAt: String?, today: LocalDate): Long? =
    expiresAt?.let { runCatching { ChronoUnit.DAYS.between(today, LocalDate.parse(it.take(10))) }.getOrNull() }

/** «Caducado», «Caduca mañana», «Caduca en 5 días», «Caduca el 11 de julio». El año, solo si es otro. */
internal fun expiryLabel(expiresAt: String?, today: LocalDate): String? {
    val days = daysToExpiry(expiresAt, today) ?: return null
    return when {
        days < 0   -> "Caducado"
        days == 0L -> "Caduca hoy"
        days == 1L -> "Caduca mañana"
        days <= 7  -> "Caduca en $days días"
        else       -> "Caduca el ${dayLabel(expiresAt.orEmpty(), today)}"
    }
}

/** «hoy», «ayer», «11 de julio» y, si es de otro año, «11 de julio de 2025». */
internal fun dayLabel(date: String, today: LocalDate): String? {
    val day = runCatching { LocalDate.parse(date.take(10)) }.getOrNull() ?: return null
    return when (day) {
        today              -> "hoy"
        today.minusDays(1) -> "ayer"
        else -> day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "d 'de' MMMM" else "d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es")))
    }
}
