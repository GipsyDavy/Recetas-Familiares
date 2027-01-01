@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.shopping.ShoppingSuggestions
import org.gipsybuho.recetasfamiliares.ui.theme.LocalBoardColors

private val longDay = DateTimeFormatter.ofPattern("EEEE d", Locale.forLanguageTag("es"))
private const val DAY_LETTERS = "LMXJVSD"

/** Un hueco del menú: el día y la comida. */
private data class Slot(val date: LocalDate, val type: String) {
    val name get() = "${mealTypeLabel(type)} del ${date.format(longDay)}"
}

/** La semana entera en una pizarra: comida y cena a la vista; desayuno y merienda se despliegan por día. */
@Composable
internal fun MenuScreen(
    menuItems: List<MenuItemEntity>,
    recipes: List<RecipeEntity>,
    recipeCovers: Map<String, String>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onAssignToMenu: (date: String, recipeId: String, mealType: String) -> Unit,
    onRemoveFromMenu: (MenuItemEntity) -> Unit,
    onNavigateToRecipe: (String) -> Unit,
    canMakeShoppingList: Boolean,
    makingShoppingList: Boolean,
    onMakeShoppingList: (monday: LocalDate, another: Boolean, free: () -> Boolean, onExisting: (ShoppingListEntity) -> Unit) -> Unit,
    onOpenShoppingList: (String) -> Unit
) {
    var weekOffset by remember { mutableIntStateOf(0) }
    val today = LocalDate.now()
    val monday = today.with(DayOfWeek.MONDAY).plusWeeks(weekOffset.toLong())
    val week = remember(menuItems, monday) { weekMenu(menuItems, monday) }
    var assigning by remember { mutableStateOf<Slot?>(null) }
    var options by remember { mutableStateOf<MenuItemEntity?>(null) }
    // Con el permiso como clave: sin él, «Crear otra» lo rechazaría el servidor
    var alreadyMade by remember(canMakeShoppingList) { mutableStateOf<Pair<LocalDate, ShoppingListEntity>?>(null) }
    // Al salir de aquí y volver, esta pantalla es otra: lo que se pidió desde la de antes ya no sabe qué se está haciendo
    var here by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { here = false } }
    fun free(week: LocalDate): () -> Boolean =
        { here && assigning == null && options == null && week == today.with(DayOfWeek.MONDAY).plusWeeks(weekOffset.toLong()) }

    PullToRefreshBox(isRefreshing, onRefresh, Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xl).padding(bottom = Spacing.xl)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                IconButton({ weekOffset-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Semana anterior") }
                Text(
                    weekLabel(monday, today), Modifier.weight(1f).semantics { heading() }, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp)
                )
                IconButton({ weekOffset++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Semana siguiente") }
            }
            FramedBoard(Modifier.fillMaxWidth()) {
                val board = LocalBoardColors.current
                Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 4.dp)) {
                    Row(Modifier.padding(start = 42.dp, end = 54.dp, bottom = 2.dp, top = 2.dp), Arrangement.spacedBy(6.dp)) {
                        listOf("Comida", "Cena").forEach {
                            Text(it, Modifier.weight(1f), color = board.chalkMuted, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp))
                        }
                    }
                    week.forEach { day ->
                        HorizontalDivider(color = board.chalk.copy(alpha = 0.1f))
                        DayRow(day, day.date == today, recipes, onEmpty = { assigning = Slot(day.date, it) }, onDish = { options = it })
                    }
                }
            }
            AnimatedVisibility(weekOffset != 0, Modifier.align(Alignment.CenterHorizontally)) {
                TextButton({ weekOffset = 0 }) { Text("Volver a esta semana") }
            }
            if (canMakeShoppingList) {
                val hasRecipes = week.any { day -> day.dishes.any { it.recipeId != null } }
                Button(
                    onClick = { onMakeShoppingList(monday, false, free(monday)) { alreadyMade = monday to it } },
                    enabled = hasRecipes && !makingShoppingList,
                    modifier = Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Outlined.ShoppingBasket, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (makingShoppingList) "Preparando la lista…" else "Generar lista de la compra",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp)
                    )
                }
                Text(
                    if (hasRecipes) "Junta los ingredientes de lo planificado." else "Antes, planifica alguna receta esta semana.",
                    Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    assigning?.let { slot ->
        PickRecipeSheet(slot.name, recipes, recipeCovers, onDismiss = { assigning = null }) { recipe ->
            onAssignToMenu(slot.date.toString(), recipe.id, slot.type)
            assigning = null
        }
    }
    alreadyMade?.let { (week, list) ->
        AlertDialog(
            onDismissRequest = { alreadyMade = null },
            title = { Text("Ya hay una lista de esta semana: «${list.name}»") },
            text = { Text("Si añades recetas al menú, la lista que ya tienes no cambia sola.") },
            confirmButton = {
                TextButton(onClick = { alreadyMade = null; onOpenShoppingList(list.id) }) { Text("Abrir lista") }
            },
            dismissButton = {
                FlowRow(horizontalArrangement = Arrangement.End) { // con la letra grande no caben los dos en una línea
                    TextButton(onClick = { alreadyMade = null }) { Text("Cancelar") }
                    TextButton(onClick = { alreadyMade = null; onMakeShoppingList(week, true, free(week)) {} }) { Text("Crear otra") }
                }
            }
        )
    }
    options?.let { item ->
        val recipe = recipes.firstOrNull { it.id == item.recipeId }
        val slot = runCatching { Slot(LocalDate.parse(item.plannedDate.take(10)), item.mealType) }.getOrNull()
        @Composable
        fun entry(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, action: () -> Unit) = ListItem(
            headlineContent = { Text(text) }, leadingContent = { Icon(icon, contentDescription = null, tint = tint) },
            colors = clearRow(), modifier = Modifier.clickable { options = null; action() }
        )
        ModalBottomSheet({ options = null }) {
            Column(Modifier.padding(bottom = Spacing.xxl)) {
                Text(dishTitle(item, recipes), Modifier.padding(horizontal = 16.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                slot?.let { Text(it.name, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
                recipe?.let { entry("Ver receta", Icons.AutoMirrored.Filled.MenuBook) { onNavigateToRecipe(it.id) } }
                slot?.let { entry("Añadir otro plato", Icons.Filled.Add) { assigning = it } }
                entry("Quitar del menú", Icons.Filled.DeleteOutline, MaterialTheme.colorScheme.error) { onRemoveFromMenu(item) }
            }
        }
    }
}

@Composable
private fun DayRow(day: DayMenu, isToday: Boolean, recipes: List<RecipeEntity>, onEmpty: (String) -> Unit, onDish: (MenuItemEntity) -> Unit) {
    val board = LocalBoardColors.current
    val type = MaterialTheme.typography
    val longName = day.date.format(longDay)
    var open by remember(day.date) { mutableStateOf(isToday) }
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(240), label = "expand")
    val dayInk = if (isToday) board.active else board.chalk
    val extras = day.of("BREAKFAST") + day.of("SNACK") + day.others

    @Composable
    fun dishes(mealType: String, list: List<MenuItemEntity>, modifier: Modifier, small: Boolean = false) = Column(modifier) {
        val style = if (small) type.bodyMedium else type.bodyLarge.copy(fontSize = 15.sp, lineHeight = 18.sp)
        if (list.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { onEmpty(mealType) }.heightIn(min = 48.dp)
                    .clearAndSetSemantics { contentDescription = "${mealTypeLabel(mealType)} del $longName, sin planificar. Planificar" },
                Alignment.CenterStart
            ) { Spacer(Modifier.size(44.dp, 2.dp).drawBehind { dashes(board.chalk.copy(alpha = 0.4f)) }) }
        }
        list.forEach { item ->
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { onDish(item) }.heightIn(min = 48.dp)
                    .clearAndSetSemantics { contentDescription = "${mealTypeLabel(item.mealType)} del $longName: ${dishTitle(item, recipes)}" },
                Alignment.CenterStart
            ) { Text(dishTitle(item, recipes), style = style.copy(hyphens = Hyphens.Auto)) }
        }
    }

    Column(
        // El recuadro se sale de la fila: antes de animateContentSize, que recorta
        Modifier.fillMaxWidth()
            .then(if (isToday) Modifier.drawBehind { todayFrame(board.active) } else Modifier)
            .animateContentSize(tween(240))
            .padding(vertical = if (isToday) 6.dp else 2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.widthIn(min = 36.dp).padding(start = 8.dp).clearAndSetSemantics { contentDescription = if (isToday) "Hoy, $longName" else longName }) {
                Text("${DAY_LETTERS[day.date.dayOfWeek.value - 1]}", color = dayInk, style = type.titleMedium.copy(fontSize = 17.sp, lineHeight = 18.sp))
                Text("${day.date.dayOfMonth}", color = if (isToday) board.active else board.chalkMuted, style = type.bodySmall)
            }
            dishes("LUNCH", day.of("LUNCH"), Modifier.weight(1f))
            dishes("DINNER", day.of("DINNER"), Modifier.weight(1f))
            IconButton({ open = !open }, Modifier.size(48.dp)) {
                Icon(
                    Icons.Filled.ExpandMore,
                    contentDescription = (if (open) "Ocultar" else "Ver") + " desayuno y merienda del $longName" + if (extras.isEmpty()) "" else ", hay algo planificado",
                    Modifier.graphicsLayer { rotationZ = turn },
                    // En tiza viva si dentro hay algo: cerrado no se sabría
                    tint = if (extras.isEmpty()) board.chalkMuted.copy(alpha = 0.7f) else board.chalk
                )
            }
        }
        if (open) {
            (listOf("BREAKFAST" to day.of("BREAKFAST"), "SNACK" to day.of("SNACK")) + day.others.groupBy { it.mealType }.toList()).forEach { (mealType, list) ->
                Row(Modifier.padding(start = 42.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(mealTypeLabel(mealType), Modifier.widthIn(min = 76.dp).padding(end = 10.dp), softWrap = false, color = board.chalkMuted, style = type.labelLarge.copy(fontSize = 13.sp))
                    dishes(mealType, list, Modifier.weight(1f), small = true)
                }
            }
        }
    }
}

/** Hoy, recuadrado a pulso con tiza de color. */
private fun DrawScope.todayFrame(color: Color) = chalk {
    val out = 5.dp.toPx()
    val wobble = 2.dp.toPx()
    val (w, h) = size.width + out to size.height
    val path = Path().apply {
        moveTo(-out, wobble)
        quadraticTo(w * 0.5f, -wobble, w - wobble, wobble / 2)
        quadraticTo(w + wobble, h * 0.5f, w - wobble / 2, h - wobble)
        quadraticTo(w * 0.4f, h + wobble, -out + wobble, h - wobble / 2)
        quadraticTo(-out - wobble, h * 0.45f, -out, 0f)
    }
    drawPath(path, color, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** El hueco ya dice día y comida: solo queda elegir la receta. */
@Composable
private fun PickRecipeSheet(title: String, recipes: List<RecipeEntity>, covers: Map<String, String>, onDismiss: () -> Unit, onPick: (RecipeEntity) -> Unit) {
    var query by remember { mutableStateOf("") }
    val wanted = ShoppingSuggestions.normalize(query)
    val found = remember(wanted, recipes) { recipes.filter { wanted in ShoppingSuggestions.normalize(it.title) } }
    ModalBottomSheet(onDismiss) {
        Text(title, Modifier.padding(horizontal = 20.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        SearchField(query, { query = it }, "Buscar receta", Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
        LazyColumn(Modifier.heightIn(max = 420.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (found.isEmpty()) {
                item {
                    Text(
                        if (recipes.isEmpty()) "Primero guarda alguna receta en el recetario" else "Sin resultados para «${query.trim()}»",
                        Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(found, key = { it.id }) { recipe ->
                ListItem(
                    headlineContent = { Text(recipe.title) },
                    supportingContent = totalTime(recipe)?.let { { Text(it) } },
                    leadingContent = { RecipeThumb(covers[recipe.id], size = 48.dp, title = recipe.title) },
                    colors = clearRow(),
                    modifier = Modifier.padding(horizontal = 4.dp).clickable { onPick(recipe) }
                )
            }
        }
    }
}
