@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package org.gipsybuho.recetasfamiliares.ui

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import coil3.compose.AsyncImage
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.launch
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipePhotoEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.shopping.ShoppingSuggestions
import org.gipsybuho.recetasfamiliares.ui.theme.LocalBoardColors

/** Lo que se va marcando con la receta abierta. Lo comparten el detalle y el modo cocina. */
@Stable
internal class Preparation(recipe: RecipeEntity) {
    val written: Int? = recipe.servings?.takeIf { it > 0 }
    var servings: Int? by mutableStateOf(written)
    var ready: Set<String> by mutableStateOf(emptySet())
    val rating = RatingForm()

    fun quantityOf(ingredient: RecipeIngredientEntity): Double? = scaled(ingredient.quantity, written, servings)
    fun toggle(ingredient: RecipeIngredientEntity) {
        ready = if (ingredient.id in ready) ready - ingredient.id else ready + ingredient.id
    }
}

/** El contenido llega hasta los bordes; [darkIcons], para la hora sobre papel. Al salir, todo vuelve a como estaba. */
@Composable
internal fun BehindSystemBars(darkIcons: Boolean) {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    DisposableEffect(window) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        onDispose {
            // Desde Android 15 el contenido llega siempre hasta los bordes: no hay nada que devolver
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                WindowCompat.setDecorFitsSystemWindows(window, true)
                // Aquí Android se queda los márgenes y ya no avisa: sin esto, Compose seguiría sumando los últimos
                ViewCompat.dispatchApplyWindowInsets(view, WindowInsetsCompat.CONSUMED)
            }
        }
    }
    // Aparte: al pasar de claro a oscuro, o al revés, el tema vuelve a pintar la barra, y lo de antes ya no es lo que hay que devolver
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    DisposableEffect(window, darkTheme) {
        val controller = WindowCompat.getInsetsController(window, view)
        val lightStatus = controller.isAppearanceLightStatusBars
        val status = window.statusBarColor
        window.statusBarColor = Color.Transparent.toArgb()
        onDispose {
            controller.isAppearanceLightStatusBars = lightStatus
            window.statusBarColor = status
        }
    }
    SideEffect { WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = darkIcons }
}

private val SheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
private val SheetPadding = 20.dp

@Composable
internal fun RecipeDetail(
    recipe: RecipeEntity,
    viewModel: RecetasViewModel,
    preparation: Preparation,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onEdit: (List<RecipeIngredientEntity>, List<RecipeStepEntity>) -> Unit,
    onDelete: () -> Unit,
    onCookingMode: () -> Unit,
    covered: Boolean = false,
    exists: Boolean = true, // false si otra persona la ha borrado: se sigue viendo lo que había
) {
    val context = LocalContext.current
    val readIngredients by remember(recipe.id) { viewModel.ingredientsFor(recipe.id) }.collectAsState<List<RecipeIngredientEntity>, List<RecipeIngredientEntity>?>(null)
    val readSteps by remember(recipe.id) { viewModel.stepsFor(recipe.id) }.collectAsState<List<RecipeStepEntity>, List<RecipeStepEntity>?>(null)
    val ingredients = readIngredients.orEmpty()
    val steps = readSteps.orEmpty()
    val photos by viewModel.photosFor(recipe.id).collectAsState(initial = emptyList())
    val ratings by viewModel.recipeRatings.collectAsState()
    val household by viewModel.household.collectAsState()
    val canShop by viewModel.isAdmin.collectAsState()
    val home = household?.takeIf { it.familyId == recipe.familyId } // de otra familia es como sin leer
    var showMenu by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val paper = colors.surfaceContainerLow
    val today = LocalDate.now()

    var downloaded by remember(recipe.id) { mutableStateOf<List<RecipePhotoEntity>?>(null) } // null: aún no ha acabado
    LaunchedEffect(recipe.id) {
        viewModel.loadPhotos(recipe.id) { downloaded = it }
        viewModel.loadRatings(recipe.id)
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { viewModel.launchUploadPhoto(context, recipe.id, it) }
    }

    // Pasada la foto, los botones se quedan en una barra de papel: encima del texto lo taparían
    val list = rememberLazyListState()
    val density = LocalDensity.current
    val pastPhoto by remember(density) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > with(density) { 220.dp.toPx() } } }
    if (!covered) BehindSystemBars(darkIcons = pastPhoto && paper.luminance() > 0.5f)

    Box(modifier.fillMaxSize().background(paper)) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 116.dp)) {
            item(key = "portada") {
                Box {
                    Hero(recipe.title, photos.firstOrNull()?.url, onAddPhoto = { photoPicker.launch("image/*") })
                    Column(
                        Modifier
                            .padding(top = 290.dp)
                            .fillMaxWidth()
                            .background(paper, SheetShape)
                            .padding(start = SheetPadding, end = SheetPadding, top = 20.dp)
                    ) {
                        Text(recipe.title, Modifier.semantics { heading() }, style = type.headlineLarge.copy(fontSize = 31.sp, lineHeight = 34.sp))
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            val origin = listOfNotNull(
                                creatorLabel(recipe)?.let { "De $it" },
                                photos.size.takeIf { it > 0 }?.let { if (it == 1) "1 foto" else "$it fotos" }
                            )
                            Text(origin.joinToString(" · "), Modifier.weight(1f), color = colors.onSurfaceVariant, style = type.bodyMedium)
                            if (ratings.isNotEmpty()) {
                                val average = ratings.map { it.stars }.average()
                                val label = String.format(Locale.forLanguageTag("es"), "%.1f", average)
                                Row(
                                    Modifier.clearAndSetSemantics { contentDescription = "Valoración media: $label de 5" },
                                    Arrangement.spacedBy(4.dp), Alignment.CenterVertically
                                ) {
                                    StarRow(Math.round(average).toInt(), interactive = false)
                                    Text(label, style = type.labelLarge)
                                }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            recipe.prepMinutes?.takeIf { it > 0 }?.let { FactTag { Text("Prep. ${minutesLabel(it)}") } }
                            recipe.cookMinutes?.takeIf { it > 0 }?.let { FactTag { Text("Fuego ${minutesLabel(it)}") } }
                            recipe.difficulty?.let { FactTag { Text(difficultyLabel(it)) } }
                        }
                        recipe.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, Modifier.padding(top = 14.dp), color = colors.onSurfaceVariant, style = type.bodyLarge)
                        }
                        if (preparation.servings != null) ServingsStepper(preparation)
                    }
                }
            }
            val pantry = home?.stock.orEmpty().let { atHome ->
                if (atHome.isEmpty()) emptyMap() else ingredients.associate { it.id to pantryState(it.name, preparation.quantityOf(it), it.unit, atHome, today) }
            }
            item(key = "ingredientes") {
                val atHome = pantry.values.count { it == PantryState.HOME || it == PantryState.LOW }
                Section("Ingredientes", if (pantry.isEmpty()) null else "$atHome de ${ingredients.size} en casa")
                if (ingredients.isEmpty()) Nothing("Esta receta aún no tiene ingredientes")
            }
            items(ingredients, key = { "i" + it.id }) { ingredient ->
                // Con la despensa vacía también se puede apuntar; sin cargar, aún no se sabe qué falta
                val offered = canShop && home != null && pantry[ingredient.id] != PantryState.HOME
                IngredientLine(
                    ingredient, preparation, pantry[ingredient.id],
                    listed = ShoppingSuggestions.normalize(ingredient.name) in home?.listed.orEmpty(),
                    onAddToList = if (!offered) null else {
                        { viewModel.addMissingToShopping(recipe.familyId, ingredient.name, preparation.quantityOf(ingredient), ingredient.unit) }
                    },
                    modifier = Modifier.padding(horizontal = SheetPadding)
                )
            }
            item(key = "pasos") {
                val timers = steps.count { it.timerMinutes != null }
                val count = if (steps.size == 1) "1 paso" else "${steps.size} pasos"
                Section("Preparación", if (steps.isEmpty()) null else if (timers == 0) count else "$count · $timers con temporizador")
                if (steps.isEmpty()) Nothing("Esta receta aún no tiene pasos")
            }
            items(steps, key = { "p" + it.id }) { StepLine(it) }
            // También con una sola: aquí es donde se borra
            if (photos.isNotEmpty()) {
                item(key = "fotos") {
                    Section("Fotos", "${photos.size}")
                    LazyRow(contentPadding = PaddingValues(horizontal = SheetPadding, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        items(photos, key = { it.id }) { photo -> PhotoThumbnail(photo, onChanged = { viewModel.teller()(CHANGED_MEANWHILE) }, onDelete = { viewModel.deletePhoto(photo) }) }
                    }
                }
            }
            item(key = "valoraciones") {
                Section("Valoraciones", if (ratings.isEmpty()) null else "${ratings.size}")
                Box(Modifier.padding(horizontal = SheetPadding)) {
                    RatingsSection(
                        ratings, viewModel.myUserId, preparation.rating,
                        onSubmit = { stars, comment, existingId, onDone, onError ->
                            viewModel.submitRating(recipe.id, stars, comment, existingId, onDone, onError)
                        },
                        onDelete = { ratingId, onDone, onError -> viewModel.deleteRating(recipe.id, ratingId, onDone, onError) },
                        onChanged = { viewModel.teller()(CHANGED_MEANWHILE) }
                    )
                }
            }
        }
        // El final de la hoja se funde bajo el botón
        Spacer(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(104.dp)
                .background(Brush.verticalGradient(0f to paper.copy(alpha = 0f), 0.62f to paper))
        )
        HeroBar(recipe, viewModel, pastPhoto, onBack, onMenu = { showMenu = true }, Modifier.align(Alignment.TopCenter))
        if (steps.isNotEmpty() || ingredients.isNotEmpty()) {
            ExtendedFloatingActionButton(
                onClick = onCookingMode,
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = 14.dp).height(58.dp),
                shape = RoundedCornerShape(18.dp),
                containerColor = colors.primary, contentColor = colors.onPrimary,
                // El lector de pantalla solo dice lo del icono
                icon = { Icon(Icons.Filled.PlayArrow, contentDescription = "Cocinar") },
                text = { Text("Cocinar", style = type.labelLarge.copy(fontSize = 16.sp)) }
            )
        }
    }
    if (confirmingDelete && readIngredients != null && readSteps != null) {
        val content = Triple(recipe.seen(), ingredients.map { it.seen() }, steps.map { it.seen() })
        val asked = remember { content }
        // Las fotos se descargan al abrir la receta, y que lleguen no es que alguien la haya cambiado. Cualquier otra, sí
        val known = remember { photos.map { it.seen() } }
        val morePhotos = downloaded?.map { it.seen() }?.let { first -> photos.any { it.seen() !in known && it.seen() !in first } } == true
        OnlyIfUnchanged(asked to false, (content to morePhotos).takeIf { exists }, onChanged = { confirmingDelete = false; viewModel.tellRecipeChanged(recipe.id) }) {
            ConfirmDelete(
                title = "¿Eliminar receta?",
                text = "«${recipe.title}» se eliminará para toda la familia.",
                onDismiss = { confirmingDelete = false },
                onConfirm = { confirmingDelete = false; onDelete() }
            )
        }
    }
    if (showMenu) {
        RecipeMenu(
            recipe, ingredients, steps, viewModel, context,
            onAddPhoto = { photoPicker.launch("image/*") },
            onEdit = { onEdit(ingredients, steps) }, onDelete = { confirmingDelete = true },
            onDismiss = { showMenu = false }
        )
    }
}

@Composable
private fun Hero(title: String, photoUrl: String?, onAddPhoto: () -> Unit) {
    val board = LocalBoardColors.current
    val shade = Modifier.drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0f to Color(0x800A0E0C), 0.32f to Color.Transparent, 0.85f to Color.Transparent, 0.9f to Color(0x40281808)))
    }
    Box(Modifier.fillMaxWidth().height(322.dp).then(shade)) {
        if (photoUrl != null) {
            AsyncImage(photoUrl, contentDescription = "Foto de $title", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize().boardSurface(board.slate), Alignment.Center) {
                ChalkDrawing(title, Modifier.padding(top = 24.dp).size(150.dp))
                TextButton(onClick = onAddPhoto, Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp)) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null, Modifier.size(18.dp), tint = board.link)
                    Spacer(Modifier.width(6.dp))
                    Text("Añadir una foto", color = board.link)
                }
            }
        }
    }
}

/** Botones redondos sobre la foto: atrás, favorita y más opciones. Se quedan al desplazar la hoja. */
@Composable
private fun HeroBar(recipe: RecipeEntity, viewModel: RecetasViewModel, onPaper: Boolean, onBack: () -> Unit, onMenu: () -> Unit, modifier: Modifier) {
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val scope = rememberCoroutineScope()
    val favorite by viewModel.isFavorite(recipe.id).collectAsState(initial = false)
    val scale = remember { Animatable(1f) }
    val paper = MaterialTheme.colorScheme.surfaceContainerLow
    val bar by animateColorAsState(if (onPaper) paper else paper.copy(alpha = 0f), label = "bar")
    Row(
        modifier.fillMaxWidth().background(bar).statusBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically
    ) {
        RoundButton(Icons.AutoMirrored.Filled.ArrowBack, "Volver", onBack)
        Box(Modifier.weight(1f)) {
            androidx.compose.animation.AnimatedVisibility(onPaper, enter = fadeIn(), exit = fadeOut()) {
                Text(recipe.title, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        RoundButton(
            if (favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            if (favorite) "Quitar favorito" else "Añadir favorito",
            onClick = {
                viewModel.toggleFavorite(recipe.id)
                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch {
                    scale.animateTo(1.35f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
                    scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy))
                }
            },
            iconModifier = Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        )
        RoundButton(Icons.Filled.MoreVert, "Más opciones", onMenu)
    }
}

@Composable
private fun RoundButton(icon: ImageVector, description: String, onClick: () -> Unit, iconModifier: Modifier = Modifier) {
    IconButton(onClick) {
        Box(Modifier.size(44.dp).background(Color(0x99141A18), CircleShape), Alignment.Center) {
            Icon(icon, contentDescription = description, iconModifier, tint = Color.White)
        }
    }
}

@Composable
private fun ServingsStepper(preparation: Preparation) {
    val colors = MaterialTheme.colorScheme
    val servings = preparation.servings ?: return
    val written = preparation.written
    @Composable
    fun step(icon: ImageVector, description: String, to: Int) {
        val enabled = to in 1..100
        IconButton(onClick = { preparation.servings = to }, enabled = enabled) {
            Box(Modifier.size(40.dp).border(1.5.dp, colors.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f), CircleShape), Alignment.Center) {
                Icon(icon, contentDescription = description, Modifier.size(20.dp))
            }
        }
    }
    Row(
        Modifier
            .padding(top = 16.dp)
            .fillMaxWidth()
            .background(lerp(colors.surfaceContainerLow, colors.background, 0.38f), RoundedCornerShape(14.dp))
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Raciones", style = MaterialTheme.typography.titleSmall)
            if (servings != written) {
                Text(
                    "Escrita para $written", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall
                )
            }
        }
        step(Icons.Filled.Remove, "Una ración menos", servings - 1)
        AnimatedContent(servings, label = "servings") {
            Text(
                "$it", Modifier.widthIn(min = 34.dp).clearAndSetSemantics { contentDescription = if (it == 1) "1 ración" else "$it raciones" },
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        step(Icons.Filled.Add, "Una ración más", servings + 1)
    }
}

@Composable
private fun Section(title: String, detail: String?) {
    Row(Modifier.fillMaxWidth().padding(start = SheetPadding, end = SheetPadding, top = 20.dp, bottom = 4.dp), Arrangement.SpaceBetween) {
        Text(title, Modifier.alignByBaseline().semantics { heading() }, style = MaterialTheme.typography.headlineSmall.copy(fontSize = 23.sp))
        detail?.let { Text(it, Modifier.alignByBaseline(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun Nothing(text: String) = Text(
    text, Modifier.padding(horizontal = SheetPadding, vertical = 8.dp),
    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
)

/** Un ingrediente. Al tocarlo se tacha con tiza; el círculo dice si está en casa: continuo sí, discontinuo no. */
@Composable
internal fun IngredientLine(
    ingredient: RecipeIngredientEntity,
    preparation: Preparation,
    pantry: PantryState?,
    listed: Boolean,
    onAddToList: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val ready = ingredient.id in preparation.ready
    val struck by animateFloatAsState(if (ready) 1f else 0f, tween(240), label = "strike")
    val ink by animateColorAsState(if (ready) colors.onSurfaceVariant else colors.onSurface, tween(240), label = "ink")
    val missing = pantry != null && pantry != PantryState.HOME
    val quantity = quantityLabel(preparation.quantityOf(ingredient), ingredient.unit)
    @Composable
    fun amount(modifier: Modifier = Modifier) = Text(
        quantity, modifier.padding(start = 8.dp), color = ink, style = type.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
    )
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val offer = onAddToList != null && !ready
        Row(
            Modifier
                .weight(1f)
                .toggleable(ready, role = Role.Checkbox) { preparation.toggle(ingredient) }
                .semantics {
                    // Con el botón de por medio, la cantidad queda fuera de la casilla: se dice aquí. Si falta, ya lo dice el texto
                    stateDescription = listOfNotNull(if (ready) "preparado" else "sin preparar", quantity.takeIf { offer && it.isNotEmpty() }).joinToString(", ")
                }
                .heightIn(min = 48.dp)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CheckRing(struck, ink, dashed = missing)
            Row(
                Modifier.weight(1f).padding(start = 14.dp).chalkStrike(struck, colors.primary),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    buildAnnotatedString {
                        append(ingredient.name)
                        if (missing) withStyle(SpanStyle(color = colors.onSurfaceVariant, fontSize = 14.sp)) { append(" · ${pantry.note}") }
                        ingredient.note?.takeIf { it.isNotBlank() }?.let {
                            withStyle(SpanStyle(color = colors.onSurfaceVariant, fontSize = 14.sp)) { append("\n$it") }
                        }
                    },
                    Modifier.weight(1f), color = ink, style = type.bodyLarge.copy(hyphens = Hyphens.Auto)
                )
                if (!offer) amount()
            }
        }
        if (onAddToList != null && !ready) {
            TextButton(
                onAddToList, enabled = !listed, contentPadding = PaddingValues(horizontal = 8.dp),
                colors = ButtonDefaults.textButtonColors(disabledContentColor = colors.onSurfaceVariant)
            ) {
                if (listed) Text("En la lista", Modifier.clearAndSetSemantics { contentDescription = "${ingredient.name}, en la lista de la compra" }) else {
                    Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(18.dp))
                    Text("Lista", Modifier.clearAndSetSemantics { contentDescription = "Añadir ${ingredient.name} a la lista de la compra" })
                }
            }
            amount(Modifier.clearAndSetSemantics {})
        }
    }
    HorizontalDivider(modifier, color = colors.outlineVariant.copy(alpha = 0.5f))
}

@Composable
private fun StepLine(step: RecipeStepEntity) {
    val board = LocalBoardColors.current
    val type = MaterialTheme.typography
    Column(Modifier.padding(horizontal = SheetPadding)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            Text("${step.position}", Modifier.width(34.dp), color = MaterialTheme.colorScheme.primary, style = type.titleLarge.copy(fontSize = 22.sp))
            Column {
                Text(step.instruction, style = type.bodyLarge)
                step.timerMinutes?.let {
                    Row(
                        Modifier.padding(top = 6.dp).background(board.slate, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
                        Arrangement.spacedBy(4.dp), Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Timer, contentDescription = null, Modifier.size(16.dp), tint = board.chalk)
                        Text(minutesLabel(it), color = board.chalk, style = type.labelLarge.copy(fontSize = 13.sp))
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

@Composable
private fun RecipeMenu(
    recipe: RecipeEntity,
    ingredients: List<RecipeIngredientEntity>,
    steps: List<RecipeStepEntity>,
    viewModel: RecetasViewModel,
    context: Context,
    onAddPhoto: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val families by viewModel.families.collectAsState()
    val activeFamilyId by viewModel.activeFamilyId.collectAsState()
    val copyTargets = families.filter { it.id != activeFamilyId && (it.role == "OWNER" || it.role == "ADMIN") }
    var choosingFamily by remember { mutableStateOf(false) }
    @Composable
    fun entry(text: String, icon: ImageVector, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, action: () -> Unit) = ListItem(
        headlineContent = { Text(text) },
        leadingContent = { Icon(icon, contentDescription = null, tint = tint) },
        colors = clearRow(),
        modifier = Modifier.clickable { onDismiss(); action() }
    )
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = Spacing.xxl)) {
            if (choosingFamily) {
                Text(
                    "La receta y sus fotos se copiarán a la familia elegida.", Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
                )
                copyTargets.forEach { family ->
                    ListItem(
                        headlineContent = { Text(family.name) },
                        supportingContent = { Text(familyRoleLabel(family.role)) },
                        leadingContent = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        colors = clearRow(),
                        modifier = Modifier.clickable { onDismiss(); viewModel.copyRecipeToFamily(recipe.id, family.id) }
                    )
                }
            } else {
                entry("Editar", Icons.Filled.Edit, action = onEdit)
                entry("Añadir foto", Icons.Outlined.PhotoCamera, action = onAddPhoto)
                entry("Compartir", Icons.Filled.Share) { shareRecipe(context, recipe, ingredients, steps) }
                entry("Buscar en la web", Icons.Filled.Search) { searchRecipeOnWeb(context, recipe.title) }
                if (copyTargets.isNotEmpty()) {
                    ListItem(
                        headlineContent = { Text("Copiar a otra familia") },
                        leadingContent = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        colors = clearRow(),
                        modifier = Modifier.clickable { choosingFamily = true }
                    )
                }
                entry("Eliminar", Icons.Filled.Delete, tint = MaterialTheme.colorScheme.error, action = onDelete)
            }
        }
    }
}
