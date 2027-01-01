@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.animation.ExperimentalSharedTransitionApi::class
)

package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import org.gipsybuho.recetasfamiliares.R
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity

@Composable
internal fun RecipeList(
    recipes: List<RecipeEntity>,
    modifier: Modifier,
    viewModel: RecetasViewModel,
    onRefresh: () -> Unit,
    openRecipeId: String? = null,
    onRecipeOpened: () -> Unit = {},
    filterByStock: Boolean = false,
    onToggleStockFilter: () -> Unit = {},
    onPlan: () -> Unit = {},
    onFullScreen: (Boolean) -> Unit = {},
    covered: Boolean = false, // la tapa la búsqueda, o se está yendo: sigue abierta, pero sin ocupar la pantalla
) {
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    // Con la familia como clave: lo abierto de la anterior no se queda a la vista. Los formularios sí, con lo escrito.
    val activeFamilyId by viewModel.activeFamilyId.collectAsState()
    var selectedRecipe by remember(activeFamilyId) { mutableStateOf<RecipeEntity?>(null) }
    var editingRecipe by remember { mutableStateOf<RecipeEntity?>(null) }
    var editingIngredients by remember { mutableStateOf<List<RecipeIngredientEntity>>(emptyList()) }
    var editingSteps by remember { mutableStateOf<List<RecipeStepEntity>>(emptyList()) }
    var showCreateForm by remember { mutableStateOf(false) }
    var cookingMode by remember(activeFamilyId) { mutableStateOf(false) }
    var filters by remember { mutableStateOf(RecipeFilters()) }

    // Desde el menú o la búsqueda se abre aunque el filtro de la despensa la esconda
    val allRecipes = viewModel.recipes.collectOf(activeFamilyId, RecipeEntity::familyId)
    LaunchedEffect(openRecipeId, recipes, allRecipes) {
        (recipes + allRecipes).find { it.id == openRecipeId }?.let { selectedRecipe = it; onRecipeOpened() }
    }

    fun current(opened: RecipeEntity) = allRecipes.find { it.id == opened.id } ?: opened // como está ahora, no como se abrió

    val preparation = remember(selectedRecipe?.id) { selectedRecipe?.let(::Preparation) }
    DisposableEffect(preparation) {
        val tell = viewModel.teller()
        onDispose { preparation?.rating?.sending?.leave(tell) }
    }

    // La receta abierta y el modo cocina ocupan la pantalla entera, sin las barras de la aplicación
    val fullScreen = !covered && selectedRecipe != null && editingRecipe == null && !showCreateForm
    DisposableEffect(fullScreen) {
        onFullScreen(fullScreen)
        onDispose { onFullScreen(false) }
    }

    if (fullScreen && !cookingMode) BackHandler { selectedRecipe = null }

    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = modifier) {
        when {
            showCreateForm -> Column(Modifier.padding(Spacing.xl)) {
                RecipeForm(
                    initial = null, initialIngredients = emptyList(), initialSteps = emptyList(),
                    viewModel = viewModel,
                    onSaved = { showCreateForm = false },
                    onCancel = { showCreateForm = false }
                )
            }
            editingRecipe != null -> Column(Modifier.padding(Spacing.xl)) {
                RecipeForm(
                    initial = editingRecipe, initialIngredients = editingIngredients,
                    initialSteps = editingSteps, viewModel = viewModel,
                    onSaved = { editingRecipe = null; selectedRecipe = null },
                    onCancel = { editingRecipe = null }
                )
            }
            cookingMode && selectedRecipe != null && preparation != null -> CookingScreen(
                recipe = current(selectedRecipe!!), viewModel = viewModel, preparation = preparation,
                onExit = { cookingMode = false }
            )
            // Con la familia como clave, lo de la anterior no se despide con la animación
            else -> key(activeFamilyId) { SharedTransitionLayout(Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = selectedRecipe,
                    transitionSpec = {
                        fadeIn(tween(300)) + slideInHorizontally { it / 6 } togetherWith
                            fadeOut(tween(250)) + slideOutHorizontally { -it / 6 }
                    },
                    label = "recipeNavTransition"
                ) { currentRecipe ->
                    fun bounds(id: String) = with(this@SharedTransitionLayout) {
                        @Composable { Modifier.sharedBounds(rememberSharedContentState("recipe_bounds_$id"), this@AnimatedContent) }
                    }
                    if (currentRecipe == null) {
                        RecipeBook(
                            recipes, viewModel, filters, { filters = it }, filterByStock, onToggleStockFilter,
                            onOpen = { selectedRecipe = it },
                            onCreate = { showCreateForm = true },
                            onPlan = onPlan,
                            cardModifier = { id -> bounds(id)() }
                        )
                    } else {
                        RecipeDetail(
                            recipe = current(currentRecipe),
                            viewModel = viewModel,
                            // Al pasar de una receta a otra, las barras son solo de la que llega
                            covered = covered || (selectedRecipe != null && selectedRecipe != currentRecipe),
                            // Al volver, la receta que se va conserva lo suyo mientras dura la animación
                            preparation = remember { preparation ?: Preparation(currentRecipe) },
                            modifier = bounds(currentRecipe.id)(),
                            onBack = { selectedRecipe = null },
                            onEdit = { ings, stps ->
                                editingIngredients = ings; editingSteps = stps
                                editingRecipe = current(currentRecipe)
                            },
                            onDelete = { viewModel.deleteRecipe(current(currentRecipe)); selectedRecipe = null },
                            onCookingMode = { cookingMode = true },
                            exists = allRecipes.any { it.id == currentRecipe.id }
                        )
                    }
                }
            } }
        }
    }
}

@Composable
private fun RecipeBook(
    recipes: List<RecipeEntity>,
    viewModel: RecetasViewModel,
    filters: RecipeFilters,
    onFilters: (RecipeFilters) -> Unit,
    filterByStock: Boolean,
    onToggleStockFilter: () -> Unit,
    onOpen: (RecipeEntity) -> Unit,
    onCreate: () -> Unit,
    onPlan: () -> Unit,
    cardModifier: @Composable (String) -> Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val hasMore by viewModel.recipeHasMore.collectAsState()
    val covers by viewModel.recipeCovers.collectAsState()
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val ingredientNames by viewModel.ingredientNames.collectAsState()
    val activeFamilyId by viewModel.activeFamilyId.collectAsState()
    val allRecipes = viewModel.recipes.collectOf(activeFamilyId, RecipeEntity::familyId)
    val menu = viewModel.menuItems.collectOf(activeFamilyId, MenuItemEntity::familyId)
    val stock = viewModel.stockItems.collectOf(activeFamilyId, StockItemEntity::familyId)

    val shown = remember(recipes, ingredientNames, favoriteIds, filters) { filters.apply(recipes, ingredientNames, favoriteIds) }
    val narrowed = filters.narrowed || filterByStock
    val now = LocalDateTime.now()
    val meals = remember(menu, allRecipes, now.toLocalDate(), now.hour) { todayMeals(menu, allRecipes, now) }
    val soon = remember(stock, now.toLocalDate()) { useSoon(stock, now.toLocalDate()) }
    val margin = Modifier.padding(horizontal = Spacing.xl)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = Spacing.xs, bottom = 88.dp)) {
            // Al buscar se recoge la pizarra: los resultados quedarían debajo del teclado
            if (filters.query.isBlank()) {
                item(key = "hoy") {
                    TodayBoard(
                        now.toLocalDate(), meals, soon,
                        onOpenRecipe = { id -> allRecipes.firstOrNull { it.id == id }?.let(onOpen) },
                        onPlan = onPlan,
                        onCookWithStock = { if (!filterByStock) onToggleStockFilter() },
                        modifier = margin.animateItem()
                    )
                }
            }
            item(key = "buscar") { SearchField(filters.query, { onFilters(filters.copy(query = it)) }, "Buscar receta o ingrediente", margin.padding(top = Spacing.xl)) }
            item(key = "filtros") {
                Tags(filters, onFilters, narrowed, filterByStock, onToggleStockFilter, Modifier.padding(top = Spacing.md))
            }
            item(key = "orden") {
                Row(margin.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(
                        if (shown.size == 1) "1 receta" else "${shown.size} recetas",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OrderMenu(filters.order) { onFilters(filters.copy(order = it)) }
                }
            }
            when {
                recipes.isEmpty() && isRefreshing -> items(4, key = { "espera$it" }) { SkeletonRecipeCard(margin.padding(bottom = Spacing.lg)) }
                shown.isEmpty() && filters.query.isBlank() && !narrowed -> item(key = "vacio") {
                    LottieEmptyStateView(
                        lottieRes   = R.raw.lottie_chef,
                        title       = "Sin recetas aún",
                        subtitle    = "Empieza a guardar las recetas de tu familia y construid vuestro recetario",
                        actionLabel = "Crear primera receta",
                        onAction    = onCreate
                    )
                }
                shown.isEmpty() -> item(key = "nada") {
                    Text(
                        if (filters.query.isBlank()) "Ninguna receta cumple esos filtros"
                        else "Sin resultados para «${filters.query.trim()}»",
                        margin.fillMaxWidth().padding(vertical = Spacing.xxl), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> items(shown, key = { it.id }) { recipe ->
                    // derivedStateOf por item: un cambio de portada de UNA receta no debe
                    // recomponer el resto de fichas visibles (CLAUDE.md #11, recomposiciones costosas).
                    val coverUrl by remember(recipe.id) { derivedStateOf { covers[recipe.id] } }
                    RecipeCard(
                        recipe, coverUrl, favorite = recipe.id in favoriteIds,
                        onToggleFavorite = {
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleFavorite(recipe.id)
                        },
                        modifier = margin.padding(bottom = Spacing.lg).animateItem().then(cardModifier(recipe.id))
                    ) { onOpen(recipe) }
                }
            }
            if (hasMore && filters.query.isBlank()) {
                item(key = "mas") {
                    OutlinedButton(onClick = { viewModel.loadNextRecipePage() }, modifier = margin.fillMaxWidth()) { Text("Cargar más recetas") }
                }
            }
        }
        AddButton("Receta", "Nueva receta", onCreate, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun Tags(
    filters: RecipeFilters,
    onFilters: (RecipeFilters) -> Unit,
    narrowed: Boolean,
    filterByStock: Boolean,
    onToggleStockFilter: () -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.xl),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        FilterTag(!narrowed, onToggle = {
            onFilters(RecipeFilters(query = filters.query, order = filters.order))
            if (filterByStock) onToggleStockFilter()
        }) { Text("Todas") }
        FilterTag(filters.favorites, { onFilters(filters.copy(favorites = !filters.favorites)) }) {
            Icon(Icons.Outlined.FavoriteBorder, contentDescription = null, Modifier.size(18.dp))
            Text("Favoritas")
        }
        @Composable
        fun difficulty(value: String) = FilterTag(filters.difficulty == value, {
            onFilters(filters.copy(difficulty = value.takeIf { it != filters.difficulty }))
        }) { Text(difficultyLabel(value)) }
        difficulty("EASY")
        FilterTag(filters.quick, { onFilters(filters.copy(quick = !filters.quick)) }) { Text("Hasta 30 min") }
        FilterTag(filterByStock, onToggleStockFilter) { Text("Con lo que hay en casa") }
        difficulty("MEDIUM")
        difficulty("HARD")
    }
}

@Composable
private fun OrderMenu(order: RecipeOrder, onOrder: (RecipeOrder) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Cambiar el orden") { open = true }.heightIn(min = 48.dp).padding(horizontal = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(order.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(Icons.Filled.ExpandMore, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            RecipeOrder.entries.forEach { option ->
                DropdownMenuItem(text = { Text(option.label) }, onClick = { open = false; onOrder(option) })
            }
        }
    }
}

@Composable
private fun SkeletonRecipeCard(modifier: Modifier) {
    val alpha by rememberInfiniteTransition(label = "shimmer")
        .animateFloat(initialValue = 0.25f, targetValue = 0.65f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "alpha")
    val tone = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha / 4)
    Row(modifier.fillMaxWidth().paperCard().padding(10.dp), Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.size(84.dp).clip(RoundedCornerShape(8.dp)).background(tone))
        Column(Modifier.padding(top = Spacing.xs), Arrangement.spacedBy(Spacing.md)) {
            listOf(0.7f to 18.dp, 0.4f to 12.dp, 0.55f to 12.dp).forEach { (width, height) ->
                Spacer(Modifier.fillMaxWidth(width).height(height).clip(RoundedCornerShape(4.dp)).background(tone))
            }
        }
    }
}
