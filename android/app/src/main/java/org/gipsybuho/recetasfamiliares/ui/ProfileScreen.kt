package org.gipsybuho.recetasfamiliares.ui

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.outlined.Dns
import java.time.LocalDate
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyMemberDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyStatsDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.UserRecipeRankingDto
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileScreen(
    viewModel: RecetasViewModel,
    modifier: Modifier = Modifier,
    onMessageMember: (familyId: String, FamilyMemberDto, stillWanted: () -> Boolean) -> Unit = { _, _, _ -> },
    onOpenAppearance: () -> Unit = {}
) {
    val displayName by viewModel.displayName.collectAsState()
    val email       by viewModel.email.collectAsState()
    val avatarUrl   by viewModel.avatarUrl.collectAsState()
    val isAdmin     by viewModel.isAdmin.collectAsState()
    val serverBaseUrl by viewModel.serverBaseUrl.collectAsState()
    var editing     by remember { mutableStateOf(false) }
    var editName    by remember { mutableStateOf("") }
    var sendingName by remember { mutableStateOf(Sending()) }
    val tell = remember { viewModel.teller() }
    DisposableEffect(Unit) { onDispose { sendingName.leave(tell) } }
    var serverUrlInput by remember(serverBaseUrl) { mutableStateOf(serverBaseUrl) }
    var serverUrlError by remember { mutableStateOf<String?>(null) }
    // Con la familia como clave: si cambia, no queda abierto un diálogo sobre gente de la anterior.
    val activeFamilyId by viewModel.activeFamilyId.collectAsState()
    var showInvite  by remember(activeFamilyId) { mutableStateOf(false) }
    var showVerifyCode by remember { mutableStateOf(false) }
    var showDeleteAccount by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showHelpCenter by remember { mutableStateOf(false) }
    var showFamilySelector by remember { mutableStateOf(false) }
    var showCreateFamily by remember { mutableStateOf(false) }
    var memberRoleChange by remember(activeFamilyId) { mutableStateOf<MemberRoleChange?>(null) }
    var memberToEdit by remember(activeFamilyId) { mutableStateOf<FamilyMemberDto?>(null) }
    var memberToRemove by remember(activeFamilyId) { mutableStateOf<FamilyMemberDto?>(null) }
    // Al irse de aquí, lo pedido deja de valer: al volver hay otra pantalla, y lo que se escriba en ella no se ve desde esta
    var left by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { left = true } }
    // Si un chat tarda en abrirse, no se lleva por delante lo que se haya empezado aquí entretanto
    val busy = {
        editing || showInvite || showVerifyCode || showDeleteAccount || showLogoutConfirm || showHelpCenter || showFamilySelector || showCreateFamily ||
            memberRoleChange != null || memberToEdit != null || memberToRemove != null || serverUrlInput != serverBaseUrl
    }
    val emailVerified by viewModel.emailVerified.collectAsState()
    val families by viewModel.families.collectAsState()
    val context     = LocalContext.current
    val haptic      = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val myUserId    = viewModel.myUserId

    if (showHelpCenter) {
        HelpSheet(onDismiss = { showHelpCenter = false })
    }

    if (showVerifyCode) {
        VerifyEmailCodeDialog(
            onDismiss = { showVerifyCode = false },
            onConfirm = viewModel::confirmEmailVerification
        )
    }

    if (showDeleteAccount) {
        DeleteAccountDialog(
            viewModel = viewModel,
            onDismiss = { showDeleteAccount = false }
        )
    }

    if (showLogoutConfirm) {
        LogoutConfirmDialog(
            onDismiss = { showLogoutConfirm = false },
            onConfirm = {
                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showLogoutConfirm = false
                viewModel.logout()
            }
        )
    }

    activeFamilyId?.takeIf { showInvite }?.let { familyId ->
        InviteMemberDialog(
            tell = tell,
            onDismiss = { showInvite = false },
            onConfirm = { inviteEmail, role, onDone, onError -> viewModel.inviteMember(familyId, inviteEmail, role, onDone, onError) }
        )
    }

    if (showFamilySelector) {
        FamilySelectorDialog(
            families = families,
            activeFamilyId = activeFamilyId,
            onDismiss = { showFamilySelector = false },
            onSelect = { family ->
                viewModel.switchActiveFamily(family.id)
                showFamilySelector = false
            }
        )
    }

    if (showCreateFamily) {
        CreateFamilyDialog(
            onDismiss = { showCreateFamily = false },
            onConfirm = viewModel::createFamily
        )
    }

    memberRoleChange?.let { change ->
        ChangeMemberRoleDialog(
            member = change.member,
            newRole = change.newRole,
            onDismiss = { memberRoleChange = null },
            onConfirm = {
                activeFamilyId?.let { viewModel.updateMemberRole(it, change.member.userId, change.newRole) }
                memberRoleChange = null
            }
        )
    }

    memberToEdit?.let { member ->
        val familyId = activeFamilyId ?: return@let
        EditMemberDialog(
            member = member,
            tell = tell,
            onDismiss = { memberToEdit = null },
            onConfirm = { displayName, memberEmail, passwordAction, temporaryPassword, onDone, onError ->
                viewModel.updateMember(
                    familyId = familyId,
                    userId = member.userId,
                    displayName = displayName,
                    email = memberEmail,
                    passwordAction = passwordAction,
                    temporaryPassword = temporaryPassword,
                    onDone = onDone,
                    onError = onError
                )
            }
        )
    }

    memberToRemove?.let { member ->
        RemoveMemberDialog(
            member = member,
            onDismiss = { memberToRemove = null },
            onConfirm = {
                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                activeFamilyId?.let { viewModel.removeMember(it, member.userId) }
                memberToRemove = null
            }
        )
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { viewModel.uploadAvatar(context, it) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        var showServer by rememberSaveable { mutableStateOf(false) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Box(contentAlignment = Alignment.BottomEnd) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(80.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (!avatarUrl.isNullOrBlank()) {
                            var imageState by remember { mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty) }
                            AsyncImage(
                                model           = avatarUrl,
                                contentDescription = "Foto de perfil",
                                contentScale    = ContentScale.Crop,
                                onState         = { imageState = it },
                                modifier        = Modifier.fillMaxSize().clip(CircleShape)
                            )
                            if (imageState is AsyncImagePainter.State.Loading) {
                                CircularProgressIndicator(
                                    modifier  = Modifier.size(24.dp),
                                    color     = MaterialTheme.colorScheme.onPrimaryContainer,
                                    strokeWidth = 2.dp
                                )
                            }
                        } else if (!displayName.isNullOrBlank()) {
                            Text(
                                text  = displayName!!.split(" ").filter { it.isNotBlank() }.take(2)
                                    .map { it.first().uppercaseChar() }.joinToString(""),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        } else {
                            Icon(
                                Icons.Outlined.Person,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint     = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
                IconButton(
                    onClick  = { galleryLauncher.launch("image/*") },
                    modifier = Modifier.size(28.dp)
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                        Icon(
                            Icons.Filled.CameraAlt,
                            contentDescription = "Cambiar foto de perfil",
                            modifier = Modifier.size(16.dp).padding(4.dp),
                            tint     = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.md))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    displayName ?: "—",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = {
                    editName = displayName ?: ""
                    editing = true
                }, enabled = !editing) {
                    Icon(Icons.Filled.Edit, contentDescription = "Editar nombre",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                email ?: "—",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (editing) {
            Spacer(Modifier.height(Spacing.md))
            OutlinedTextField(
                colors = paperFields(),
                value         = editName,
                onValueChange = { editName = it },
                enabled       = !sendingName.inProgress,
                label         = { Text("Nombre") },
                singleLine    = true,
                modifier      = Modifier.fillMaxWidth()
            )
            FormProblem(sendingName.problem, sendingName.inProgress)
            Spacer(Modifier.height(Spacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { editing = false; sendingName = Sending() },
                    enabled = !sendingName.inProgress,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancelar")
                }
                Button(
                    onClick = {
                        sendingName.send(onDone = { editing = false }) { onDone, onError ->
                            viewModel.updateDisplayName(editName, onDone, onError)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled  = editName.isNotBlank() && !sendingName.inProgress
                ) {
                    Text("Guardar")
                }
            }
        }

        LaunchedEffect(Unit) {
            viewModel.loadFamilyStats()
            viewModel.loadFamilyActivity()
            viewModel.loadAccountStatus()
            viewModel.loadFamilyMembers()
            viewModel.loadPresence()
            viewModel.loadUserRecipeRankings()
            viewModel.loadFamilyInfo()
        }
        val familyInfo by viewModel.familyInfo.collectAsState()
        // Se elige fuera de la aplicación: al volver se cambia la foto de la familia para la que se abrió.
        var photoFamilyId by rememberSaveable { mutableStateOf<String?>(null) }
        val familyPhotoLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri ->
            val familyId = photoFamilyId
            if (uri != null && familyId != null) viewModel.uploadFamilyAvatar(familyId, context, uri)
        }
        familyInfo?.let { family ->
            Spacer(Modifier.height(Spacing.lg))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(48.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            if (!family.avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = family.avatarUrl,
                                    contentDescription = "Imagen del grupo familiar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                )
                            } else {
                                Text(
                                    family.name.firstOrNull()?.uppercaseChar()?.toString() ?: "F",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                    Spacer(Modifier.size(Spacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(family.name, style = MaterialTheme.typography.titleMedium)
                        family.role?.let {
                            Text(
                                familyRoleLabel(it),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (isAdmin) {
                        IconButton(onClick = { photoFamilyId = family.id; familyPhotoLauncher.launch("image/*") }) {
                            Icon(
                                Icons.Filled.CameraAlt,
                                contentDescription = "Cambiar imagen del grupo familiar",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (families.size > 1) {
                    OutlinedButton(
                        onClick = { showFamilySelector = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cambiar familia activa")
                    }
                }
                if (isAdmin) {
                    OutlinedButton(
                        onClick = { showCreateFamily = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(Spacing.sm))
                        Text("Crear familia")
                    }
                }
            }
        }

        val recipes = viewModel.recipes.collectOf(activeFamilyId, RecipeEntity::familyId)
        val familyStats by viewModel.familyStats.collectAsState()
        if (familyStats != null || recipes.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.lg))
            FamilyStatsSection(recipes = recipes, stats = familyStats)
        }

        val userRecipeRankings by viewModel.userRecipeRankings.collectAsState()
        if (userRecipeRankings.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.lg))
            UserRecipeRankingSection(rankings = userRecipeRankings)
        }

        val familyMembers by viewModel.familyMembers.collectAsState()
        val onlineUserIds by viewModel.onlineUserIds.collectAsState()
        if (familyMembers.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.lg))
            FamilyMembersSection(
                members = familyMembers,
                onlineUserIds = onlineUserIds,
                isAdmin = isAdmin,
                myUserId = myUserId,
                onChangeRole = { member, newRole ->
                    memberRoleChange = MemberRoleChange(member, newRole)
                },
                onEditMember = { member ->
                    memberToEdit = member
                },
                onRemoveMember = { member ->
                    memberToRemove = member
                },
                onMessageMember = { member -> activeFamilyId?.let { onMessageMember(it, member) { !left && !busy() } } }
            )
        }

        if (isAdmin) {
            Spacer(Modifier.height(Spacing.lg))
            OutlinedButton(
                onClick  = { showInvite = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.PersonAdd, contentDescription = null,
                    modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(Spacing.sm))
                Text("Invitar miembro a la familia")
            }
        }

        Spacer(Modifier.height(Spacing.lg))
        PaperSection {
            Column {
                SectionTitle("Ajustes")
                Spacer(Modifier.height(Spacing.xs))
                ProfileOptionRow(
                    icon = Icons.Filled.Palette,
                    label = "Tema, sonido y hápticos",
                    onClick = onOpenAppearance
                )
                ProfileOptionRow(
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    label = "Centro de ayuda",
                    onClick = { showHelpCenter = true }
                )
                ProfileOptionRow(
                    icon = Icons.Filled.Refresh,
                    label = "Buscar actualizaciones",
                    trailing = "Versión ${org.gipsybuho.recetasfamiliares.BuildConfig.VERSION_NAME}",
                    onClick = {
                        viewModel.checkForUpdateManually(
                            org.gipsybuho.recetasfamiliares.BuildConfig.VERSION_NAME
                        )
                    }
                )
                ProfileOptionRow(
                    icon = Icons.Outlined.Dns,
                    label = "Servidor",
                    trailing = if (showServer) "Ocultar" else null,
                    onClick = { showServer = !showServer }
                )
                AnimatedVisibility(showServer) {
                    Column(Modifier.padding(top = Spacing.md), Arrangement.spacedBy(Spacing.md)) {
                        OutlinedTextField(
                            colors = paperFields(),
                            value = serverUrlInput,
                            onValueChange = {
                                serverUrlInput = it
                                serverUrlError = null
                            },
                            label = { Text("URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        serverUrlError?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    serverUrlError = null
                                    viewModel.resetServerBaseUrl()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Por defecto")
                            }
                            Button(
                                onClick = {
                                    viewModel.saveServerBaseUrl(serverUrlInput) { serverUrlError = it }
                                },
                                modifier = Modifier.weight(1f),
                                enabled = serverUrlInput.isNotBlank()
                            ) {
                                Text("Guardar")
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.lg))
        PaperSection {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                SectionTitle("Cuenta")
                when (emailVerified) {
                    true -> Text(
                        "Correo verificado",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    false -> {
                        Text(
                            "Tu correo aún no está verificado. Verifícalo para poder recuperar tu cuenta si olvidas la contraseña.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { viewModel.requestEmailVerification() },
                                modifier = Modifier.weight(1f)
                            ) { Text("Enviar correo") }
                            OutlinedButton(
                                onClick = { showVerifyCode = true },
                                modifier = Modifier.weight(1f)
                            ) { Text("Ya tengo el código") }
                        }
                    }
                    null -> Text(
                        "Estado del correo no disponible sin conexión.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { showDeleteAccount = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Eliminar cuenta")
                }
            }
        }

        Spacer(Modifier.height(Spacing.lg))
        Button(
            onClick = { showLogoutConfirm = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor   = MaterialTheme.colorScheme.onErrorContainer
            )
        ) {
            Text("Cerrar sesión")
        }
    }
}

@Composable
private fun FamilySelectorDialog(
    families: List<FamilyDto>,
    activeFamilyId: String?,
    onDismiss: () -> Unit,
    onSelect: (FamilyDto) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cambiar familia activa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                families.forEach { family ->
                    val selected = family.id == activeFamilyId
                    if (selected) {
                        Button(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${family.name} · actual")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onSelect(family) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(family.name)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

private data class MemberRoleChange(val member: FamilyMemberDto, val newRole: String)

private enum class MemberPasswordAction(val apiValue: String?, val label: String) {
    NONE(null, "No cambiar"),
    SEND_RESET("SEND_RESET", "Enviar email de recuperación"),
    SET_TEMPORARY("SET_TEMPORARY", "Definir temporal")
}

@Composable
private fun CreateFamilyDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, onDone: () -> Unit, onError: (String) -> Unit) -> Unit
) {
    var name by remember { mutableStateOf("") }
    val sending = remember { Sending() }
    AlertDialog(
        onDismissRequest = { if (!sending.inProgress) onDismiss() },
        title = { Text("Crear familia") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OutlinedTextField(
                    colors = paperFields(),
                    value = name,
                    onValueChange = { name = it },
                    enabled = !sending.inProgress,
                    label = { Text("Nombre de la nueva familia") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FormProblem(sending.problem, sending.inProgress)
            }
        },
        confirmButton = {
            Button(
                onClick = { sending.send(onDismiss) { onDone, onError -> onConfirm(name.trim(), onDone, onError) } },
                enabled = name.isNotBlank() && !sending.inProgress
            ) {
                Text("Crear")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, enabled = !sending.inProgress) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun PaperSection(content: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().paperCard().padding(Spacing.lg)) { content() }

@Composable
private fun SectionTitle(text: String) = Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)

@Composable
private fun FamilyStatsSection(
    recipes: List<RecipeEntity>,
    stats: FamilyStatsDto?
) {
    // Con red usa /stats del servidor; offline cae al cache local de recetas
    val totalRecipes = stats?.totalRecipes ?: recipes.size.toLong()
    val lastActivity = (stats?.lastActivityAt ?: recipes.maxOfOrNull { it.updatedAt })?.let { dayLabel(it, LocalDate.now()) }
    PaperSection {
        Column {
            SectionTitle("En casa")
            Spacer(Modifier.height(Spacing.md))
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                StatItem(
                    modifier = Modifier.weight(1f),
                    value    = "$totalRecipes",
                    label    = if (totalRecipes == 1L) "receta" else "recetas"
                )
                if (stats != null) {
                    StatItem(
                        modifier = Modifier.weight(1f),
                        value    = "${stats.totalMembers}",
                        label    = if (stats.totalMembers == 1L) "miembro" else "miembros"
                    )
                    StatItem(
                        modifier = Modifier.weight(1f),
                        value    = "${stats.totalStockItems}",
                        label    = "despensa"
                    )
                }
            }
            lastActivity?.let {
                Text(
                    "Última actividad: $it", Modifier.fillMaxWidth().padding(top = Spacing.md), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun UserRecipeRankingSection(rankings: List<UserRecipeRankingDto>) {
    PaperSection {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            SectionTitle("Ranking de recetas")
            rankings.take(10).forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                item.rank.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.size(Spacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.displayName, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "${item.recipesCreated} recetas · ${item.ratingsReceived} valoraciones · ${averageLabel(item.averageStars)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "${item.score} pts",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun FamilyMembersSection(
    members: List<FamilyMemberDto>,
    onlineUserIds: Set<String>,
    isAdmin: Boolean,
    myUserId: String?,
    onChangeRole: (FamilyMemberDto, String) -> Unit,
    onEditMember: (FamilyMemberDto) -> Unit,
    onRemoveMember: (FamilyMemberDto) -> Unit,
    onMessageMember: (FamilyMemberDto) -> Unit
) {
    PaperSection {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            SectionTitle("Miembros (${members.size})")
            members.forEach { member ->
                val role = member.role?.uppercase() ?: "MEMBER"
                val canManage = isAdmin && member.userId != myUserId && role != "OWNER"
                var menuExpanded by remember(member.userId) { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = canManage) { onEditMember(member) }
                ) {
                    Box {
                        Face(member.displayName, member.avatarUrl, 40.dp)
                        val online = member.userId in onlineUserIds
                        // Relleno si está, hueco si no: el color no es la única señal
                        val paper = MaterialTheme.colorScheme.surfaceContainerLow
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(12.dp)
                                .background(paper, CircleShape)
                                .padding(1.5.dp)
                                .background(if (online) Color(0xFF22C55E) else MaterialTheme.colorScheme.outline, CircleShape)
                                .padding(if (online) 0.dp else 2.dp)
                                .background(if (online) Color.Transparent else paper, CircleShape)
                                .semantics {
                                    contentDescription = if (online) "En línea" else "Desconectado"
                                }
                        )
                    }
                    Spacer(Modifier.size(Spacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(member.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(familyRoleLabel(role), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            member.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (member.userId != myUserId) {
                        IconButton(onClick = { onMessageMember(member) }) {
                            Icon(
                                Icons.AutoMirrored.Filled.Message,
                                contentDescription = "Enviar mensaje privado a ${member.displayName}",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (canManage) {
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = "Gestionar ${member.displayName}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Editar") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Edit,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onEditMember(member)
                                    }
                                )
                                val newRole = if (role == "ADMIN") "MEMBER" else "ADMIN"
                                DropdownMenuItem(
                                    text = { Text(if (newRole == "ADMIN") "Hacer administrador" else "Hacer miembro") },
                                    onClick = {
                                        menuExpanded = false
                                        onChangeRole(member, newRole)
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Expulsar",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onRemoveMember(member)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditMemberDialog(
    member: FamilyMemberDto,
    tell: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String?, String?, onDone: () -> Unit, onError: (String) -> Unit) -> Unit
) {
    val sending = rememberSending(member.userId, tell)
    val cancel = { sending.forget(); onDismiss() }
    var displayName by remember(member.userId) { mutableStateOf(member.displayName) }
    var email by remember(member.userId) { mutableStateOf(member.email) }
    var passwordAction by remember(member.userId) { mutableStateOf(MemberPasswordAction.NONE) }
    var passwordExpanded by remember { mutableStateOf(false) }
    var temporaryPassword by remember(member.userId) { mutableStateOf("") }
    val passwordValid = passwordAction != MemberPasswordAction.SET_TEMPORARY || temporaryPassword.length >= 12
    val canSave = displayName.isNotBlank() && email.contains("@") && passwordValid

    AlertDialog(
        onDismissRequest = { if (!sending.inProgress) cancel() },
        title = { Text("Editar miembro") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OutlinedTextField(
                    colors = paperFields(),
                    value = displayName,
                    onValueChange = { displayName = it },
                    enabled = !sending.inProgress,
                    label = { Text("Nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    colors = paperFields(),
                    value = email,
                    onValueChange = { email = it },
                    enabled = !sending.inProgress,
                    label = { Text("Email") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )
                ExposedDropdownMenuBox(
                    expanded = passwordExpanded,
                    onExpandedChange = { passwordExpanded = it && !sending.inProgress }
                ) {
                    OutlinedTextField(
                        colors = paperFields(),
                        value = passwordAction.label,
                        onValueChange = {},
                        enabled = !sending.inProgress,
                        readOnly = true,
                        label = { Text("Contraseña") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(passwordExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = passwordExpanded,
                        onDismissRequest = { passwordExpanded = false }
                    ) {
                        MemberPasswordAction.entries.forEach { action ->
                            DropdownMenuItem(
                                text = { Text(action.label) },
                                onClick = {
                                    passwordAction = action
                                    if (action != MemberPasswordAction.SET_TEMPORARY) {
                                        temporaryPassword = ""
                                    }
                                    passwordExpanded = false
                                }
                            )
                        }
                    }
                }
                if (passwordAction == MemberPasswordAction.SET_TEMPORARY) {
                    OutlinedTextField(
                        colors = paperFields(),
                        value = temporaryPassword,
                        onValueChange = { temporaryPassword = it },
                        enabled = !sending.inProgress,
                        label = { Text("Contraseña temporal") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (temporaryPassword.isNotBlank() && temporaryPassword.length < 12) {
                        Text(
                            "Mínimo 12 caracteres",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                FormProblem(sending.problem, sending.inProgress)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    sending.send(onDismiss) { onDone, onError ->
                        onConfirm(
                            displayName.trim(),
                            email.trim(),
                            passwordAction.apiValue,
                            temporaryPassword.takeIf { passwordAction == MemberPasswordAction.SET_TEMPORARY },
                            onDone,
                            onError
                        )
                    }
                },
                enabled = canSave && !sending.inProgress
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = cancel, enabled = !sending.inProgress) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun ChangeMemberRoleDialog(
    member: FamilyMemberDto,
    newRole: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val targetLabel = familyRoleLabel(newRole).lowercase()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cambiar rol") },
        text = {
            Text("¿Cambiar el rol de ${member.displayName} a $targetLabel?")
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("Cambiar")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun LogoutConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cerrar sesión") },
        text = {
            Text("Se cerrará tu sesión y se borrarán los datos guardados en este dispositivo, " +
                "incluidos los cambios que aún no se hayan sincronizado. " +
                "Tus recetas y datos familiares siguen a salvo en el servidor.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Cerrar sesión")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun RemoveMemberDialog(
    member: FamilyMemberDto,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Expulsar miembro") },
        text = {
            Text("¿Expulsar a ${member.displayName} de la familia? Esta acción no se puede deshacer.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Expulsar")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

private fun averageLabel(averageStars: Double?): String =
    if (averageStars == null) "sin media"
    else "media ${String.format(Locale.getDefault(), "%.1f", averageStars)}"

@Composable
private fun StatItem(modifier: Modifier = Modifier, value: String, label: String) {
    Surface(
        modifier = modifier,
        shape    = MaterialTheme.shapes.medium,
        color    = Color.Transparent
    ) {
        Column(
            modifier            = Modifier.padding(Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                label,
                style   = MaterialTheme.typography.labelSmall,
                color   = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun VerifyEmailCodeDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, onDone: () -> Unit, onError: (String) -> Unit) -> Unit
) {
    var code by remember { mutableStateOf("") }
    val sending = remember { Sending() }
    AlertDialog(
        onDismissRequest = { if (!sending.inProgress) onDismiss() },
        title = { Text("Verificar correo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text("Pega el código que has recibido por correo.")
                OutlinedTextField(
                    colors = paperFields(),
                    value = code, onValueChange = { code = it }, enabled = !sending.inProgress,
                    label = { Text("Código del correo") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FormProblem(sending.problem, sending.inProgress)
            }
        },
        confirmButton = {
            Button(
                onClick = { sending.send(onDismiss) { onDone, onError -> onConfirm(code.trim(), onDone, onError) } },
                enabled = code.isNotBlank() && !sending.inProgress
            ) {
                Text("Verificar")
            }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss, enabled = !sending.inProgress) { Text("Cancelar") } }
    )
}

@Composable
private fun DeleteAccountDialog(viewModel: RecetasViewModel, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text("Eliminar cuenta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(
                    "Vas a eliminar tu cuenta de forma permanente. Perderás el acceso y " +
                        "tus datos personales se anonimizarán. Esta acción no se puede deshacer."
                )
                OutlinedTextField(
                    colors = paperFields(),
                    value = password, onValueChange = { password = it },
                    label = { Text("Contraseña actual") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                dialogError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    dialogError = null
                    working = true
                    // Si el borrado triunfa, el ViewModel hace logout y la app vuelve al login
                    viewModel.deleteAccount(password) {
                        working = false
                        dialogError = it
                    }
                },
                enabled = !working && password.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) { Text("Eliminar cuenta") }
        },
        dismissButton = {
            OutlinedButton(enabled = !working, onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InviteMemberDialog(
    tell: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (String, String, onDone: () -> Unit, onError: (String) -> Unit) -> Unit
) {
    val roles = listOf("MEMBER" to "Miembro", "ADMIN" to "Administrador")
    var inviteEmail  by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(roles[0]) }
    var roleExpanded by remember { mutableStateOf(false) }
    val sending = rememberSending(Unit, tell)
    val cancel = { sending.forget(); onDismiss() }

    AlertDialog(
        onDismissRequest = { if (!sending.inProgress) cancel() },
        title  = { Text("Invitar miembro") },
        text   = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OutlinedTextField(
                    colors = paperFields(),
                    value         = inviteEmail,
                    onValueChange = { inviteEmail = it },
                    enabled       = !sending.inProgress,
                    label         = { Text("Email del miembro") },
                    supportingText = { Text("Tiene que tener ya una cuenta") },
                    singleLine    = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier      = Modifier.fillMaxWidth()
                )
                ExposedDropdownMenuBox(
                    expanded         = roleExpanded,
                    onExpandedChange = { roleExpanded = it && !sending.inProgress }
                ) {
                    OutlinedTextField(
                        colors = paperFields(),
                        value         = selectedRole.second,
                        onValueChange = {},
                        enabled       = !sending.inProgress,
                        readOnly      = true,
                        label         = { Text("Rol") },
                        trailingIcon  = { ExposedDropdownMenuDefaults.TrailingIcon(roleExpanded) },
                        modifier      = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded         = roleExpanded,
                        onDismissRequest = { roleExpanded = false }
                    ) {
                        roles.forEach { role ->
                            DropdownMenuItem(
                                text    = { Text(role.second) },
                                onClick = { selectedRole = role; roleExpanded = false }
                            )
                        }
                    }
                }
                FormProblem(sending.problem, sending.inProgress)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    sending.send(onDismiss) { onDone, onError ->
                        onConfirm(inviteEmail.trim(), selectedRole.first, onDone, onError)
                    }
                },
                enabled = inviteEmail.isNotBlank() && !sending.inProgress
            ) { Text("Invitar") }
        },
        dismissButton = {
            OutlinedButton(onClick = cancel, enabled = !sending.inProgress) { Text("Cancelar") }
        }
    )
}

/**
 * Una opcion de ajustes en una sola fila: icono, texto y, si hace falta, un
 * dato a la derecha. Compacta a proposito: tres de estas ocupan menos que un
 * solo apartado con titulo, descripcion y boton ancho.
 */
@Composable
private fun ProfileOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    trailing: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.size(Spacing.md))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Text(
                trailing,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}
