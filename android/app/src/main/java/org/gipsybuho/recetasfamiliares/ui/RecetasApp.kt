package org.gipsybuho.recetasfamiliares.ui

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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SnackbarResult
import androidx.compose.foundation.clickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.work.WorkManager
import org.gipsybuho.recetasfamiliares.R
import org.gipsybuho.recetasfamiliares.core.SoundEffect
import org.gipsybuho.recetasfamiliares.core.SoundPlayer
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto
import org.gipsybuho.recetasfamiliares.ui.theme.BoardColors
import org.gipsybuho.recetasfamiliares.ui.theme.BoardSystemBar
import org.gipsybuho.recetasfamiliares.ui.theme.LocalBoardColors

internal enum class MainTab { RECIPES, STOCK, SHOPPING, NOTES, MENU, PROFILE }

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

    androidx.compose.runtime.CompositionLocalProvider(LocalHapticsEnabled provides hapticsEnabled) {
        if (!onboardingDone) {
            OnboardingScreen(onFinished = { viewModel.markOnboardingDone() })
        } else if (!isLoggedIn) {
            LoginScreen(viewModel)
        } else {
            MainShell(viewModel, initialRecipeId = initialRecipeId)
        }
    }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainShell(viewModel: RecetasViewModel, initialRecipeId: String? = null) {
    // Se guarda: Android puede cerrar la aplicación mientras se elige una foto, y la recibe la pestaña que la pidió.
    var tab by rememberSaveable { mutableStateOf(MainTab.RECIPES) }
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showThemePicker by remember { mutableStateOf(false) }
    // Con la familia como clave: si cambia, el chat de la anterior no se queda abierto.
    val activeFamilyId by viewModel.activeFamilyId.collectAsState()
    var chatOpen by remember(activeFamilyId) { mutableStateOf(false) }
    var conversationsOpen by remember(activeFamilyId) { mutableStateOf(false) }
    var initialConversation by remember(activeFamilyId) { mutableStateOf<PrivateConversationDto?>(null) }
    val privateChatUnread by viewModel.privateChatUnread.collectAsState()
    val recipes by viewModel.recipes.collectAsState()
    val recipeCovers by viewModel.recipeCovers.collectAsState()
    val filteredRecipes by viewModel.filteredRecipes.collectAsState()
    val filterByStock by viewModel.filterByStock.collectAsState()
    val stockItems by viewModel.stockItems.collectAsState()
    val shoppingLists by viewModel.shoppingLists.collectAsState()
    val notes by viewModel.notes.collectAsState()
    val menuItems by viewModel.menuItems.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val selectedTheme  by viewModel.selectedTheme.collectAsState()
    val themeMode      by viewModel.themeMode.collectAsState()
    val hapticsEnabled by viewModel.hapticsEnabled.collectAsState()
    val soundLevel     by viewModel.soundLevel.collectAsState()
    val chatUnread     by viewModel.chatUnread.collectAsState()
    var navigateToRecipeId by remember { mutableStateOf<String?>(null) }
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

    // Al cambiar sola la familia se cierran los chats: se explica al volver aquí, no dentro de ellos.
    val familyNotice by viewModel.familyNotice.collectAsState()
    LaunchedEffect(familyNotice, chatOpen || conversationsOpen) {
        val notice = familyNotice ?: return@LaunchedEffect
        if (chatOpen || conversationsOpen) return@LaunchedEffect
        snackbarHostState.showSnackbar(notice, duration = androidx.compose.material3.SnackbarDuration.Long)
        viewModel.familyNoticeShown(notice)
    }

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
        topBar = {
            if (searchActive) {
                TopAppBar(
                    title = {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Buscar recetas, stock, notas...") },
                            singleLine = true,
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                { IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Borrar")
                                }}
                            } else null,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { searchActive = false; searchQuery = "" }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cerrar búsqueda")
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        val tabTitle = when (tab) {
                            MainTab.RECIPES  -> "Recetas"
                            MainTab.STOCK    -> "Stock familiar"
                            MainTab.SHOPPING -> "Lista de la compra"
                            MainTab.NOTES    -> "Notas familiares"
                            MainTab.MENU     -> "Menú semanal"
                            MainTab.PROFILE  -> "Mi perfil"
                        }
                        Text(
                            tabTitle,
                            modifier = Modifier.semantics { heading() }
                        )
                    },
                    // La paleta y la ayuda vivian aqui. Se han movido a Perfil, con
                    // sus apartados: la barra de arriba tenia cinco iconos y en un
                    // movil eso es una fila de simbolos sin nombre.
                    actions = {
                        TooltipBox(
                            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                            tooltip = { PlainTooltip { Text("Chat familiar") } },
                            state = rememberTooltipState()
                        ) {
                            IconButton(onClick = { chatOpen = true }) {
                                BadgedBox(
                                    badge = {
                                        if (chatUnread > 0) {
                                            Badge {
                                                Text(if (chatUnread > 9) "9+" else "$chatUnread")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Outlined.ChatBubbleOutline,
                                        contentDescription = if (chatUnread > 0) {
                                            "Chat familiar, $chatUnread mensajes nuevos"
                                        } else {
                                            "Chat familiar"
                                        }
                                    )
                                }
                            }
                        }
                        TooltipBox(
                            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                            tooltip = { PlainTooltip { Text("Chat privado") } },
                            state = rememberTooltipState()
                        ) {
                            val privateUnreadTotal = privateChatUnread.values.sum()
                            IconButton(onClick = { conversationsOpen = true }) {
                                BadgedBox(
                                    badge = {
                                        if (privateUnreadTotal > 0) {
                                            Badge {
                                                Text(if (privateUnreadTotal > 9) "9+" else "$privateUnreadTotal")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Filled.Lock,
                                        contentDescription = if (privateUnreadTotal > 0) {
                                            "Chat privado, $privateUnreadTotal mensajes nuevos"
                                        } else {
                                            "Chat privado"
                                        }
                                    )
                                }
                            }
                        }
                        TooltipBox(
                            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                            tooltip = { PlainTooltip { Text("Buscar") } },
                            state = rememberTooltipState()
                        ) {
                            IconButton(onClick = { searchActive = true }) {
                                Icon(Icons.Filled.Search, contentDescription = "Buscar")
                            }
                        }
                    }
                )
            }
        },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        bottomBar = {
            val sectionsWithUnseenActivity by viewModel.sectionsWithUnseenActivity.collectAsState()
            val board = LocalBoardColors.current
            val itemColors = boardNavigationColors(board)
            BoardSystemBar(board.slate)
            NavigationBar(containerColor = board.slate) {
                NavigationBarItem(
                    selected = tab == MainTab.RECIPES,
                    onClick = { tab = MainTab.RECIPES; viewModel.markSectionSeen("RECIPE") },
                    icon = {
                        BadgedBox(badge = { if (sectionsWithUnseenActivity.contains("RECIPE")) UnseenDot(selected = tab == MainTab.RECIPES) }) {
                            Icon(if (tab == MainTab.RECIPES) Icons.Filled.Restaurant else Icons.Outlined.Restaurant, contentDescription = null)
                        }
                    },
                    label = { Text("Recetas") }, colors = itemColors
                )
                NavigationBarItem(
                    selected = tab == MainTab.STOCK,
                    onClick = { tab = MainTab.STOCK; viewModel.markSectionSeen("STOCK") },
                    icon = {
                        BadgedBox(badge = { if (sectionsWithUnseenActivity.contains("STOCK")) UnseenDot(selected = tab == MainTab.STOCK) }) {
                            Icon(if (tab == MainTab.STOCK) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2, contentDescription = null)
                        }
                    },
                    label = { Text("Stock") }, colors = itemColors
                )
                NavigationBarItem(selected = tab == MainTab.SHOPPING, onClick = { tab = MainTab.SHOPPING },
                    icon = { Icon(if (tab == MainTab.SHOPPING) Icons.Filled.ShoppingCart else Icons.Outlined.ShoppingCart, contentDescription = null) }, label = { Text("Lista") }, colors = itemColors)
                NavigationBarItem(
                    selected = tab == MainTab.NOTES,
                    onClick = { tab = MainTab.NOTES; viewModel.markSectionSeen("NOTE") },
                    icon = {
                        BadgedBox(badge = { if (sectionsWithUnseenActivity.contains("NOTE")) UnseenDot(selected = tab == MainTab.NOTES) }) {
                            Icon(if (tab == MainTab.NOTES) Icons.Filled.Description else Icons.Outlined.Description, contentDescription = null)
                        }
                    },
                    label = { Text("Notas") }, colors = itemColors
                )
                NavigationBarItem(selected = tab == MainTab.MENU, onClick = { tab = MainTab.MENU },
                    icon = { Icon(if (tab == MainTab.MENU) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth, contentDescription = null) }, label = { Text("Menú") }, colors = itemColors)
                NavigationBarItem(selected = tab == MainTab.PROFILE, onClick = { tab = MainTab.PROFILE },
                    icon = { Icon(if (tab == MainTab.PROFILE) Icons.Filled.Person else Icons.Outlined.Person, contentDescription = null) }, label = { Text("Perfil") }, colors = itemColors)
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

        if (searchActive && searchQuery.trim().length >= 2) {
            GlobalSearchScreen(
                query = searchQuery.trim(),
                recipes = recipes,
                recipeCovers = recipeCovers,
                stockItems = stockItems,
                notes = notes,
                modifier = Modifier.padding(padding),
                onNavigate = { selectedTab ->
                    searchActive = false
                    searchQuery = ""
                    tab = selectedTab
                }
            )
        } else {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                },
                label = "tabContent"
            ) { currentTab ->
                when (currentTab) {
                    MainTab.RECIPES  -> RecipeList(
                        recipes = filteredRecipes, modifier = Modifier.padding(padding),
                        viewModel = viewModel, onRefresh = viewModel::refresh,
                        openRecipeId = navigateToRecipeId,
                        onRecipeOpened = { navigateToRecipeId = null },
                        filterByStock = filterByStock,
                        onToggleStockFilter = viewModel::toggleStockFilter
                    )
                    MainTab.STOCK    -> StockList(stockItems, Modifier.padding(padding), viewModel)
                    MainTab.SHOPPING -> ShoppingListScreen(shoppingLists, Modifier.padding(padding), viewModel, snackbarHostState)
                    MainTab.NOTES    -> NotesScreen(notes, Modifier.padding(padding), viewModel)
                    MainTab.MENU     -> MenuScreen(
                        menuItems = menuItems, recipes = recipes,
                        recipeCovers = recipeCovers,
                        modifier = Modifier.padding(padding),
                        isRefreshing = isRefreshing, onRefresh = viewModel::refresh,
                        onAssignToMenu = { date, recipeId, mealType -> viewModel.assignToMenu(recipeId, date, mealType) },
                        onRemoveFromMenu = { item -> viewModel.removeFromMenu(item) },
                        onNavigateToRecipe = { recipeId ->
                            navigateToRecipeId = recipeId
                            tab = MainTab.RECIPES
                        }
                    )
                    MainTab.PROFILE  -> ProfileScreen(
                        viewModel,
                        Modifier.padding(padding),
                        onMessageMember = { familyId, member ->
                            viewModel.createOrGetConversation(familyId, member.userId) { conversation ->
                                initialConversation = conversation
                                conversationsOpen = true
                            }
                        },
                        onOpenAppearance = { showThemePicker = true }
                    )
                }
            }
        }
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
    snackbarHostState: SnackbarHostState
) {
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val hapticsEnabled by viewModel.hapticsEnabled.collectAsState()
    val haptic = LocalHapticFeedback.current
    // El servidor solo deja escribir listas a OWNER y ADMIN: no se ofrece lo que rechazaría
    val canEdit by viewModel.isAdmin.collectAsState()
    var selectedListId by remember { mutableStateOf<String?>(null) }
    val selectedList = lists.firstOrNull { it.id == selectedListId }
    var renaming by remember { mutableStateOf<ShoppingListEntity?>(null) }
    var confirmDelete by remember { mutableStateOf<ShoppingListEntity?>(null) }

    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = { viewModel.refresh() }, modifier = modifier) {
        Column(Modifier.padding(Spacing.xl)) {
            if (selectedList != null) {
                ShoppingListDetail(selectedList, viewModel, snackbarHostState, onBack = { selectedListId = null })
            } else {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Lista de la compra", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Actualizar")
                    }
                }
                if (canEdit) {
                    Button(onClick = { viewModel.createShoppingList { selectedListId = it } }) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text("  Nueva lista")
                    }
                }
                Spacer(Modifier.height(Spacing.lg))
                if (lists.isEmpty()) {
                    LottieEmptyStateView(
                        lottieRes = R.raw.lottie_empty_list,
                        title     = "Sin listas de la compra",
                        subtitle  = if (canEdit) "Pulsa «Nueva lista» y apunta lo que necesitas comprar"
                                    else "Aquí verás las listas que prepare quien administra la familia")
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        items(lists, key = { it.id }) { list ->
                            var menuOpen by remember { mutableStateOf(false) }
                            Card(onClick = { selectedListId = list.id }, modifier = Modifier.animateItem()) {
                                ListItem(
                                    headlineContent = { Text(list.name) },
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
    }

    renaming?.let { list ->
        ShoppingListNameDialog(list.name, onDismiss = { renaming = null }) { name ->
            viewModel.renameShoppingList(list, name)
            renaming = null
        }
    }
    confirmDelete?.let { list ->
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
    var editing by remember { mutableStateOf<ShoppingListItemEntity?>(null) }
    var showHabituales by remember { mutableStateOf(false) }
    val canEdit by viewModel.isAdmin.collectAsState()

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

    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
            }
            Text(list.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { shareShoppingList(context, list.name, items) }) { Text("Compartir") }
        }
        if (pending > 0) {
            Text("$pending pendiente${if (pending != 1) "s" else ""}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = Spacing.xs))
        }
        Spacer(Modifier.height(Spacing.md))
        if (canEdit) {
            ShoppingAddBar(list.id, viewModel, onOpenHabituales = { showHabituales = true })
            Spacer(Modifier.height(Spacing.md))
        }
        if (items.isEmpty()) {
            LottieEmptyStateView(
                lottieRes = R.raw.lottie_empty_list,
                title     = "Lista vacía",
                subtitle  = if (canEdit) "Escribe arriba el primer producto" else "Todavía no tiene productos")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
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
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Checkbox(checked = item.checked, onCheckedChange = onCheckedChange)
        Column(
            Modifier
                .weight(1f)
                .then(if (onEdit != null) Modifier.clickable(onClickLabel = "Editar ${item.name}", onClick = onEdit) else Modifier)
                .padding(vertical = Spacing.xs)
        ) {
            val color = if (item.checked) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface
            val decoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None
            Text(item.name, style = MaterialTheme.typography.bodyLarge, color = color, textDecoration = decoration)
            shoppingDetail(item.quantity, item.unit, item.note)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Delete, contentDescription = "Quitar ${item.name}")
            }
        }
    }
}
