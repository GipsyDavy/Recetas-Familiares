package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.material3.LocalTextStyle
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Share
import androidx.compose.foundation.selection.toggleable
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SnackbarResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberTooltipState
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.runtime.snapshots.Snapshot
import androidx.work.WorkManager
import org.gipsybuho.recetasfamiliares.R
import org.gipsybuho.recetasfamiliares.core.SoundEffect
import org.gipsybuho.recetasfamiliares.core.SoundPlayer
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto
import org.gipsybuho.recetasfamiliares.ui.theme.BoardColors
import org.gipsybuho.recetasfamiliares.ui.theme.BoardSystemBar
import org.gipsybuho.recetasfamiliares.ui.theme.LocalBoardColors

/** Los cinco apartados. [section] es el nombre de sus novedades en el servidor. */
internal enum class MainTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector, val section: String? = null) {
    RECIPES("Recetas", Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Filled.MenuBook, "RECIPE"),
    PLAN("Planificar", Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth),
    PANTRY("Despensa", Icons.Outlined.Kitchen, Icons.Filled.Kitchen, "STOCK"),
    FAMILY("Familia", Icons.Outlined.Forum, Icons.Filled.Forum, "NOTE"),
    PROFILE("Perfil", Icons.Outlined.Person, Icons.Filled.Person),
}

internal val LocalHapticsEnabled = androidx.compose.runtime.staticCompositionLocalOf { true }

@Composable
fun RecetasApp(viewModel: RecetasViewModel, initialRecipeId: String? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isLoggedIn     by viewModel.isLoggedIn.collectAsState()
    val onboardingDone by viewModel.onboardingDone.collectAsState()
    val hapticsEnabled by viewModel.hapticsEnabled.collectAsState()

    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) {
            viewModel.scheduleSync(WorkManager.getInstance(context))
            viewModel.loadFamilyInfo()
            viewModel.refresh()
            viewModel.startChatBadge()
        } else {
            viewModel.stopChatBadge()
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        LocalHapticsEnabled provides hapticsEnabled,
        LocalUnfinished provides remember { Unfinished() }
    ) {
        if (!onboardingDone) {
            OnboardingScreen(onFinished = { viewModel.markOnboardingDone() })
        } else if (!isLoggedIn) {
            LoginScreen(viewModel)
        } else {
            MainShell(viewModel, initialRecipeId = initialRecipeId)
        }
    }
}

/** Si [family] cambia sola, lo que se estuviera escribiendo se cierra con ella: se enseña para copiarlo. Nunca pasa a la otra. */
@Composable
private fun KeepWritten(family: Any, lost: String, onLost: (String) -> Unit) {
    val unfinished = LocalUnfinished.current
    // Aquí, y no en un efecto: cuando corriese, la pantalla en la que se escribía ya no estaría
    val written = remember(family) { Snapshot.withoutReadObservation { unfinished.written() } }
    LaunchedEffect(family) { if (written.isNotEmpty()) onLost(written) }
    if (lost.isEmpty()) return
    val context = androidx.compose.ui.platform.LocalContext.current
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Tenías algo a medio escribir") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text("Se ha cerrado el chat en el que lo escribías. Si habías pulsado Enviar o Guardar, puede que haya llegado. Cópialo si lo necesitas: al cerrar este aviso se pierde.")
                SelectionContainer { Text(lost) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, lost))
            }) { Text("Copiar") }
        },
        dismissButton = { TextButton(onClick = { onLost("") }) { Text("Cerrar") } }
    )
}

@Composable
private fun LoginScreen(viewModel: RecetasViewModel) {
    val configuredServerUrl by viewModel.serverBaseUrl.collectAsState()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var serverUrl by remember(configuredServerUrl) { mutableStateOf(configuredServerUrl) }
    var error by remember { mutableStateOf<String?>(null) }
    var showForgotPassword by remember { mutableStateOf(false) }

    if (showForgotPassword) {
        ForgotPasswordDialog(
            viewModel = viewModel,
            prefillEmail = email,
            onDismiss = { showForgotPassword = false }
        )
    }

    // Sin este Surface la pantalla se pintaba sobre el blanco crudo de la ventana
    // en vez de sobre el fondo del tema, y el texto que se escribia en las cajas
    // se veia lavado en todos los temas. MainShell no tenia el problema porque
    // Scaffold ya aplica el fondo.
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
    Column(
        modifier = Modifier.fillMaxSize().padding(Spacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(88.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Outlined.Restaurant,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Spacer(Modifier.height(Spacing.xxl))
        Text(
            "Recetas Familiares",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            "Tu cocina familiar sincronizada",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Color del texto fijado a onSurface en vez del valor por defecto: es lo
        // que garantiza contraste en los temas, tambien cuando el campo
        // no tiene el foco.
        val camposLegibles = OutlinedTextFieldDefaults.colors(
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        )

        Spacer(Modifier.height(Spacing.xxl))
        OutlinedTextField(
            value = email, onValueChange = { email = it },
            label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            colors = camposLegibles
        )
        Spacer(Modifier.height(Spacing.lg))
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text("Contraseña") }, visualTransformation = PasswordVisualTransformation(),
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            colors = camposLegibles
        )
        Spacer(Modifier.height(Spacing.lg))
        OutlinedTextField(
            value = serverUrl, onValueChange = { serverUrl = it },
            label = { Text("Servidor") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            colors = camposLegibles
        )
        error?.let {
            Spacer(Modifier.height(Spacing.lg))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(Spacing.xxl))
        Button(
            onClick = {
                error = null
                if (viewModel.saveServerBaseUrl(serverUrl) { error = it }) {
                    viewModel.login(email, password) { error = it }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Entrar")
            Spacer(Modifier.width(Spacing.sm))
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }
        TextButton(
            onClick = {
                error = null
                if (viewModel.saveServerBaseUrl(serverUrl) { error = it }) {
                    showForgotPassword = true
                }
            }
        ) {
            Text("¿Has olvidado tu contraseña?")
        }
    }
    }
}

/**
 * Recuperacion de contraseña en dos pasos (CRIT-2): pedir el correo y despues
 * pegar el codigo recibido junto a la nueva contraseña. El backend responde
 * 202 exista o no la cuenta (anti-enumeracion).
 */
@Composable
private fun ForgotPasswordDialog(
    viewModel: RecetasViewModel,
    prefillEmail: String,
    onDismiss: () -> Unit
) {
    var step by remember { mutableStateOf(1) }
    var resetEmail by remember { mutableStateOf(prefillEmail) }
    var token by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var repeatPassword by remember { mutableStateOf("") }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(if (done) "Contraseña actualizada" else "Recuperar contraseña") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                when {
                    done -> Text("Ya puedes iniciar sesión con tu nueva contraseña.")
                    step == 1 -> {
                        Text("Te enviaremos un correo con un código de recuperación.")
                        OutlinedTextField(
                            value = resetEmail, onValueChange = { resetEmail = it },
                            label = { Text("Email") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    else -> {
                        Text("Pega el código del correo y elige tu nueva contraseña.")
                        OutlinedTextField(
                            value = token, onValueChange = { token = it },
                            label = { Text("Código del correo") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newPassword, onValueChange = { newPassword = it },
                            label = { Text("Nueva contraseña (mín. 12)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = repeatPassword, onValueChange = { repeatPassword = it },
                            label = { Text("Repite la contraseña") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                dialogError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            when {
                done -> Button(onClick = onDismiss) { Text("Entendido") }
                step == 1 -> Button(
                    enabled = !working && resetEmail.contains("@"),
                    onClick = {
                        dialogError = null
                        working = true
                        viewModel.requestPasswordReset(
                            resetEmail,
                            onDone = { working = false; step = 2 },
                            onError = { working = false; dialogError = it }
                        )
                    }
                ) { Text("Enviar correo") }
                else -> Button(
                    enabled = !working && token.isNotBlank(),
                    onClick = {
                        when {
                            newPassword.length < 12 ->
                                dialogError = "La contraseña debe tener al menos 12 caracteres"
                            newPassword != repeatPassword ->
                                dialogError = "Las contraseñas no coinciden"
                            else -> {
                                dialogError = null
                                working = true
                                viewModel.confirmPasswordReset(
                                    token, newPassword,
                                    onDone = { working = false; done = true },
                                    onError = { working = false; dialogError = it }
                                )
                            }
                        }
                    }
                ) { Text("Cambiar contraseña") }
            }
        },
        dismissButton = {
            if (!done) {
                if (step == 1) {
                    TextButton(onClick = { dialogError = null; step = 2 }) { Text("Ya tengo el código") }
                } else {
                    TextButton(enabled = !working, onClick = onDismiss) { Text("Cancelar") }
                }
            }
        }
    )
}

/** Sigue montado, con lo que tenga abierto, pero ni se ve, ni se toca, ni lo lee TalkBack. */
private fun Modifier.covered() = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) {}
}.clearAndSetSemantics {}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainShell(viewModel: RecetasViewModel, initialRecipeId: String? = null) {
    // Se guarda: Android puede cerrar la aplicación mientras se elige una foto, y la recibe la pestaña que la pidió.
    var tab by rememberSaveable { mutableStateOf(MainTab.RECIPES) }
    var planShowsShopping by rememberSaveable { mutableStateOf(false) }
    var shoppingListToOpen by remember { mutableStateOf<String?>(null) }
    fun openShoppingList(id: String) { shoppingListToOpen = id; planShowsShopping = true; tab = MainTab.PLAN }
    val canEditShopping by viewModel.isAdmin.collectAsState()
    val makingShoppingList by viewModel.makingShoppingList.collectAsState()
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showThemePicker by remember { mutableStateOf(false) }
    // Con la familia como clave: si cambia, el chat de la anterior no se queda abierto.
    val activeFamilyId by viewModel.activeFamilyId.collectAsState()
    val noFamily by viewModel.noFamily.collectAsState()
    val chatsClosed by viewModel.chatsClosed.collectAsState()
    var chatOpen by remember(activeFamilyId, chatsClosed) { mutableStateOf(false) }
    var conversationsOpen by remember(activeFamilyId, chatsClosed) { mutableStateOf(false) }
    var initialConversation by remember(activeFamilyId, chatsClosed) { mutableStateOf<PrivateConversationDto?>(null) }
    val privateChatUnread by viewModel.privateChatUnread.collectAsState()
    val recipes = viewModel.recipes.collectOf(activeFamilyId, RecipeEntity::familyId)
    val recipeCovers by viewModel.recipeCovers.collectAsState()
    val filteredRecipes = viewModel.filteredRecipes.collectOf(activeFamilyId, RecipeEntity::familyId)
    val filterByStock by viewModel.filterByStock.collectAsState()
    val stockItems = viewModel.stockItems.collectOf(activeFamilyId, StockItemEntity::familyId)
    val shoppingLists = viewModel.shoppingLists.collectOf(activeFamilyId, ShoppingListEntity::familyId)
    val notes = viewModel.notes.collectOf(activeFamilyId, FamilyNoteEntity::familyId)
    val menuItems = viewModel.menuItems.collectOf(activeFamilyId, MenuItemEntity::familyId)
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val selectedTheme  by viewModel.selectedTheme.collectAsState()
    val themeMode      by viewModel.themeMode.collectAsState()
    val hapticsEnabled by viewModel.hapticsEnabled.collectAsState()
    val soundLevel     by viewModel.soundLevel.collectAsState()
    val chatUnread     by viewModel.chatUnread.collectAsState()
    var navigateToRecipeId by remember { mutableStateOf<String?>(null) }
    var recipeFullScreen by remember { mutableStateOf(false) }
    var navigateToItemId by remember { mutableStateOf<String?>(null) } // de la despensa o de las notas
    val snackbarHostState = remember { SnackbarHostState() }

    // Con el chat (familiar o privado) abierto, RecetasApp hace return antes de
    // componer su SnackbarHost; en ese caso la propia pantalla muestra los avisos.
    // Se descartan aqui para no encolar un snackbar rezagado que reaparezca al cerrar.
    val overlayOpenState = rememberUpdatedState(chatOpen || conversationsOpen)
    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { message ->
            if (!overlayOpenState.value) snackbarHostState.showSnackbar(message)
        }
    }
    // Con la familia como clave: el que se ve o espera su turno se retira al cambiarla
    LaunchedEffect(activeFamilyId) {
        viewModel.familyMessage.collect { message ->
            if (!overlayOpenState.value) snackbarHostState.showSnackbar(message)
        }
    }

    val familyNotice by viewModel.familyNotice.collectAsState()

    // Aviso de version nueva. Una sola consulta por arranque; si el servidor no
    // responde o no hay nada publicado, no se muestra nada.
    val updateContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.checkForUpdate(org.gipsybuho.recetasfamiliares.BuildConfig.VERSION_NAME)
    }
    val availableUpdate by viewModel.updateAvailable.collectAsState()
    LaunchedEffect(availableUpdate, familyNotice != null) {
        val release = availableUpdate ?: return@LaunchedEffect
        if (familyNotice != null) return@LaunchedEffect // no se quita solo: cede el sitio y vuelve después
        val url = release.downloadUrl ?: return@LaunchedEffect
        SoundPlayer.play(SoundEffect.ALERT)
        val result = snackbarHostState.showSnackbar(
            message = "Hay una versión nueva: ${release.latestVersion}",
            actionLabel = "Descargar",
            withDismissAction = true,
            duration = androidx.compose.material3.SnackbarDuration.Indefinite
        )
        if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
            // Solo abre el navegador: la aplicacion no descarga ni instala nada.
            runCatching {
                updateContext.startActivity(
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                )
            }
        }
        viewModel.dismissUpdate()
    }

    LaunchedEffect(Unit) {
        if (initialRecipeId != null) {
            tab = MainTab.RECIPES
            navigateToRecipeId = initialRecipeId
        }
    }

    // Antes de los chats: se ve esté la pantalla que esté
    DiscardedChanges(viewModel)
    // Con su dueño: Android puede cerrar la aplicación con esto a la vista y devolverlo cuando ya ha entrado otra persona
    val me = viewModel.whoIsWriting
    var kept by rememberSaveable { mutableStateOf(me to "") }
    fun lost() = if (kept.first == me) kept.second else ""
    KeepWritten(activeFamilyId to chatsClosed, lost()) { kept = me to it }

    // Al cambiar sola la familia se cierran los chats: se explica al volver aquí, no dentro de ellos.
    // Detrás de KeepWritten, y preguntando otra vez dentro: así ya se sabe si hay algo que enseñar antes
    fun covered() = chatOpen || conversationsOpen || lost().isNotEmpty()
    LaunchedEffect(familyNotice, covered()) {
        val notice = familyNotice ?: return@LaunchedEffect
        if (covered()) return@LaunchedEffect
        snackbarHostState.showSnackbar(notice, duration = androidx.compose.material3.SnackbarDuration.Long)
        viewModel.familyNoticeShown(notice)
    }

    if (tab != MainTab.RECIPES) BackHandler { tab = MainTab.RECIPES }
    fun closeSearch() { searchActive = false; searchQuery = "" }
    val unfinished = LocalUnfinished.current

    if (chatOpen) {
        ChatScreen(viewModel, onClose = { chatOpen = false })
        return
    }

    if (conversationsOpen) {
        ConversationsScreen(
            viewModel = viewModel,
            initialConversation = initialConversation,
            onClose = { conversationsOpen = false; initialConversation = null }
        )
        return
    }

    Scaffold(
        modifier = Modifier.kraftPaper(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            if (searchActive) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                TopAppBar(
                    title = {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Buscar en recetas, despensa y notas") },
                            singleLine = true,
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                { IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Borrar")
                                }}
                            } else null,
                            modifier = Modifier.fillMaxWidth().focusRequester(focus)
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = ::closeSearch) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cerrar búsqueda")
                        }
                    }
                )
            } else if (!recipeFullScreen) {
                TopAppBar(
                    title = {
                        Text(
                            when (tab) {
                                MainTab.RECIPES -> "Recetario"
                                MainTab.PLAN    -> "Planificar"
                                MainTab.PANTRY  -> "Despensa"
                                MainTab.FAMILY  -> "Familia"
                                MainTab.PROFILE -> "Perfil"
                            },
                            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    actions = {
                        // También en Recetas: su buscador solo mira las recetas
                        TooltipBox(
                            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                            tooltip = { PlainTooltip { Text("Buscar en todo") } },
                            state = rememberTooltipState()
                        ) {
                            IconButton(onClick = { unfinished.leave { searchActive = true } }) {
                                Icon(Icons.Filled.Search, contentDescription = "Buscar en todo")
                            }
                        }
                        TooltipBox(
                            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                            tooltip = { PlainTooltip { Text("Actualizar") } },
                            state = rememberTooltipState()
                        ) {
                            IconButton(onClick = viewModel::refresh, enabled = !isRefreshing) {
                                Icon(Icons.Outlined.Sync, contentDescription = if (isRefreshing) "Actualizando" else "Actualizar")
                            }
                        }
                        if (tab != MainTab.PROFILE) {
                            val displayName by viewModel.displayName.collectAsState()
                            val avatarUrl by viewModel.avatarUrl.collectAsState()
                            IconButton(onClick = { unfinished.leave { tab = MainTab.PROFILE } }) { MyAvatar(displayName, avatarUrl) }
                        }
                    }
                )
            }
        },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        bottomBar = {
            val board = LocalBoardColors.current
            // Con una receta abierta, la hoja de papel llega hasta abajo
            BoardSystemBar(
                if (recipeFullScreen) Color.Transparent else board.slate,
                darkIcons = recipeFullScreen && MaterialTheme.colorScheme.surfaceContainerLow.luminance() > 0.5f
            )
            if (!recipeFullScreen) {
                val unseen by viewModel.sectionsWithUnseenActivity.collectAsState()
                val unread = chatUnread + privateChatUnread.values.sum()
                NavigationBar(containerColor = board.slate) {
                    MainTab.entries.forEach { entry ->
                        val selected = tab == entry
                        val news = entry.section in unseen || (entry == MainTab.FAMILY && unread > 0)
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                fun open() {
                                    closeSearch() // taparía el apartado, y se daría por visto sin verlo
                                    tab = entry
                                    entry.section?.let(viewModel::markSectionSeen)
                                }
                                if (selected) open() else unfinished.leave(::open)
                            },
                            icon = {
                                BadgedBox(badge = { if (news) UnseenDot(selected) }) {
                                    Icon(
                                        if (selected) entry.selectedIcon else entry.icon,
                                        contentDescription = if (news) "Hay novedades" else null
                                    )
                                }
                            },
                            label = {
                                // Cinco rótulos en el ancho de la pantalla: con la letra al máximo se cortarían
                                val scale = LocalConfiguration.current.fontScale
                                val style = LocalTextStyle.current
                                Text(entry.label, maxLines = 1, softWrap = false, style = style.copy(fontSize = style.fontSize * (1.15f / scale).coerceAtMost(1f)))
                            },
                            colors = boardNavigationColors(board)
                        )
                    }
                }
            }
        }
    ) { padding ->
    if (showThemePicker) {
            ThemePickerDialog(
                currentTheme    = selectedTheme,
                currentMode     = themeMode,
                hapticsEnabled  = hapticsEnabled,
                currentSoundLevel = soundLevel,
                onDismiss       = { showThemePicker = false },
                onApply         = { theme, mode, haptics, sound ->
                    viewModel.setTheme(theme)
                    viewModel.setThemeMode(mode)
                    viewModel.setHapticsEnabled(haptics)
                    viewModel.setSoundLevel(sound)
                    showThemePicker = false
                }
            )
        }

        if (searchActive) {
            GlobalSearchScreen(
                query = searchQuery.trim(),
                recipes = recipes,
                recipeCovers = recipeCovers,
                stockItems = stockItems,
                notes = notes,
                modifier = Modifier.padding(padding),
                onNavigate = { selectedTab, id ->
                    closeSearch()
                    tab = selectedTab
                    if (selectedTab == MainTab.RECIPES) navigateToRecipeId = id else navigateToItemId = id
                }
            )
        }
        // Detrás de la búsqueda sigue lo que hubiera abierto: al cerrarla se vuelve a ello
        Box(if (searchActive) Modifier.covered() else Modifier) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                },
                label = "tabContent"
            ) { currentTab ->
                when (currentTab) {
                    MainTab.RECIPES -> RecipeList(
                        // A pantalla completa la foto llega hasta arriba: los márgenes del sistema los pone cada pantalla
                        recipes = filteredRecipes, modifier = if (recipeFullScreen) Modifier else Modifier.padding(padding),
                        viewModel = viewModel, onRefresh = viewModel::refresh,
                        openRecipeId = navigateToRecipeId,
                        onRecipeOpened = { navigateToRecipeId = null },
                        filterByStock = filterByStock,
                        onToggleStockFilter = viewModel::toggleStockFilter,
                        onPlan = { planShowsShopping = false; tab = MainTab.PLAN },
                        onFullScreen = { recipeFullScreen = it },
                        covered = searchActive || tab != MainTab.RECIPES
                    )
                    MainTab.PLAN    -> PlanScreen(
                        planShowsShopping, { planShowsShopping = it },
                        Modifier.padding(padding),
                        menu = {
                            key(activeFamilyId) {
                                MenuScreen(
                                    menuItems = menuItems, recipes = recipes,
                                    recipeCovers = recipeCovers,
                                    isRefreshing = isRefreshing, onRefresh = viewModel::refresh,
                                    onAssignToMenu = { date, recipeId, mealType -> viewModel.assignToMenu(recipeId, date, mealType) },
                                    onRemoveFromMenu = { item -> viewModel.removeFromMenu(item) },
                                    onNavigateToRecipe = { recipeId ->
                                        navigateToRecipeId = recipeId
                                        tab = MainTab.RECIPES
                                    },
                                    canMakeShoppingList = canEditShopping,
                                    makingShoppingList = makingShoppingList,
                                    onMakeShoppingList = { monday, another, free, onExisting ->
                                        // Si ya se está en otra cosa, puede haber algo a medias: se dice, sin sacar de allí ni preguntar encima
                                        fun waiting() = tab == MainTab.PLAN && !planShowsShopping && !searchActive && free()
                                        viewModel.makeShoppingListFromMenu(
                                            monday, another,
                                            onExisting = { if (waiting()) onExisting(it) else viewModel.teller()(MENU_LIST_EXISTS) }
                                        ) { id -> if (waiting()) openShoppingList(id) else viewModel.teller()(MENU_LIST_READY) }
                                    },
                                    onOpenShoppingList = ::openShoppingList
                                )
                            }
                        },
                        shopping = {
                            ShoppingListScreen(
                                shoppingLists, Modifier, viewModel, snackbarHostState,
                                openListId = shoppingListToOpen, onListOpened = { shoppingListToOpen = null }
                            )
                        }
                    )
                    MainTab.PANTRY  -> StockList(
                        stockItems, Modifier.padding(padding), viewModel,
                        openItemId = navigateToItemId, onItemOpened = { navigateToItemId = null }
                    )
                    MainTab.FAMILY  -> NotesScreen(
                        notes, Modifier.padding(padding), viewModel,
                        openItemId = navigateToItemId, onItemOpened = { navigateToItemId = null }
                    ) {
                        FamilyChats(
                            chatUnread, privateChatUnread.values.sum(),
                            onOpenChat = { if (noFamily) viewModel.teller()(NO_FAMILY) else chatOpen = true },
                            onOpenConversations = { if (noFamily) viewModel.teller()(NO_FAMILY) else conversationsOpen = true }
                        )
                    }
                    MainTab.PROFILE -> ProfileScreen(
                        viewModel,
                        Modifier.padding(padding),
                        onMessageMember = { familyId, member, stillWanted ->
                            viewModel.createOrGetConversation(familyId, member.userId) { conversation ->
                                if (tab == MainTab.PROFILE && !searchActive && !showThemePicker && stillWanted()) { // si no, taparía lo que se esté haciendo
                                    initialConversation = conversation
                                    conversationsOpen = true
                                }
                            }
                        },
                        onOpenAppearance = { showThemePicker = true }
                    )
                }
            }
        }
        // Detrás del contenido: la nota o la receta que quede abierta debajo no se adelanta
        if (searchActive) BackHandler(onBack = ::closeSearch)
    }
}

@Composable
private fun boardNavigationColors(board: BoardColors) = NavigationBarItemDefaults.colors(
    selectedIconColor = board.onActive,
    selectedTextColor = board.chalk,
    indicatorColor = board.active,
    unselectedIconColor = board.chalkMuted,
    unselectedTextColor = board.chalkMuted,
)

/** Hay algo sin ver. En oro, como lo activo: el rojo queda para errores y borrados. */
@Composable
private fun UnseenDot(selected: Boolean) {
    val board = LocalBoardColors.current
    Badge(containerColor = if (selected) board.onActive else board.active)
}

/** Alto de la barra de pestañas (NavigationBar), sin el margen del sistema. */
private val BottomBarHeight = 80.dp

/**
 * Avisos de la pantalla principal. El Scaffold los coloca sobre la barra de pestañas y no cuenta con
 * el teclado: aquí suben lo que el teclado sobresale de ella, o «Deshacer» quedaría tapado.
 */
@Composable
internal fun AppSnackbarHost(state: SnackbarHostState) {
    SnackbarHost(
        state,
        Modifier.windowInsetsPadding(
            WindowInsets.ime.exclude(WindowInsets.navigationBars.add(WindowInsets(bottom = BottomBarHeight)))
        )
    )
}

// ── Shopping ──────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShoppingListScreen(
    lists: List<ShoppingListEntity>,
    modifier: Modifier,
    viewModel: RecetasViewModel,
    snackbarHostState: SnackbarHostState,
    openListId: String? = null,
    onListOpened: () -> Unit = {}
) {
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val hapticsEnabled by viewModel.hapticsEnabled.collectAsState()
    val haptic = LocalHapticFeedback.current
    // El servidor solo deja escribir listas a OWNER y ADMIN: no se ofrece lo que rechazaría
    val canEdit by viewModel.isAdmin.collectAsState()
    val activeFamilyId by viewModel.activeFamilyId.collectAsState()
    var selectedListId by rememberSaveable(activeFamilyId) { mutableStateOf<String?>(null) }
    LaunchedEffect(openListId) {
        if (openListId != null) { selectedListId = openListId; onListOpened() }
    }
    val selectedList = lists.firstOrNull { it.id == selectedListId }
    // Con el permiso como clave: sin él, lo que se guardase aquí lo rechazaría el servidor
    var renaming by remember(activeFamilyId, canEdit) { mutableStateOf<ShoppingListEntity?>(null) }
    var confirmDelete by remember(activeFamilyId, canEdit) { mutableStateOf<ShoppingListEntity?>(null) }

    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = { viewModel.refresh() }, modifier = modifier) {
        Column(Modifier.fillMaxSize().padding(Spacing.xl)) {
            if (selectedList != null) {
                ShoppingListDetail(selectedList, viewModel, snackbarHostState, onBack = { selectedListId = null })
            } else {
                if (lists.isEmpty()) {
                    LottieEmptyStateView(
                        lottieRes = R.raw.lottie_empty_list,
                        title     = "Sin listas de la compra",
                        subtitle  = if (canEdit) "Pulsa «+ Lista» y apunta lo que necesitas comprar"
                                    else "Aquí verás las listas que prepare quien administra la familia")
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.lg), contentPadding = PaddingValues(bottom = 80.dp)) {
                        items(lists, key = { it.id }) { list ->
                            var menuOpen by remember { mutableStateOf(false) }
                            Box(Modifier.animateItem().paperCard().clickable { selectedListId = list.id }) {
                                ListItem(
                                    colors = clearRow(),
                                    headlineContent = { Text(list.name, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)) },
                                    supportingContent = {
                                        if (list.completed) Text("Completada", color = MaterialTheme.colorScheme.primary)
                                        else list.note?.takeIf { it.isNotBlank() }?.let { Text(it) }
                                    },
                                    trailingContent = if (!canEdit) null else ({
                                        Box {
                                            IconButton(onClick = { menuOpen = true }) {
                                                Icon(Icons.Filled.MoreVert, contentDescription = "Opciones de ${list.name}")
                                            }
                                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                                DropdownMenuItem(text = { Text("Renombrar") },
                                                    onClick = { menuOpen = false; renaming = list })
                                                DropdownMenuItem(text = { Text("Borrar") },
                                                    onClick = { menuOpen = false; confirmDelete = list })
                                            }
                                        }
                                    })
                                )
                            }
                        }
                    }
                }
            }
        }
        if (canEdit && selectedList == null) {
            AddButton("Lista", "Nueva lista", { viewModel.createShoppingList { selectedListId = it } }, Modifier.align(Alignment.BottomEnd))
        }
    }

    renaming?.let { list ->
        ShoppingListNameDialog(list.name, onDismiss = { renaming = null }) { name ->
            viewModel.renameShoppingList(list, name)
            renaming = null
        }
    }
    confirmDelete?.let { list ->
        // Se borran también sus productos: sin haberlos leído no se pregunta, y si cambian se vuelve a preguntar
        val products by remember(list.id) { viewModel.itemsFor(list.id) }.collectAsState(initial = null as List<ShoppingListItemEntity>?)
        val now = products?.map { it.seen() } ?: return@let
        val asked = remember(list) { now }
        val current = lists.find { it.id == list.id }
        OnlyIfUnchanged(list.seen() to asked, current?.let { it.seen() to now }, onChanged = { confirmDelete = null; viewModel.teller()(CHANGED_MEANWHILE) }) {
            AlertDialog(
                onDismissRequest = { confirmDelete = null },
                title = { Text("¿Borrar «${list.name}»?") },
                text = { Text("Se borra la lista con todos sus productos.") },
                confirmButton = {
                    TextButton(onClick = {
                        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.deleteShoppingList(list)
                        confirmDelete = null
                    }) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancelar") } }
            )
        }
    }
}

@Composable
private fun ShoppingListDetail(
    list: ShoppingListEntity,
    viewModel: RecetasViewModel,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val items by viewModel.itemsFor(list.id).collectAsState(initial = emptyList())
    val pending = items.count { !it.checked }
    val context = androidx.compose.ui.platform.LocalContext.current
    val hapticsEnabled by viewModel.hapticsEnabled.collectAsState()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val canEdit by viewModel.isAdmin.collectAsState()
    var editing by remember(canEdit) { mutableStateOf<ShoppingListItemEntity?>(null) }
    var showHabituales by remember(canEdit) { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    fun remove(item: ShoppingListItemEntity) {
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        viewModel.deleteShoppingItem(item) {
            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = "«${item.name}» quitado", actionLabel = "Deshacer", withDismissAction = true,
                    duration = SnackbarDuration.Long
                )
                if (result == SnackbarResult.ActionPerformed) viewModel.restoreShoppingItem(item)
            }
        }
    }

    HeaderAndList(header = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
            }
            Text(list.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = { shareShoppingList(context, list.name, items) }) { Icon(Icons.Outlined.Share, contentDescription = "Compartir la lista") }
        }
        if (pending > 0) {
            Text(if (pending == 1) "Queda 1 por comprar" else "Quedan $pending por comprar",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Spacing.md))
        if (canEdit) {
            ShoppingAddBar(list.id, viewModel, onOpenHabituales = { showHabituales = true })
            Spacer(Modifier.height(Spacing.md))
        }
    }) {
        if (items.isEmpty()) {
            LottieEmptyStateView(
                lottieRes = R.raw.lottie_empty_list,
                title     = "Lista vacía",
                subtitle  = if (canEdit) "Escribe arriba el primer producto" else "Todavía no tiene productos")
        } else {
            LazyColumn(Modifier.paperCard(), contentPadding = PaddingValues(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
                items(items, key = { it.id }) { item ->
                    ShoppingItemRow(
                        item,
                        onCheckedChange = if (canEdit) ({ viewModel.checkItem(item, it) }) else null,
                        onEdit = if (canEdit) ({ editing = item }) else null,
                        onRemove = if (canEdit) ({ remove(item) }) else null,
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }

    editing?.let { item ->
        ShoppingItemDialog(
            item.name, item.quantity, item.unit, item.note,
            onDismiss = { editing = null }
        ) { name, quantity, unit, note ->
            viewModel.updateShoppingItem(item, name, quantity, unit, note) { editing = null }
        }
    }
    if (showHabituales) HabitualesSheet(list.id, viewModel, onDismiss = { showHabituales = false })
}

private fun shareShoppingList(
    context: android.content.Context,
    listName: String,
    items: List<ShoppingListItemEntity>
) {
    val sb = StringBuilder()
    sb.append("🛒 $listName\n\n")
    items.forEach { item ->
        val check = if (item.checked) "✅" else "☐"
        sb.append("$check ${item.name}")
        item.quantity?.let { q ->
            sb.append("  ${q.toBigDecimal().stripTrailingZeros().toPlainString()}")
            item.unit?.takeIf { it.isNotBlank() }?.let { u -> sb.append(" $u") }
        }
        sb.append("\n")
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, sb.toString().trim())
    }
    context.startActivity(Intent.createChooser(intent, "Compartir lista de la compra"))
}

@Composable
private fun ShoppingItemRow(
    item: ShoppingListItemEntity,
    onCheckedChange: ((Boolean) -> Unit)?,
    onEdit: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val struck by animateFloatAsState(if (item.checked) 1f else 0f, tween(240), label = "strike")
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).toggleable(
                    item.checked, enabled = onCheckedChange != null, role = Role.Checkbox, onValueChange = { onCheckedChange?.invoke(it) }
                ).semantics { contentDescription = item.name },
                contentAlignment = Alignment.Center
            ) { CheckRing(struck, if (item.checked) colors.onSurfaceVariant else colors.onSurface) }
            Row(
                Modifier
                    .weight(1f)
                    .then(if (onEdit != null) Modifier.clickable(onClickLabel = "Editar ${item.name}", onClick = onEdit) else Modifier)
                    .heightIn(min = 48.dp)
                    .chalkStrike(struck, colors.primary),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(vertical = Spacing.xs)) {
                    Text(item.name, color = if (item.checked) colors.onSurfaceVariant else colors.onSurface, style = MaterialTheme.typography.bodyLarge)
                    item.note?.takeIf { it.isNotBlank() }?.let { Text(it, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                }
                Text(
                    quantityLabel(item.quantity, item.unit), Modifier.padding(start = Spacing.md, end = Spacing.xs),
                    color = if (item.checked) colors.onSurfaceVariant else colors.onSurface,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Close, contentDescription = "Quitar ${item.name}", Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                }
            }
        }
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f))
    }
}
