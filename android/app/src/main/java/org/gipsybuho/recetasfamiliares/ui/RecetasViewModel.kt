@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package org.gipsybuho.recetasfamiliares.ui

import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.first
import java.math.RoundingMode
import java.math.BigDecimal
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.AppUpdate
import org.gipsybuho.recetasfamiliares.core.SoundEffect
import org.gipsybuho.recetasfamiliares.core.SoundLevel
import org.gipsybuho.recetasfamiliares.core.SoundPlayer
import org.gipsybuho.recetasfamiliares.data.local.PendingRow
import org.gipsybuho.recetasfamiliares.data.remote.ChatSocket
import org.gipsybuho.recetasfamiliares.data.remote.asOneSession
import org.gipsybuho.recetasfamiliares.data.remote.dto.ChatMessageDto
import org.gipsybuho.recetasfamiliares.data.repository.CHAT_MAX_BODY_LENGTH
import org.gipsybuho.recetasfamiliares.data.remote.dto.PlatformReleaseDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateInboxPingDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateMessageDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityPingDto
import org.gipsybuho.recetasfamiliares.data.repository.PRIVATE_CHAT_MAX_BODY_LENGTH
import org.gipsybuho.recetasfamiliares.ui.theme.AppTheme
import org.gipsybuho.recetasfamiliares.ui.theme.ThemeMode
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import okhttp3.Request
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChangeEntity
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipePhotoEntity
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyStatsDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeRatingDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.UserRecipeRankingDto
import org.gipsybuho.recetasfamiliares.core.ServerUrlConfig
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import kotlinx.coroutines.Dispatchers
import java.io.ByteArrayOutputStream
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyMemberDto
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.shopping.ShoppingSuggestion
import org.gipsybuho.recetasfamiliares.shopping.ShoppingSuggestions
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.repository.RecipeInput
import org.gipsybuho.recetasfamiliares.data.repository.NOT_SAVED
import org.gipsybuho.recetasfamiliares.data.repository.RecipeNotSavedException
import org.gipsybuho.recetasfamiliares.data.repository.FormOwner
import org.gipsybuho.recetasfamiliares.data.repository.formOwner
import org.gipsybuho.recetasfamiliares.sync.ExpiryNotificationWorker
import org.gipsybuho.recetasfamiliares.sync.SyncWorker
import java.util.concurrent.TimeUnit

private const val CHAT_POLL_MS = 15_000L

/** Cantidad escrita a mano: admite coma o punto; vacía, no numérica o negativa → sin cantidad. */
internal const val INVALID_SHOPPING_ITEM =
    "Revisa el producto: el nombre no puede quedar vacío ni pasar de 180 caracteres, y la cantidad no puede ser negativa"
internal const val INVALID_SHOPPING_QUANTITY = "La cantidad debe ser un número, por ejemplo 1,5"
internal const val INVALID_STOCK_QUANTITY = "La cantidad debe ser un número igual o mayor que cero, por ejemplo 1,5"
internal const val INVALID_STOCK_THRESHOLD = "La cantidad para avisar debe ser un número igual o mayor que cero, por ejemplo 1,5"
internal const val INVALID_RECIPE_NUMBER = "Las raciones y los minutos deben ser números enteros, por ejemplo 4"
internal const val NOT_SAVED_SHOPPING = NOT_SAVED
internal const val FORBIDDEN_SHOPPING = "Solo quien administra la familia puede cambiar las listas de la compra"
internal const val FORBIDDEN_RECIPE =
    "Solo quien administra la familia puede cambiar las recetas. Lo que has guardado se queda solo en este móvil."
internal const val FORBIDDEN_FAVORITE = "Solo quien administra la familia puede cambiar los favoritos"
internal const val FORBIDDEN_STOCK =
    "Solo quien administra la familia puede cambiar la despensa. Lo que has guardado se queda solo en este móvil."
internal const val FORBIDDEN_NOTE =
    "Solo quien administra la familia puede cambiar las notas. Lo que has guardado se queda solo en este móvil."
internal const val FORBIDDEN_DELETE =
    "Solo quien administra la familia puede borrar. Lo que has quitado sigue estando para los demás."
internal const val NO_FAMILY = "Ya no estás en ninguna familia"
internal const val MENU_LIST_NEEDS_NETWORK = "Para hacer la compra desde el menú hace falta conexión. Inténtalo cuando la tengas."
internal const val MENU_LIST_FAILED = "No se ha podido hacer la lista de la compra. Inténtalo de nuevo en un momento."
internal const val MENU_LIST_READY = "La lista de la compra ya está hecha. La tienes en Planificar, en «Compra»."
internal const val MENU_LIST_EXISTS = "Esa semana ya tiene lista de la compra. La tienes en Planificar, en «Compra»."
internal const val MENU_LIST_ON_ITS_WAY = "La lista ya está hecha. La verás en la compra cuando vuelva la conexión."
internal const val MENU_LIST_DOWNLOADING = "La lista ya está hecha. La verás en la compra cuando termine de descargarse."
internal const val MENU_LIST_INCOMPLETE = "Aún quedan cambios por descargar. Espera unos minutos y vuelve a pedir la lista."
internal const val MENU_LIST_PENDING = "Aún quedan cambios por subir. Espera un momento y vuelve a pedir la lista."
internal const val MENU_LIST_EMPTY_WEEK = "Esa semana ya no tiene recetas. Añade alguna al menú y vuelve a probar."
internal const val INCOMPLETE_SYNC = "Aún quedan cambios por descargar. Se completarán solos en unos minutos."

internal fun parseQuantity(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }

private val shoppingListDateFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("es"))

internal fun defaultShoppingListName(date: LocalDate): String =
    "Compra del " + date.format(shoppingListDateFormat)

/** «Menú del 21 al 27 de diciembre», o con los dos meses si la semana los cruza. */
internal fun menuShoppingListName(monday: LocalDate): String {
    val sunday = monday.plusDays(6)
    val start = if (monday.month == sunday.month) monday.dayOfMonth.toString() else monday.format(shoppingListDateFormat)
    return "Menú del $start al ${sunday.format(shoppingListDateFormat)}"
}

class RecetasViewModel(private val container: AppContainer) : ViewModel() {

    val recipes: StateFlow<List<RecipeEntity>> = container.recipeRepository.recipes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recipeCovers: StateFlow<Map<String, String>> = container.sessionStore.familyIdFlow
        .flatMapLatest { familyId ->
            if (familyId == null) flowOf(emptyList())
            else container.database.recipePhotoDao().observeCovers(familyId)
        }
        .map { photos -> coversByRecipeId(photos) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val stockItems: StateFlow<List<StockItemEntity>> = container.stockRepository.stockItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Lo que una receta compara con la casa, y de qué familia es: al cambiar de familia, o al volver a mirarlo,
     * lo primero que llega puede ser lo de la anterior. Null mientras no se ha leído: no es lo mismo que vacío.
     */
    val household: StateFlow<Household?> = container.sessionStore.familyIdFlow
        .flatMapLatest { familyId ->
            if (familyId.isNullOrBlank()) flowOf(null)
            else combine(container.database.stockDao().observeStock(familyId), openListNames(familyId)) { stock, listed ->
                Household(familyId, stock, listed)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Lo que ya está apuntado, sin comprar, en la lista abierta: normalizado, para compararlo con una receta. */
    private fun openListNames(familyId: String): Flow<Set<String>> = container.database.shoppingListDao().observeShoppingLists(familyId)
        .flatMapLatest { lists ->
            openList(lists)?.let { container.database.shoppingListItemDao().observeItems(it.id, familyId) } ?: flowOf(emptyList())
        }
        .map { items -> items.filterNot { it.checked }.map { ShoppingSuggestions.normalize(it.name) }.toSet() }

    private val _isLoggedIn = MutableStateFlow(container.authRepository.isLoggedIn)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    init {
        // Si el authenticator limpia la sesion (refresh token revocado o
        // cuenta eliminada), volver a login en vez de quedarse en una UI
        // logueada mostrando datos vacios.
        viewModelScope.launch {
            container.sessionStore.familyIdFlow.collect { id ->
                if (id == null && _isLoggedIn.value && !container.authRepository.isLoggedIn) sessionEnded()
            }
        }
    }

    private val _onboardingDone = MutableStateFlow(container.onboardingPreference.onboardingDone)
    val onboardingDone: StateFlow<Boolean> = _onboardingDone.asStateFlow()

    val myUserId: String? get() = container.sessionStore.userId

    /** Quién y dónde: dos servidores pueden dar el mismo identificador a personas distintas. */
    val whoIsWriting: String get() = "${container.serverUrlStore.baseUrl} $myUserId"
    val isAdmin: StateFlow<Boolean> = container.sessionStore.familyRoleFlow
        .map(::canManage)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Sin copia intermedia: con ella se decide qué se puede enseñar, y no puede ir por detrás de la sesión. */
    val activeFamilyId: StateFlow<String?> = container.sessionStore.familyIdFlow

    private val _displayName = MutableStateFlow(container.sessionStore.displayName)
    val displayName: StateFlow<String?> = _displayName.asStateFlow()

    private val _email = MutableStateFlow(container.sessionStore.email)
    val email: StateFlow<String?> = _email.asStateFlow()

    private val _avatarUrl = MutableStateFlow(container.sessionStore.avatarUrl)
    val avatarUrl: StateFlow<String?> = _avatarUrl.asStateFlow()

    private val _serverBaseUrl = MutableStateFlow(container.serverUrlStore.baseUrl)
    val serverBaseUrl: StateFlow<String> = _serverBaseUrl.asStateFlow()

    /** Version publicada mas nueva que esta, o null si no hay nada que avisar. */
    private val _updateAvailable = MutableStateFlow<PlatformReleaseDto?>(null)
    val updateAvailable: StateFlow<PlatformReleaseDto?> = _updateAvailable.asStateFlow()

    private val _familyStats = MutableStateFlow<FamilyStatsDto?>(null)
    val familyStats: StateFlow<FamilyStatsDto?> = _familyStats.asStateFlow()

    private val _filterByStock = MutableStateFlow(false)
    val filterByStock: StateFlow<Boolean> = _filterByStock.asStateFlow()

    val filteredRecipes: StateFlow<List<RecipeEntity>> = combine(
        container.recipeRepository.recipes,
        stockItems,
        container.sessionStore.familyIdFlow.flatMapLatest { familyId ->
            if (familyId.isNullOrBlank()) flowOf(emptyList())
            else container.database.recipeIngredientDao().observeAllIngredients(familyId)
        },
        _filterByStock
    ) { recipeList, stock, ingredients, active ->
        if (!active) recipeList
        else {
            val stockNames = stock.map { it.name.lowercase().trim() }.toSet()
            if (stockNames.isEmpty()) recipeList
            else {
                val matchingIds = ingredients
                    .filter { it.name.lowercase().trim() in stockNames }
                    .map { it.recipeId }
                    .toSet()
                recipeList.filter { it.id in matchingIds }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _recipeNextPage = MutableStateFlow(1)
    private val _recipeHasMore = MutableStateFlow(false)
    val recipeHasMore: StateFlow<Boolean> = _recipeHasMore.asStateFlow()

    private val _userMessage = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val userMessage: SharedFlow<String> = _userMessage.asSharedFlow()

    /** Avisos que nombran algo de una familia: quien los enseña los retira si cambia. No esperan sitio, que sería otra forma de llegar tarde. */
    private val _familyMessage = MutableSharedFlow<String>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val familyMessage: SharedFlow<String> = _familyMessage.asSharedFlow()

    private var loginJob: Job? = null
    private val oneLogin = Mutex()

    fun login(email: String, password: String, onError: (String) -> Unit) {
        loginJob?.cancel() // dos toques en «Entrar»: solo vale el último
        loginJob = viewModelScope.launch {
            oneLogin.withLock { runCatching { // el anulado puede seguir vaciando el teléfono: hasta que acabe no empieza otro
                // Un wipe de logout aun en vuelo debe terminar antes de cargar
                // la sesion nueva: si no, podria borrar datos recien sincronizados.
                wipeJob?.join()
                container.authRepository.login(email, password, container.serverUrlStore.baseUrl)
                // El repositorio acaba de persistir el usuario en la sesion. Estos
                // tres flujos toman su valor en el constructor y no son reactivos
                // (a diferencia de familyIdFlow), asi que hay que releerlos: si no,
                // el perfil se queda vacio hasta que se reinicie la aplicacion.
                _displayName.value = container.sessionStore.displayName
                _email.value = container.sessionStore.email
                _avatarUrl.value = container.sessionStore.avatarUrl
                _isLoggedIn.value = true
                refresh()
            }.onFailure { if (isActive) onError(it.message ?: "No se pudo iniciar sesion") } }
        }
    }

    fun logout() {
        container.authRepository.logout()
        wipeLocalCaches()
        sessionEnded()
    }

    /** Cambia al terminar cada sesión: la generación de la caché no lo hace si caduca. */
    private var session = Any()

    /** Termine como termine la sesión, nada de esa persona sigue abierto ni a la vista. */
    private fun sessionEnded() {
        session = Any()
        leaveFamily()
        _isLoggedIn.value = false
        _displayName.value = null
        _email.value = null
        _avatarUrl.value = null
        _families.value = emptyList()
        _emailVerified.value = null
    }

    /** De quién es lo que se pide ahora, o null sin sesión: si al llegar la respuesta ya no coincide, no vale. */
    private fun account(): Any? {
        val generation = container.sessionStore.cacheGeneration // antes que la persona, como en formOwner
        return container.sessionStore.userId?.let { Triple(it, generation, session) }
    }

    private var wipeJob: Job? = null

    /** Privacidad en dispositivos compartidos: al cerrar sesion no queda
     *  contenido familiar en Room. Los datos maestros viven en el servidor;
     *  los cambios offline aun no sincronizados se pierden. Si el vaciado
     *  falla o no llega a correr, pendingWipe fuerza el reintento en el
     *  siguiente login (fail-closed). */
    private fun wipeLocalCaches() {
        container.sessionStore.pendingWipe = true
        container.sessionStore.invalidateCache()
        wipeJob = viewModelScope.launch(Dispatchers.IO) {
            runCatching { container.database.clearAllTables() }
                .onSuccess { container.sessionStore.pendingWipe = false }
        }
    }

    // ── Ciclo de vida de cuenta (CRIT-2) ────────────────────────────────────

    private val _emailVerified = MutableStateFlow<Boolean?>(null)
    val emailVerified: StateFlow<Boolean?> = _emailVerified.asStateFlow()

    /** Consulta /users/me para el estado de verificacion y el avatar; offline
     *  deja el estado en null y conserva el avatar guardado en la sesion. */
    fun loadAccountStatus() {
        val account = account() ?: return
        viewModelScope.launch {
            runCatching { container.userRepository.me() }
                .onSuccess {
                    if (account() != account) return@onSuccess
                    _emailVerified.value = it.emailVerified
                    _avatarUrl.value = it.avatarUrl
                }
        }
    }

    fun requestPasswordReset(email: String, onDone: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                container.authRepository.requestPasswordReset(email)
            }.onSuccess { onDone() }
                .onFailure {
                    onError(
                        if ((it as? retrofit2.HttpException)?.code() == 429)
                            "Demasiados intentos. Espera un momento y vuelve a probar."
                        else "No se pudo enviar el correo de recuperación"
                    )
                }
        }
    }

    fun confirmPasswordReset(token: String, newPassword: String, onDone: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                container.authRepository.confirmPasswordReset(token, newPassword)
            }.onSuccess { onDone() }
                .onFailure { onError(accountErrorMessage(it, "No se pudo cambiar la contraseña")) }
        }
    }

    fun requestEmailVerification() {
        val email = container.sessionStore.email ?: return
        viewModelScope.launch {
            runCatching {
                container.authRepository.requestEmailVerification(email)
            }.onSuccess { _userMessage.emit("Correo de verificación enviado. Revisa tu bandeja.") }
                .onFailure { _userMessage.emit("No se pudo enviar el correo de verificación") }
        }
    }

    fun confirmEmailVerification(token: String, onDone: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                container.authRepository.confirmEmailVerification(token)
            }.onSuccess {
                _emailVerified.value = true
                onDone()
                _userMessage.emit("Correo verificado correctamente")
            }.onFailure { onError("El código no es válido o ha caducado") }
        }
    }

    fun deleteAccount(password: String, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                closeChat()
                container.authRepository.deleteAccount(password)
            }.onSuccess {
                logout()
            }.onFailure {
                val message = when ((it as? retrofit2.HttpException)?.code()) {
                    403 -> "Contraseña incorrecta"
                    429 -> "Demasiados intentos. Espera un momento y vuelve a probar."
                    else -> "No se pudo eliminar la cuenta"
                }
                onError(message)
            }
        }
    }

    private fun accountErrorMessage(error: Throwable, fallback: String): String =
        when ((error as? retrofit2.HttpException)?.code()) {
            429 -> "Demasiados intentos. Espera un momento y vuelve a probar."
            400 -> "El código no es válido o ha caducado"
            else -> fallback
        }

    fun saveServerBaseUrl(rawBaseUrl: String, onError: (String) -> Unit): Boolean {
        val normalized = try {
            ServerUrlConfig.normalizeAndValidate(rawBaseUrl)
        } catch (ex: IllegalArgumentException) {
            onError(ex.message ?: "URL de servidor no valida")
            return false
        }
        useServer(normalized) { container.serverUrlStore.baseUrl = normalized }
        return true
    }

    private fun useServer(url: String, save: () -> Unit) {
        val before = container.serverUrlStore.baseUrl
        if (before == url) {
            save()
            return
        }
        val wasLoggedIn = _isLoggedIn.value // clear() ya avisa del cierre, y después sería siempre false
        loginJob?.cancel() // quien estuviera entrando lo hacía en el servidor anterior
        container.sessionStore.clear() // antes de cambiarlo: el token de esta sesión no puede salir hacia el servidor nuevo
        save()
        _serverBaseUrl.value = url
        if (wasLoggedIn) {
            wipeLocalCaches()
            sessionEnded()
        } else if (container.sessionStore.cacheServer == null) {
            // Sesion iniciada antes de que se guardara este dato: lo que hay en Room es del servidor anterior
            container.sessionStore.cacheServer = before
        }
    }

    fun resetServerBaseUrl() {
        useServer(ServerUrlConfig.DEFAULT_API_BASE_URL) { container.serverUrlStore.reset() }
    }

    private fun clearFamilyScopedState() {
        _familyStats.value = null
        _familyMembers.value = emptyList()
        _onlineUserIds.value = emptySet()
        _userRecipeRankings.value = emptyList()
        _familyInfo.value = null
        _recipeRatings.value = emptyList()
        _chatMessages.value = emptyList()
        _chatHasMoreOlder.value = false
        chatOldestCursor = null
        _chatUnread.value = 0
        _recipeNextPage.value = 1
        _recipeHasMore.value = false
    }

    private val _familyMembers = MutableStateFlow<List<FamilyMemberDto>>(emptyList())
    val familyMembers: StateFlow<List<FamilyMemberDto>> = _familyMembers.asStateFlow()

    private val _onlineUserIds = MutableStateFlow<Set<String>>(emptySet())
    val onlineUserIds: StateFlow<Set<String>> = _onlineUserIds.asStateFlow()

    private val _userRecipeRankings = MutableStateFlow<List<UserRecipeRankingDto>>(emptyList())
    val userRecipeRankings: StateFlow<List<UserRecipeRankingDto>> = _userRecipeRankings.asStateFlow()

    private val _families = MutableStateFlow<List<FamilyDto>>(emptyList())
    val families: StateFlow<List<FamilyDto>> = _families.asStateFlow()

    private val _familyInfo = MutableStateFlow<FamilyDto?>(null)
    val familyInfo: StateFlow<FamilyDto?> = _familyInfo.asStateFlow()

    /** La familia ha cambiado sin pedirlo. Espera a que la pantalla principal lo enseñe: los chats se cierran a la vez. */
    private val _familyNotice = MutableStateFlow<String?>(null)
    val familyNotice: StateFlow<String?> = _familyNotice.asStateFlow()

    fun familyNoticeShown(notice: String) {
        _familyNotice.compareAndSet(notice, null)
    }

    /** Nombre e imagen del grupo familiar activo. */
    fun loadFamilyInfo() {
        viewModelScope.launch {
            refreshFamiliesFromServer()
        }
    }

    private var familiesAsked = 0
    private var familiesShown = 0

    private suspend fun refreshFamiliesFromServer(): List<FamilyDto> {
        val account = account() ?: return _families.value
        val asked = ++familiesAsked
        runCatching { container.familyMemberRepository.families() }
            .onSuccess { families ->
                // Una anterior que llega después puede no saber que ya se ha vuelto a entrar
                if (account() != account || asked < familiesShown) return@onSuccess
                familiesShown = asked
                _families.value = families
                val currentFamilyId = container.sessionStore.familyId
                val active = families.firstOrNull { it.id == currentFamilyId }
                    ?: families.firstOrNull()
                if (active != null) {
                    val back = withoutFamily == account // los chats se cerraron: hay que volver a abrirlos
                    if (active.id != currentFamilyId || back) {
                        enterFamily(active) // pone también su ficha. El aviso puede esperar, y entretanto elegirse otra
                        if (currentFamilyId == null || back) _userMessage.emit("Familia activa: ${active.name}")
                        else _familyNotice.value = "Ya no estás en la familia que veías. Ahora ves ${active.name}"
                    } else {
                        if (active.role != container.sessionStore.familyRole) container.familyMemberRepository.setActiveFamily(active)
                        _familyInfo.value = active
                    }
                } else if (withoutFamily != account) {
                    leaveFamily()
                    withoutFamily = account
                    _noFamily.value = true
                    if (currentFamilyId != null) _familyNotice.value = NO_FAMILY
                }
            }
        return _families.value
    }

    /** La cuenta que se ha quedado sin familia, mientras siga así. */
    private var withoutFamily: Any? = null
    private val _noFamily = MutableStateFlow(false)

    /** Se ha quedado sin familia: los chats se cierran y no se abren, que el servidor los rechazaría sin fin. */
    val noFamily: StateFlow<Boolean> = _noFamily.asStateFlow()

    private val _chatsClosed = MutableStateFlow(0)

    /** Cuántas veces se han cerrado los chats sin pedirlo. Si se vuelve enseguida a la misma familia, es lo único que cambia. */
    val chatsClosed: StateFlow<Int> = _chatsClosed.asStateFlow()

    private fun leaveFamily() {
        _chatsClosed.value++
        chatVisit++ // la conversación que se estuviera abriendo ya no se abre
        closeChat()
        closePrivateChat()
        stopChatBadge()
        clearFamilyScopedState()
        _familyNotice.value = null
        withoutFamily = null
        _noFamily.value = false
    }

    /** Entra en [family], la haya elegido la persona o sea la que le queda: nada de la anterior sigue abierto. */
    private fun enterFamily(family: FamilyDto) {
        leaveFamily()
        container.familyMemberRepository.setActiveFamily(family)
        _familyInfo.value = family
        refresh()
        loadFamilyStats()
        loadFamilyActivity()
        loadFamilyMembers()
        loadUserRecipeRankings()
        startChatBadge()
    }

    fun switchActiveFamily(familyId: String) {
        if (familyId == container.sessionStore.familyId) return
        viewModelScope.launch {
            val families = _families.value.ifEmpty { refreshFamiliesFromServer() }
            val target = families.firstOrNull { it.id == familyId }
            if (target == null) {
                _userMessage.emit("No se pudo cambiar de familia")
                return@launch
            }
            familiesShown = ++familiesAsked // lo que se preguntó antes de elegirla ya no cuenta
            enterFamily(target)
            _userMessage.emit("Familia activa: ${target.name}")
        }
    }

    fun createFamily(name: String, onDone: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { container.familyMemberRepository.createFamily(name) }
                .onSuccess { created ->
                    onDone()
                    refreshFamiliesFromServer()
                    _userMessage.emit("Familia creada: ${created.name}")
                }
                .onFailure { onError("No se pudo crear la familia") }
        }
    }

    fun copyRecipeToFamily(recipeId: String, targetFamilyId: String) {
        viewModelScope.launch {
            runCatching { container.recipeRepository.copyToFamily(recipeId, targetFamilyId) }
                .onSuccess {
                    val targetName = _families.value.firstOrNull { it.id == targetFamilyId }?.name
                    _userMessage.emit(
                        if (targetName != null) "Receta y fotos copiadas a $targetName"
                        else "Receta copiada"
                    )
                }
                .onFailure { _userMessage.emit("No se pudo copiar la receta") }
        }
    }

    // En lo que sigue, familyId es la familia que veía la persona al pedirlo.

    fun uploadFamilyAvatar(familyId: String, context: Context, uri: Uri) {
        val account = account()
        viewModelScope.launch {
            val result = runCatching {
                asOneSession { container.familyMemberRepository.uploadFamilyAvatar(familyId, context, uri) }
            }
            if (account() != account) return@launch
            result.onSuccess {
                if (isActive(familyId)) _familyInfo.value = it
                _userMessage.emit("Imagen del grupo actualizada")
            }.onFailure {
                _userMessage.emit("No se pudo actualizar la imagen del grupo")
            }
        }
    }

    /** Lista de miembros de la familia; offline mantiene la ultima carga en memoria. */
    fun loadFamilyMembers() {
        viewModelScope.launch {
            val familyId = container.sessionStore.familyId ?: return@launch
            runCatching { container.familyMemberRepository.members() }
                .onSuccess {
                    // Descarta respuestas tardias si el usuario ya cambio de familia.
                    if (familyId == container.sessionStore.familyId) _familyMembers.value = it
                }
        }
    }

    /** Snapshot inicial de presencia; las actualizaciones en vivo llegan por WebSocket. */
    fun loadPresence() {
        viewModelScope.launch {
            val familyId = container.sessionStore.familyId ?: return@launch
            runCatching { container.familyMemberRepository.presence() }
                .onSuccess {
                    if (familyId == container.sessionStore.familyId) {
                        _onlineUserIds.value = it.onlineUserIds.toSet()
                    }
                }
        }
    }

    private fun canManage(role: String?) = role == "ADMIN" || role == "OWNER"

    private fun isActive(familyId: String) = familyId == container.sessionStore.familyId

    fun updateMemberRole(familyId: String, userId: String, newRole: String) {
        if (newRole != "MEMBER" && newRole != "ADMIN") return
        viewModelScope.launch {
            runCatching { container.familyMemberRepository.updateRole(familyId, userId, newRole) }
                .onSuccess { updated ->
                    showUpdatedMember(familyId, updated)
                    _userMessage.emit("Rol actualizado")
                }
                .onFailure { _userMessage.emit("No se pudo cambiar el rol") }
        }
    }

    private fun showUpdatedMember(familyId: String, updated: FamilyMemberDto) {
        if (!isActive(familyId)) return
        _familyMembers.update { members -> members.map { if (it.userId == updated.userId) updated else it } }
    }

    fun loadUserRecipeRankings() {
        viewModelScope.launch {
            val familyId = container.sessionStore.familyId ?: return@launch
            runCatching { container.familyMemberRepository.userRecipeRankings() }
                .onSuccess {
                    if (familyId == container.sessionStore.familyId) _userRecipeRankings.value = it
                }
        }
    }

    fun updateMember(
        familyId: String,
        userId: String,
        displayName: String,
        email: String,
        passwordAction: String?,
        temporaryPassword: String?,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                container.familyMemberRepository.updateMember(
                    familyId = familyId,
                    userId = userId,
                    displayName = displayName,
                    email = email,
                    passwordAction = passwordAction,
                    temporaryPassword = temporaryPassword
                )
            }.onSuccess { updated ->
                showUpdatedMember(familyId, updated)
                onDone()
                _userMessage.emit("Miembro actualizado")
            }.onFailure {
                onError("No se pudo actualizar el miembro")
            }
        }
    }

    fun removeMember(familyId: String, userId: String) {
        viewModelScope.launch {
            runCatching { container.familyMemberRepository.remove(familyId, userId) }
                .onSuccess {
                    if (isActive(familyId)) _familyMembers.update { members -> members.filterNot { it.userId == userId } }
                    loadFamilyStats()
                    loadFamilyActivity()
                    _userMessage.emit("Miembro expulsado")
                }
                .onFailure { _userMessage.emit("No se pudo expulsar al miembro") }
        }
    }

    /** Carga las stats del servidor; si falla (offline) se mantiene el fallback local. */
    fun loadFamilyStats() {
        viewModelScope.launch {
            val familyId = container.sessionStore.familyId ?: return@launch
            runCatching { container.familyMemberRepository.stats() }
                .onSuccess {
                    if (familyId == container.sessionStore.familyId) _familyStats.value = it
                }
        }
    }

    fun markOnboardingDone() {
        container.onboardingPreference.onboardingDone = true
        _onboardingDone.value = true
    }

    fun toggleStockFilter() { _filterByStock.value = !_filterByStock.value }

    /** Avisos para quien está ahora: si al darlos ya hay otra persona, no son para ella. */
    fun teller(): (String) -> Unit {
        val account = account()
        return { text -> if (account() == account) viewModelScope.launch { _userMessage.emit(text) } }
    }

    /** Se mira en el teléfono si sigue: al borrarla otra persona, a la pantalla puede llegarle antes que ya no tiene pasos. */
    fun tellRecipeChanged(recipeId: String) {
        val tell = teller()
        viewModelScope.launch { if (container.recipeRepository.recipe(recipeId).first()?.deleted == false) tell(CHANGED_MEANWHILE) }
    }

    fun updateDisplayName(newName: String, onDone: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { container.userRepository.updateDisplayName(newName) }
                .onSuccess { response ->
                    _displayName.value = response.displayName
                    onDone()
                    _userMessage.emit("Nombre actualizado")
                }
                .onFailure { onError("Error al actualizar el nombre") }
        }
    }

    fun uploadAvatar(context: Context, uri: Uri) {
        val account = account()
        viewModelScope.launch {
            runCatching {
                val response = asOneSession { container.userRepository.uploadAvatar(uri, context) }
                if (account() != account) return@launch
                _avatarUrl.value = response.avatarUrl
                _userMessage.emit("Foto de perfil actualizada")
            }.onFailure {
                if (account() == account) _userMessage.emit("Error al subir la foto")
            }
        }
    }

    fun inviteMember(familyId: String, email: String, role: String, onDone: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                container.familyMemberRepository.invite(familyId, email, role)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                onError("No se ha podido invitar. Revisa el correo y la conexión. Solo puede invitar quien administra la familia.")
                return@launch
            }
            onDone()
            loadFamilyMembers()
            // El servidor no dice si ese correo tiene cuenta, para que nadie lo averigüe así
            _userMessage.emit("Si ese correo ya tiene cuenta, la persona está ahora en la familia")
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                if (_noFamily.value) {
                    // No hay nada que traer: se mira si ya está en alguna, y al entrar en ella se vuelve a llamar aquí
                    refreshFamiliesFromServer()
                    if (_noFamily.value) _userMessage.emit(NO_FAMILY)
                    return@launch
                }
                container.recipeRepository.refresh()
                container.stockRepository.refresh()
                // Sube lo pendiente antes de traer cambios: un pull solo adelantaría el cursor
                // sobre filas protegidas y el push siguiente quedaría en conflicto.
                try {
                    if (!container.syncRepository.syncUntilComplete()) _userMessage.emit(INCOMPLETE_SYNC)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Sin red o servidor caído: lo pendiente lo sube SyncWorker
                }
                _recipeNextPage.value = 1
                _recipeHasMore.value = container.recipeRepository.totalPages > 1
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // Sesion invalidada (p.ej. cuenta borrada o refresh token revocado):
                // el authenticator ya limpio la sesion; volver a login sin crashear.
                if (!container.authRepository.isLoggedIn) sessionEnded()
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun loadNextRecipePage() {
        val next = _recipeNextPage.value
        if (!_recipeHasMore.value) return
        viewModelScope.launch {
            runCatching { container.recipeRepository.loadPage(next) }
                .onSuccess {
                    _recipeNextPage.value = next + 1
                    _recipeHasMore.value = next + 1 < container.recipeRepository.totalPages
                }
        }
    }

    private var pendingSyncJob: Job? = null

    /**
     * Programa una subida por cada edición sin subir de la familia activa, también si quedó algo anterior
     * que no pudo subir. Que la sincronización retire filas no programa nada. Sin familia activa (sesión
     * cerrada u otro servidor) cancela la que hubiera.
     */
    private fun uploadPendingWhenOnline(workManager: WorkManager) {
        // La pantalla se vuelve a crear al girar el móvil: no es una edición nueva
        if (pendingSyncJob?.isActive == true) return
        pendingSyncJob = viewModelScope.launch {
            var known = emptySet<PendingRow>()
            container.sessionStore.familyIdFlow
                .flatMapLatest { familyId ->
                    if (familyId.isNullOrBlank()) flowOf(null to emptySet())
                    else container.database.pendingSyncDao().observePending(familyId).map { familyId to it.toSet() }
                }
                .distinctUntilChanged()
                .collect { (familyId, pending) ->
                    if (familyId == null) SyncWorker.cancelPending(workManager)
                    else if (!known.containsAll(pending)) SyncWorker.enqueuePending(workManager)
                    known = pending
                }
        }
    }

    fun scheduleSync(workManager: WorkManager) {
        uploadPendingWhenOnline(workManager)
        val syncRequest = PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        workManager.enqueueUniquePeriodicWork("family-sync", ExistingPeriodicWorkPolicy.UPDATE, syncRequest)

        val expiryRequest = PeriodicWorkRequestBuilder<ExpiryNotificationWorker>(24, TimeUnit.HOURS)
            .build()
        workManager.enqueueUniquePeriodicWork("expiry-check", ExistingPeriodicWorkPolicy.KEEP, expiryRequest)
    }

    val menuItems: StateFlow<List<MenuItemEntity>> =
        container.sessionStore.familyIdFlow.flatMapLatest { familyId ->
            if (familyId.isNullOrBlank()) flowOf(emptyList())
            else container.database.menuItemDao().observeMenuItems(familyId)
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val shoppingLists: StateFlow<List<ShoppingListEntity>> =
        container.shoppingListRepository.shoppingLists
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun ingredientsFor(recipeId: String): Flow<List<RecipeIngredientEntity>> =
        container.sessionStore.familyIdFlow.flatMapLatest { familyId ->
            if (familyId.isNullOrBlank()) flowOf(emptyList())
            else container.database.recipeIngredientDao().observeIngredients(recipeId, familyId)
        }

    fun stepsFor(recipeId: String): Flow<List<RecipeStepEntity>> =
        container.sessionStore.familyIdFlow.flatMapLatest { familyId ->
            if (familyId.isNullOrBlank()) flowOf(emptyList())
            else container.database.recipeStepDao().observeSteps(recipeId, familyId)
        }

    fun itemsFor(listId: String): Flow<List<ShoppingListItemEntity>> =
        container.shoppingListRepository.itemsFor(listId)

    val favoriteIds: StateFlow<Set<String>> =
        container.sessionStore.familyIdFlow.flatMapLatest { familyId ->
            if (familyId.isNullOrBlank()) flowOf(emptySet())
            else container.database.favoriteRecipeDao().observeFavorites(familyId).map { list -> list.map { it.recipeId }.toSet() }
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun isFavorite(recipeId: String): Flow<Boolean> =
        container.favoriteRepository.isFavorite(recipeId)

    fun toggleFavorite(recipeId: String) {
        viewModelScope.launch {
            runCatching { container.favoriteRepository.toggle(recipeId) }.onSuccess { syncSoon(FORBIDDEN_FAVORITE) }
        }
    }

    fun checkItem(item: ShoppingListItemEntity, checked: Boolean) {
        viewModelScope.launch {
            shoppingWrite(NOT_SAVED_SHOPPING) { container.shoppingListRepository.checkItem(item, checked) }
        }
    }

    private val familyIngredients: Flow<List<RecipeIngredientEntity>> =
        container.sessionStore.familyIdFlow.flatMapLatest { familyId ->
            if (familyId.isNullOrBlank()) flowOf(emptyList())
            else container.database.recipeIngredientDao().observeAllIngredients(familyId)
        }

    /** Nombres de los ingredientes de cada receta, para buscarla por lo que lleva. */
    val ingredientNames: StateFlow<Map<String, List<String>>> = familyIngredients
        .map { list -> list.groupBy({ it.recipeId }, { it.name }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private fun shoppingCatalog(listId: String): Flow<List<ShoppingSuggestion>> = combine(
        container.shoppingListRepository.history,
        container.stockRepository.stockItems,
        familyIngredients
    ) { history, stock, ingredients -> ShoppingSuggestions.catalog(history, stock, ingredients, listId) }

    private fun namesIn(listId: String): Flow<Set<String>> =
        container.shoppingListRepository.itemsFor(listId)
            .map { items -> items.map { ShoppingSuggestions.normalize(it.name) }.toSet() }

    fun suggestionsFor(listId: String, query: Flow<String>): Flow<List<ShoppingSuggestion>> =
        combine(shoppingCatalog(listId), namesIn(listId), query) { catalog, inList, q ->
            ShoppingSuggestions.matching(catalog, q, inList)
        }

    fun habitualesFor(listId: String): Flow<List<ShoppingSuggestion>> =
        combine(shoppingCatalog(listId), namesIn(listId)) { catalog, inList ->
            ShoppingSuggestions.habituales(catalog, inList)
        }

    /**
     * Escrituras de la lista de la compra: se guardan en el teléfono y se suben enseguida. Si lo
     * escrito no es válido se avisa con [invalidMessage]; devuelve si se ha guardado.
     */
    private suspend fun shoppingWrite(invalidMessage: String, block: suspend () -> Boolean): Boolean =
        shoppingSaved(block).also { saved -> if (!saved) _userMessage.emit(invalidMessage) }

    private suspend fun shoppingSaved(block: suspend () -> Boolean): Boolean {
        val saved = try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        if (saved) syncSoon(FORBIDDEN_SHOPPING)
        return saved
    }

    /**
     * Sube lo guardado sin esperar al worker. Sin red o con el servidor caído no se avisa: queda
     * pendiente y SyncWorker lo reintenta. Un 403 (solo OWNER y ADMIN escriben) sí se explica.
     */
    private fun syncSoon(forbiddenMessage: String) {
        viewModelScope.launch {
            try {
                container.syncRepository.syncUntilComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: retrofit2.HttpException) {
                if (e.code() == 403) _userMessage.emit(forbiddenMessage)
            } catch (e: Exception) {
                // Queda pendiente: lo sube SyncWorker cuando haya red
            }
        }
    }

    private val _makingShoppingList = MutableStateFlow(false)
    val makingShoppingList: StateFlow<Boolean> = _makingShoppingList.asStateFlow()

    /**
     * La lista la hace el servidor con lo que él tiene: antes se sube lo pendiente y después se descarga.
     * Si la semana ya tiene una, se avisa con [onExisting] en vez de hacer otra, salvo que se pida con [another].
     */
    fun makeShoppingListFromMenu(
        monday: LocalDate,
        another: Boolean = false,
        onExisting: (ShoppingListEntity) -> Unit = {},
        onReady: (String) -> Unit
    ) {
        val family = container.sessionStore.familyId ?: return
        if (_makingShoppingList.value) return
        val account = account()
        fun stillHere() = isActive(family) && account() == account
        _makingShoppingList.value = true
        viewModelScope.launch {
            var created: String? = null
            val problem = try {
                // En una sola sesión: si a medias sale esta persona y entra otra, la lista no se hace en su nombre
                val existing = container.sessionStore.asOneSession {
                    // Puede haber ya una lista de esa semana entre lo que queda por descargar
                    if (!container.syncRepository.syncUntilComplete(family)) throw NoMenuList(MENU_LIST_INCOMPLETE)
                    if (!container.menuItemRepository.hasRecipes(family, monday)) throw NoMenuList(MENU_LIST_EMPTY_WEEK)
                    val found = if (another) null else container.shoppingListRepository.listOfWeek(family, monday)
                    if (found == null) {
                        // El servidor la hace con lo que tiene: le faltaría lo que aquí siga sin subir
                        if (container.syncRepository.hasPending(family)) throw NoMenuList(MENU_LIST_PENDING)
                        created = container.shoppingListRepository.generateFromMenu(family, monday, menuShoppingListName(monday))
                        check(container.syncRepository.syncUntilComplete(family)) { "La lista hecha aún no ha llegado" }
                    }
                    found
                }
                if (stillHere()) {
                    if (existing != null) onExisting(existing) else created?.let(onReady)
                }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                when {
                    created != null -> if (e is java.io.IOException) MENU_LIST_ON_ITS_WAY else MENU_LIST_DOWNLOADING
                    e is NoMenuList -> e.reason
                    e is java.io.IOException -> MENU_LIST_NEEDS_NETWORK
                    e is retrofit2.HttpException && e.code() == 403 -> FORBIDDEN_SHOPPING
                    else -> MENU_LIST_FAILED
                }
            } finally {
                _makingShoppingList.value = false
            }
            // Con el botón ya suelto: si hay otro aviso a la vista, este espera su turno
            if (problem != null && stillHere()) _userMessage.emit(problem)
        }
    }

    private class NoMenuList(val reason: String) : Exception(reason)

    fun createShoppingList(onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val id = container.shoppingListRepository.createList(defaultShoppingListName(LocalDate.now()))
            if (id == null) {
                _userMessage.emit(NOT_SAVED_SHOPPING)
                return@launch
            }
            syncSoon(FORBIDDEN_SHOPPING)
            onCreated(id)
        }
    }

    private val missingMutex = Mutex()

    private fun openList(lists: List<ShoppingListEntity>) = lists.firstOrNull { !it.completed }

    /**
     * Lo que falta de una receta va a la última lista sin terminar; si no hay ninguna, se crea.
     * De uno en uno: dos toques seguidos crearían dos listas o apuntarían lo mismo dos veces.
     * [familyId], la de la receta: si mientras espera cambia la familia o la cuenta, ni se apunta ni se dice nada.
     */
    fun addMissingToShopping(familyId: String, name: String, quantity: Double?, unit: String?) {
        val account = account() ?: return
        fun sameOwner() = isActive(familyId) && account() == account
        // El servidor solo deja escribir listas a OWNER y ADMIN: guardarlo aquí dejaría algo que nunca sube
        fun allowed() = sameOwner() && canManage(container.sessionStore.familyRoleFlow.value)
        suspend fun say(text: String) {
            if (sameOwner()) _familyMessage.emit(if (allowed()) text else FORBIDDEN_SHOPPING)
        }
        viewModelScope.launch {
            missingMutex.withLock {
                val repository = container.shoppingListRepository
                val open = openList(repository.shoppingLists.first().filter { it.familyId == familyId })
                val listed = open != null && repository.itemsFor(open.id).first().any {
                    !it.checked && ShoppingSuggestions.normalize(it.name) == ShoppingSuggestions.normalize(name)
                }
                if (open != null && listed) {
                    say("$name ya está en la lista «${open.name}»")
                    return@withLock
                }
                val listName = open?.name ?: defaultShoppingListName(LocalDate.now())
                // El servidor guarda tres decimales, y al cambiar las raciones salen más. Lo que quedaría en cero va con el mínimo
                val rounded = quantity?.let { BigDecimal.valueOf(it).setScale(3, RoundingMode.HALF_UP).toDouble().coerceAtLeast(if (it > 0) 0.001 else 0.0) }
                val saved = shoppingSaved { repository.addToListOrNew(familyId, open?.id, listName, name, rounded, unit, ::allowed) }
                say(if (saved) "$name, en la lista «$listName»" else INVALID_SHOPPING_ITEM)
            }
        }
    }

    fun renameShoppingList(list: ShoppingListEntity, name: String) {
        viewModelScope.launch { shoppingWrite(NOT_SAVED_SHOPPING) { container.shoppingListRepository.renameList(list, name) } }
    }

    fun deleteShoppingList(list: ShoppingListEntity) {
        viewModelScope.launch { shoppingWrite(NOT_SAVED_SHOPPING) { container.shoppingListRepository.deleteList(list) } }
    }

    /** Cantidad escrita: vacía es «sin cantidad»; algo que no es un número se avisa y no se guarda. */
    private suspend fun shoppingQuantity(text: String): Result<Double?> {
        if (text.isBlank()) return Result.success(null)
        val parsed = parseQuantity(text) ?: run {
            _userMessage.emit(INVALID_SHOPPING_QUANTITY)
            return Result.failure(IllegalArgumentException(INVALID_SHOPPING_QUANTITY))
        }
        return Result.success(parsed)
    }

    fun addShoppingItem(listId: String, name: String, quantityText: String, unit: String?, note: String?) {
        viewModelScope.launch {
            val quantity = shoppingQuantity(quantityText).getOrElse { return@launch }
            shoppingWrite(INVALID_SHOPPING_ITEM) { container.shoppingListRepository.addItem(listId, name, quantity, unit, note) }
        }
    }

    /** Las sugerencias se guardan todas y se suben de una vez; si alguna no cabe se avisa una sola vez. */
    fun addShoppingSuggestions(listId: String, picks: List<ShoppingSuggestion>) {
        viewModelScope.launch {
            val results = picks.map { s ->
                runCatching { container.shoppingListRepository.addItem(listId, s.name, s.quantity, s.unit, s.note) }
                    .getOrDefault(false)
            }
            if (results.any { it }) syncSoon(FORBIDDEN_SHOPPING)
            if (results.any { !it }) _userMessage.emit(INVALID_SHOPPING_ITEM)
        }
    }

    /** [onSaved] solo corre si se ha guardado: el editor se cierra entonces y si no conserva lo escrito. */
    fun updateShoppingItem(
        item: ShoppingListItemEntity, name: String, quantityText: String, unit: String?, note: String?,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val quantity = shoppingQuantity(quantityText).getOrElse { return@launch }
            if (shoppingWrite(INVALID_SHOPPING_ITEM) {
                    container.shoppingListRepository.updateItem(item, name, quantity, unit, note)
                }) onSaved()
        }
    }

    /** [onDeleted] solo corre si el producto se ha quitado: «Deshacer» no se ofrece sobre un fallo. */
    fun deleteShoppingItem(item: ShoppingListItemEntity, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            if (shoppingWrite(NOT_SAVED_SHOPPING) { container.shoppingListRepository.deleteItem(item) }) onDeleted()
        }
    }

    /** «Deshacer» tras quitar un producto: lo devuelve como estaba, marcado o no. */
    fun restoreShoppingItem(item: ShoppingListItemEntity) {
        viewModelScope.launch {
            shoppingWrite(NOT_SAVED_SHOPPING) { container.shoppingListRepository.restoreItem(item) }
        }
    }

    val notes: StateFlow<List<FamilyNoteEntity>> = container.familyNoteRepository.notes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Cambios de aquí que perdieron contra otro dispositivo, hasta que la persona se da por enterada. */
    val discardedChanges: StateFlow<List<DiscardedChangeEntity>> = container.syncRepository.discardedChanges
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** [shown]: solo lo que tenía delante; puede haber llegado otro entretanto. */
    fun acknowledgeDiscarded(shown: List<DiscardedChangeEntity>) {
        viewModelScope.launch { container.syncRepository.forgetDiscarded(shown) }
    }

    val selectedTheme: StateFlow<AppTheme> = container.themePreference.selectedTheme
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppTheme.PIZARRA)

    val themeMode: StateFlow<ThemeMode> = container.themePreference.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)

    fun setTheme(theme: AppTheme) {
        viewModelScope.launch { container.themePreference.setTheme(theme) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.themePreference.setThemeMode(mode) }
    }

    val hapticsEnabled: StateFlow<Boolean> = container.themePreference.hapticsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { container.themePreference.setHapticsEnabled(enabled) }
    }

    val soundLevel: StateFlow<SoundLevel> = container.themePreference.soundLevel
        .onEach { SoundPlayer.setLevel(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SoundLevel.SILENCIO)

    fun setSoundLevel(level: SoundLevel) {
        viewModelScope.launch {
            container.themePreference.setSoundLevel(level)
            // Se aplica al instante y suena, para oir lo que se acaba de activar.
            SoundPlayer.setLevel(level)
            SoundPlayer.play(SoundEffect.SUCCESS)
        }
    }

    /** Hay que pedirlo al abrir el formulario: la familia activa puede cambiar antes de guardar. */
    fun formOwner(): FormOwner? = container.sessionStore.formOwner()

    /** [owner]: lo que dio [formOwner] al abrir el formulario. */
    fun createRecipe(input: RecipeInput, owner: FormOwner?, onSaved: () -> Unit, onError: (String) -> Unit) =
        saveRecipe("Receta creada", onSaved, onError) { container.recipeRepository.create(input, owner) }

    fun updateRecipe(
        recipe: RecipeEntity, shownIngredients: List<RecipeIngredientEntity>, shownSteps: List<RecipeStepEntity>, input: RecipeInput,
        onSaved: () -> Unit, onError: (String) -> Unit
    ) = saveRecipe("Receta actualizada", onSaved, onError) {
        container.recipeRepository.update(recipe, shownIngredients, shownSteps, input)
    }

    /** Se guarda en el teléfono y se sube enseguida. [onSaved] solo corre si se ha guardado: si no, el formulario conserva lo escrito. */
    private fun saveRecipe(doneMessage: String, onSaved: () -> Unit, onError: (String) -> Unit, save: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                save()
            } catch (e: CancellationException) {
                throw e
            } catch (e: RecipeNotSavedException) {
                onError(e.message)
                return@launch
            } catch (e: Exception) {
                onError(NOT_SAVED_SHOPPING)
                return@launch
            }
            onSaved()
            syncSoon(FORBIDDEN_RECIPE)
            _userMessage.emit(doneMessage)
        }
    }

    fun deleteRecipe(recipe: RecipeEntity) {
        viewModelScope.launch {
            runCatching { container.recipeRepository.delete(recipe) }
                .onSuccess {
                    syncSoon(FORBIDDEN_DELETE)
                    _userMessage.emit("Receta eliminada")
                }
        }
    }

    fun createStockItem(
        name: String, quantity: Double?, unit: String?,
        lowStockThreshold: Double?, expiresAt: String?, note: String?, owner: FormOwner?,
        onProblem: (String) -> Unit, onSaved: () -> Unit
    ) = save("Producto añadido a la despensa", FORBIDDEN_STOCK, onProblem, onSaved) {
        container.stockRepository.create(name, quantity, unit, lowStockThreshold, expiresAt, note, owner)
    }

    fun updateStockItem(
        item: StockItemEntity, name: String, quantity: Double?, unit: String?,
        lowStockThreshold: Double?, expiresAt: String?, note: String?,
        onProblem: (String) -> Unit, onSaved: () -> Unit
    ) = save("Producto de la despensa actualizado", FORBIDDEN_STOCK, onProblem, onSaved) {
        container.stockRepository.update(item, name, quantity, unit, lowStockThreshold, expiresAt, note)
    }

    private var saving = false

    /**
     * Guarda en el teléfono y sube enseguida. [write] devuelve por qué no se ha guardado: entonces va a [onProblem], para que
     * lo enseñe el formulario, y no se llama a [onSaved], para que conserve lo escrito.
     */
    private fun save(
        doneMessage: String, forbiddenMessage: String,
        onProblem: (String) -> Unit, onSaved: () -> Unit, write: suspend () -> String?
    ) {
        // Un segundo toque mientras se guarda crearía otro igual. Se contesta: el formulario espera respuesta para dejar salir
        if (saving) {
            onProblem(NOT_SAVED)
            return
        }
        saving = true
        viewModelScope.launch {
            val problem = try {
                write()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NOT_SAVED
            } finally {
                saving = false
            }
            if (problem != null) {
                onProblem(problem)
                return@launch
            }
            onSaved()
            syncSoon(forbiddenMessage)
            _userMessage.emit(doneMessage)
        }
    }

    fun deleteStockItem(item: StockItemEntity) {
        viewModelScope.launch {
            runCatching { container.stockRepository.delete(item) }
                .onSuccess {
                    syncSoon(FORBIDDEN_DELETE)
                    _userMessage.emit("Producto quitado de la despensa")
                }
        }
    }

    fun createNote(
        title: String, body: String, pinned: Boolean, owner: FormOwner?, onProblem: (String) -> Unit, onSaved: () -> Unit
    ) = save("Nota creada", FORBIDDEN_NOTE, onProblem, onSaved) {
        container.familyNoteRepository.create(title, body, pinned, owner)
    }

    fun updateNote(
        note: FamilyNoteEntity, title: String, body: String, pinned: Boolean, onProblem: (String) -> Unit, onSaved: () -> Unit
    ) = save("Nota actualizada", FORBIDDEN_NOTE, onProblem, onSaved) {
        container.familyNoteRepository.update(note, title, body, pinned)
    }

    fun deleteNote(note: FamilyNoteEntity) {
        viewModelScope.launch {
            runCatching { container.familyNoteRepository.delete(note) }
                .onSuccess {
                    syncSoon(FORBIDDEN_DELETE)
                    _userMessage.emit("Nota eliminada")
                }
        }
    }

    fun photosFor(recipeId: String): Flow<List<RecipePhotoEntity>> =
        container.recipePhotoRepository.photosFor(recipeId)

    /** [onEnd] recibe las descargadas; ninguna, si falla. */
    fun loadPhotos(recipeId: String, onEnd: (List<RecipePhotoEntity>) -> Unit) {
        viewModelScope.launch {
            onEnd(runCatching { container.recipePhotoRepository.loadPhotos(recipeId) }.getOrDefault(emptyList()))
        }
    }

    fun launchUploadPhoto(context: Context, recipeId: String, uri: Uri) {
        val account = account()
        val familyId = container.sessionStore.familyId ?: return
        viewModelScope.launch {
            runCatching {
                asOneSession {
                    val (bytes, contentType) = compressImage(context, uri)
                    container.recipePhotoRepository.upload(familyId, recipeId, bytes, contentType, null)
                }
            }.onSuccess { if (account() == account) _userMessage.emit("Foto añadida") }
             .onFailure { if (account() == account) _userMessage.emit("Error al subir la foto") }
        }
    }

    // ── Ratings ────────────────────────────────────────────────────────────────

    private val _recipeRatings = MutableStateFlow<List<RecipeRatingDto>>(emptyList())
    val recipeRatings: StateFlow<List<RecipeRatingDto>> = _recipeRatings.asStateFlow()

    private var ratedRecipeId: String? = null

    fun loadRatings(recipeId: String) {
        // Mientras llegan, o sin conexión, no se quedan las de la receta anterior
        if (ratedRecipeId != recipeId) _recipeRatings.value = emptyList()
        ratedRecipeId = recipeId
        viewModelScope.launch {
            val familyId = container.sessionStore.familyId ?: return@launch
            val account = account()
            runCatching { container.recipeRatingRepository.loadRatings(recipeId) }
                .onSuccess {
                    if (isActive(familyId) && account() == account && ratedRecipeId == recipeId) _recipeRatings.value = it
                }
        }
    }

    fun submitRating(recipeId: String, stars: Int, comment: String?, existingRatingId: String?,
                     onDone: () -> Unit, onError: (String) -> Unit) {
        val familyId = container.sessionStore.familyId ?: return onError("No se pudo guardar la valoración")
        val account = account()
        viewModelScope.launch {
            runCatching {
                if (existingRatingId == null) {
                    container.recipeRatingRepository.create(recipeId, stars, comment)
                } else {
                    container.recipeRatingRepository.update(recipeId, existingRatingId, stars, comment)
                }
            }.onSuccess { updated ->
                if (!isActive(familyId) || account() != account) return@onSuccess
                if (ratedRecipeId == recipeId) { // si ya se ve otra receta, esta valoración no es suya
                    val current = _recipeRatings.value.toMutableList()
                    val idx = current.indexOfFirst { it.id == updated.id }
                    if (idx >= 0) current[idx] = updated else current.add(0, updated)
                    _recipeRatings.value = current
                }
                onDone()
                loadUserRecipeRankings()
                _userMessage.emit("Valoración guardada")
            }.onFailure { onError("No se pudo guardar la valoración") }
        }
    }

    fun deleteRating(recipeId: String, ratingId: String, onDone: () -> Unit, onError: (String) -> Unit) {
        val account = account()
        viewModelScope.launch {
            runCatching { container.recipeRatingRepository.delete(recipeId, ratingId) }
                .onSuccess {
                    if (account() != account) return@onSuccess
                    _recipeRatings.value = _recipeRatings.value.filter { it.id != ratingId }
                    onDone()
                    loadUserRecipeRankings()
                    _userMessage.emit("Valoración eliminada")
                }
                .onFailure { onError("No se pudo eliminar la valoración") }
        }
    }

    fun assignToMenu(recipeId: String, plannedDate: String, mealType: String) {
        viewModelScope.launch {
            runCatching { container.menuItemRepository.assign(recipeId, plannedDate, mealType) }
                .onSuccess { _userMessage.emit("Comida añadida al menú") }
                .onFailure { _userMessage.emit("Error al añadir al menú") }
        }
    }

    fun removeFromMenu(item: org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity) {
        viewModelScope.launch {
            runCatching { container.menuItemRepository.remove(item) }
                .onSuccess { _userMessage.emit("Comida eliminada del menú") }
        }
    }

    fun deletePhoto(photo: RecipePhotoEntity) {
        viewModelScope.launch {
            runCatching { container.recipePhotoRepository.delete(photo) }
                .onSuccess { _userMessage.emit("Foto eliminada") }
        }
    }

    // ── Chat familiar (fase 1) ───────────────────────────────────────────────

    private val _chatMessages = MutableStateFlow<List<ChatMessageDto>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessageDto>> = _chatMessages.asStateFlow()

    private val _chatConnected = MutableStateFlow(false)
    val chatConnected: StateFlow<Boolean> = _chatConnected.asStateFlow()

    private val _chatLoading = MutableStateFlow(false)
    val chatLoading: StateFlow<Boolean> = _chatLoading.asStateFlow()

    private val _chatHasMoreOlder = MutableStateFlow(false)
    val chatHasMoreOlder: StateFlow<Boolean> = _chatHasMoreOlder.asStateFlow()

    private var chatOldestCursor: String? = null
    private var chatSocket: ChatSocket? = null
    private var chatPollingJob: Job? = null

    // ── Aviso de mensajes no leidos (badge del icono de chat) ────────────────

    private val _chatUnread = MutableStateFlow(0)
    val chatUnread: StateFlow<Int> = _chatUnread.asStateFlow()

    private var chatBadgeSocket: ChatSocket? = null
    /** Distingue cada conexión: la que se cierra aún puede avisar, y no debe tocar lo de la siguiente. */
    private var chatBadgeConnection: Any? = null

    private var familyChat: OpenFamilyChat? = null

    /**
     * El chat abierto y su familia: lo que se hace en él no depende de la que esté activa después.
     * Sin `data`: se compara con ===, y cerrar y volver a abrir el mismo chat es otra apertura.
     */
    private class OpenFamilyChat(val familyId: String, val account: Any?) {
        /** Cambia al vaciar el chat: lo que se pidió antes ya no vale. */
        var history = Any()

        fun sameChat(other: OpenFamilyChat?) = familyId == other?.familyId && account == other.account
    }

    // Ids ya contados: evita que ediciones/borrados (que reutilizan id) o
    // duplicados de reconexion inflen el contador.
    private val chatBadgeSeenIds = object : LinkedHashSet<String>() {
        override fun add(element: String): Boolean {
            val added = super.add(element)
            if (size > 500) iterator().let { it.next(); it.remove() }
            return added
        }
    }

    // ── Chat privado 1:1 ─────────────────────────────────────────────────────

    private val _conversations = MutableStateFlow<List<PrivateConversationDto>>(emptyList())
    val conversations: StateFlow<List<PrivateConversationDto>> = _conversations.asStateFlow()

    private val _privateChatUnread = MutableStateFlow<Map<String, Int>>(emptyMap())
    val privateChatUnread: StateFlow<Map<String, Int>> = _privateChatUnread.asStateFlow()

    // El aviso no dice de qué familia es la conversación: se sabe por la lista de esta. Mientras se pregunta
    // no cuenta; si no se ha podido saber, sí
    private var unreadOfAll = emptyMap<String, Int>()
    private val ownConversations = mutableSetOf<String>()
    private val foreignConversations = mutableSetOf<String>()
    private val unresolvedConversations = mutableSetOf<String>()
    private var conversationsAsked = 0
    private var conversationsShown = 0

    private val _privateMessages = MutableStateFlow<List<PrivateMessageDto>>(emptyList())
    val privateMessages: StateFlow<List<PrivateMessageDto>> = _privateMessages.asStateFlow()

    private val _privateChatConnected = MutableStateFlow(false)
    val privateChatConnected: StateFlow<Boolean> = _privateChatConnected.asStateFlow()

    private val _privateChatLoading = MutableStateFlow(false)
    val privateChatLoading: StateFlow<Boolean> = _privateChatLoading.asStateFlow()

    private val _privateChatHasMoreOlder = MutableStateFlow(false)
    val privateChatHasMoreOlder: StateFlow<Boolean> = _privateChatHasMoreOlder.asStateFlow()

    private var privateChatOldestCursor: String? = null
    private var privateChatSocket: ChatSocket? = null

    private var privateChat: OpenPrivateChat? = null

    /** Como [OpenFamilyChat], con la conversación. */
    private class OpenPrivateChat(val familyId: String, val conversationId: String, val account: Any?) {
        var history = Any()

        fun sameConversation(other: OpenPrivateChat?) =
            familyId == other?.familyId && conversationId == other.conversationId && account == other.account
    }

    private fun isCurrent(chat: OpenFamilyChat, history: Any) = familyChat === chat && chat.history === history

    private fun isCurrent(chat: OpenPrivateChat, history: Any) = privateChat === chat && chat.history === history

    /** Los sockets avisan desde otro hilo. Aquí se comprueba y se cambia en el principal, donde se abren y cierran los chats. */
    private fun onMain(update: () -> Unit) {
        viewModelScope.launch { update() }
    }

    // ── Avisos de actividad familiar ─────────────────────────────────────────

    private val _sectionsWithUnseenActivity = MutableStateFlow<Set<String>>(emptySet())
    val sectionsWithUnseenActivity: StateFlow<Set<String>> = _sectionsWithUnseenActivity.asStateFlow()

    /** Orden en que llegó un aviso o se abrió cada sección: una respuesta solo manda sobre lo anterior a su petición. */
    private val activityChangedAt = mutableMapOf<String, Int>()
    private var activityAnsweredAt = 0
    private var activityClock = 0

    /** Fetch inicial del estado de avisos; se llama junto a loadFamilyStats(). */
    fun loadFamilyActivity() {
        val asked = ++activityClock
        viewModelScope.launch {
            val familyId = container.sessionStore.familyId ?: return@launch
            val account = account()
            runCatching { container.familyMemberRepository.familyActivity() }
                .onSuccess {
                    if (isActive(familyId) && account() == account) applyActivitySnapshot(it, asked) // lo que se ha visto es de cada persona
                }
        }
    }

    private fun applyActivitySnapshot(activity: FamilyActivityDto, asked: Int) {
        if (asked < activityAnsweredAt) return // ya se ha aplicado otra posterior
        activityAnsweredAt = asked
        mapOf("RECIPE" to activity.recipe, "NOTE" to activity.note, "STOCK" to activity.stock).forEach { (section, news) ->
            if ((activityChangedAt[section] ?: 0) <= asked) {
                _sectionsWithUnseenActivity.update { if (news) it + section else it - section }
            }
        }
    }

    private fun handleActivityPing(ping: FamilyActivityPingDto) {
        if (ping.actorUserId != null && ping.actorUserId == myUserId) return // lo propio no es una novedad
        activityChangedAt[ping.section] = ++activityClock
        _sectionsWithUnseenActivity.update { it + ping.section }
    }

    /**
     * Marca una sección como vista al ir a su apartado: apaga el aviso y se lo dice al servidor, que da por visto todo lo
     * que haya en ese momento. Por eso solo cuenta lo que se abre con el aviso a la vista: si la novedad se sabe después,
     * se enciende y se apaga al volver a entrar. Decirlo más tarde taparía lo publicado entretanto.
     */
    fun markSectionSeen(section: String) {
        if (section !in _sectionsWithUnseenActivity.value) return
        activityChangedAt[section] = ++activityClock
        _sectionsWithUnseenActivity.update { it - section }
        viewModelScope.launch {
            runCatching { container.familyMemberRepository.markSectionSeen(section) }
        }
    }

    /**
     * Conexion en tiempo real ligera, viva mientras hay sesion, solo para
     * contar mensajes nuevos de otros miembros con el chat cerrado.
     */
    fun startChatBadge() {
        if (chatBadgeSocket != null || !_isLoggedIn.value || _noFamily.value) return
        val family = container.sessionStore.familyId ?: return
        val connection = Any()
        chatBadgeConnection = connection
        fun whileOpen(update: () -> Unit) = onMain { if (chatBadgeConnection === connection) update() }
        chatBadgeSocket = container.chatRepository.openRealtime(
            family = family,
            onMessage = { msg ->
                whileOpen {
                    // Registrar el id SIEMPRE (tambien con el chat abierto): una
                    // edicion posterior del mismo mensaje no debe contar como nuevo.
                    val firstTime = chatBadgeSeenIds.add(msg.id)
                    val fromOther = msg.authorUserId != null && msg.authorUserId != myUserId
                    if (firstTime && familyChat == null && fromOther && !msg.deleted) {
                        _chatUnread.update { it + 1 }
                    }
                }
            },
            onConnectionChange = {},
            onPresenceUpdate = { online -> whileOpen { _onlineUserIds.value = online } },
            onInboxPing = { ping -> whileOpen { handlePrivateInboxPing(ping) } },
            onActivityPing = { ping -> whileOpen { handleActivityPing(ping) } },
            // Puede que ya no esté en la familia: si es así, se pasa a la que le quede
            onRejected = { whileOpen { loadFamilyInfo() } }
        )
    }

    private fun handlePrivateInboxPing(ping: PrivateInboxPingDto) {
        if (ping.conversationId == privateChat?.conversationId || ping.conversationId in foreignConversations) return
        unreadOfAll += ping.conversationId to ((unreadOfAll[ping.conversationId] ?: 0) + 1)
        showPrivateUnread()
        if (ping.conversationId !in ownConversations) loadConversations(quiet = true)
    }

    private fun showPrivateUnread() {
        _privateChatUnread.value = unreadOfAll.filterKeys { it in ownConversations || it in unresolvedConversations }
    }

    /** Llega la lista de esta familia, pedida cuando ya se conocían [asked]: las que no trae son de otra. */
    private fun conversationsListed(asked: Set<String>, listed: List<PrivateConversationDto>) {
        ownConversations += listed.map { it.conversationId }
        foreignConversations += asked - ownConversations
        unresolvedConversations -= ownConversations + foreignConversations
        showPrivateUnread()
    }

    fun stopChatBadge() {
        chatBadgeConnection = null
        chatBadgeSocket?.disconnect()
        chatBadgeSocket = null
        chatBadgeSeenIds.clear()
        _chatUnread.value = 0
        unreadOfAll = emptyMap()
        ownConversations.clear()
        foreignConversations.clear()
        unresolvedConversations.clear()
        showPrivateUnread()
        _conversations.value = emptyList()
        _sectionsWithUnseenActivity.value = emptySet()
        activityChangedAt.clear()
    }

    /** Bandeja de conversaciones privadas del usuario en la familia activa. [quiet]: nadie la ha pedido, no se avisa si falla. */
    fun loadConversations(quiet: Boolean = false) {
        val family = container.sessionStore.familyId ?: return
        val account = account()
        val asked = unreadOfAll.keys
        val request = ++conversationsAsked
        viewModelScope.launch {
            val result = runCatching { container.privateChatRepository.listConversations(family) }
            // También la persona: otra de la misma familia vería con quién habla y qué se dicen
            if (!isActive(family) || account() != account) return@launch
            result
                .onSuccess {
                    if (request > conversationsShown) { // una anterior puede no traer la que se acaba de abrir
                        conversationsShown = request
                        _conversations.value = it
                    }
                    conversationsListed(asked, it)
                }
                .onFailure {
                    unresolvedConversations += asked - ownConversations - foreignConversations
                    showPrivateUnread()
                    if (!quiet) _userMessage.emit("No se pudieron cargar las conversaciones")
                }
        }
    }

    /** Cambia cada vez que se pide o se abre un chat: la respuesta a una petición anterior ya no abre nada. */
    private var chatVisit = 0

    /** Crea o recupera la conversacion con otro miembro. Llamado desde el boton Mensaje en Miembros. */
    fun createOrGetConversation(familyId: String, otherUserId: String, onResult: (PrivateConversationDto) -> Unit) {
        val account = account()
        val visit = ++chatVisit
        viewModelScope.launch {
            val result = runCatching { container.privateChatRepository.createOrGetConversation(familyId, otherUserId) }
            if (!isActive(familyId) || account() != account) return@launch // ya se ve otra familia: abrirla ahí confundiría
            if (visit != chatVisit) return@launch // después se ha ido a otro chat: abrir este cambiaría a quién se escribe
            result
                .onSuccess { conversation ->
                    loadConversations()
                    onResult(conversation)
                }
                .onFailure { _userMessage.emit("No se pudo abrir la conversacion") }
        }
    }

    /** Marca una conversacion como leida (limpia su contador) al abrirla, sin conectar el socket todavia. */
    fun markConversationRead(conversationId: String) {
        unreadOfAll -= conversationId
        showPrivateUnread()
    }

    /** Abre una conversacion: conexion propia y efimera (a diferencia del chat familiar, sin polling de respaldo). */
    fun openPrivateChat(conversationId: String) {
        closePrivateChat()
        if (_noFamily.value) return
        chatVisit++
        val chat = OpenPrivateChat(container.sessionStore.familyId ?: return, conversationId, account())
        privateChat = chat
        markConversationRead(conversationId)
        loadRecentPrivateChat(chat)
        privateChatSocket = container.chatRepository.openRealtime(
            family = chat.familyId,
            onMessage = {},
            onConnectionChange = { connected -> onMain { if (privateChat === chat) _privateChatConnected.value = connected } },
            onPresenceUpdate = {},
            conversationId = conversationId,
            onPrivateMessage = { msg -> onMain { if (privateChat === chat) showPrivate(chat, msg) } }
        )
    }

    private fun loadRecentPrivateChat(chat: OpenPrivateChat) {
        _privateChatLoading.value = true
        val asked = chat.history
        val before = _privateMessages.value.toSet()
        viewModelScope.launch {
            val result = runCatching { container.privateChatRepository.loadHistory(chat.familyId, chat.conversationId) }
            if (!isCurrent(chat, asked)) return@launch
            result
                .onSuccess { history ->
                    _privateMessages.update { mergePrivateMessages(history.items, it - before) } // lo que ha llegado entretanto se queda
                    _privateChatHasMoreOlder.value = history.hasMore
                    privateChatOldestCursor = history.nextBefore
                }
                .onFailure { _userMessage.emit("No se pudo cargar la conversacion") }
            if (isCurrent(chat, asked)) _privateChatLoading.value = false
        }
    }

    /** Un mensaje ya confirmado: vale si se está viendo esa conversación, aunque se haya cerrado y vuelto a abrir. */
    private fun showPrivate(chat: OpenPrivateChat, message: PrivateMessageDto) {
        if (chat.sameConversation(privateChat)) _privateMessages.update { mergePrivateMessages(it, listOf(message)) }
    }

    fun closePrivateChat() {
        privateChat = null
        privateChatSocket?.disconnect()
        privateChatSocket = null
        _privateChatConnected.value = false
        _privateChatLoading.value = false
        _privateMessages.value = emptyList()
        _privateChatHasMoreOlder.value = false
        privateChatOldestCursor = null
    }

    fun loadOlderPrivateChat() {
        val chat = privateChat ?: return
        if (_privateChatLoading.value) return
        if (!_privateChatHasMoreOlder.value) return
        val before = privateChatOldestCursor ?: return
        val asked = chat.history
        _privateChatLoading.value = true
        viewModelScope.launch {
            val result = runCatching { container.privateChatRepository.loadHistory(chat.familyId, chat.conversationId, before) }
            if (!isCurrent(chat, asked)) return@launch
            result
                .onSuccess { history ->
                    _privateMessages.update { mergePrivateMessages(it, history.items) }
                    _privateChatHasMoreOlder.value = history.hasMore
                    privateChatOldestCursor = history.nextBefore
                }
                .onFailure { _userMessage.emit("No se pudieron cargar mensajes anteriores") }
            if (isCurrent(chat, asked)) _privateChatLoading.value = false
        }
    }

    /** Lo que se decide en una conversación no se aplica a otra que se haya abierto después. */
    private fun privateChatIn(conversationId: String) = privateChat?.takeIf { it.conversationId == conversationId }

    fun sendPrivateMessage(conversationId: String, body: String, onSent: () -> Unit = {}) {
        val chat = privateChatIn(conversationId) ?: return
        val text = body.trim()
        if (text.isEmpty()) return
        if (!_privateChatConnected.value) {
            viewModelScope.launch { _userMessage.emit("Sin conexión en tiempo real") }
            return
        }
        if (text.length > PRIVATE_CHAT_MAX_BODY_LENGTH) {
            viewModelScope.launch { _userMessage.emit("El mensaje no puede superar $PRIVATE_CHAT_MAX_BODY_LENGTH caracteres") }
            return
        }
        viewModelScope.launch {
            runCatching { container.privateChatRepository.send(chat.familyId, chat.conversationId, text) }
                .onSuccess { msg ->
                    showPrivate(chat, msg)
                    onSent()
                }
                .onFailure { _userMessage.emit("No se pudo enviar el mensaje") }
        }
    }

    fun sendPrivateImage(conversationId: String, context: Context, uri: Uri, caption: String, onSent: () -> Unit = {}) {
        val chat = privateChatIn(conversationId) ?: return
        val text = caption.trim()
        if (!_privateChatConnected.value) {
            viewModelScope.launch { _userMessage.emit("Sin conexión en tiempo real") }
            return
        }
        if (text.length > PRIVATE_CHAT_MAX_BODY_LENGTH) {
            viewModelScope.launch { _userMessage.emit("El mensaje no puede superar $PRIVATE_CHAT_MAX_BODY_LENGTH caracteres") }
            return
        }
        viewModelScope.launch {
            runCatching {
                asOneSession {
                    val image = compressImage(context, uri)
                    container.privateChatRepository.sendImages(chat.familyId, chat.conversationId, text, listOf(image))
                }
            }.onSuccess { msg ->
                showPrivate(chat, msg)
                onSent()
            }.onFailure {
                if (account() == chat.account) _userMessage.emit("No se pudo enviar la imagen")
            }
        }
    }

    fun editPrivateMessage(message: PrivateMessageDto, body: String, onEnd: (saved: Boolean) -> Unit = {}) {
        val chat = privateChat ?: return onEnd(false)
        val text = body.trim()
        if (message.deleted || message.authorUserId != myUserId || text.isEmpty()) return onEnd(false)
        if (text.length > PRIVATE_CHAT_MAX_BODY_LENGTH) {
            viewModelScope.launch { _userMessage.emit("El mensaje no puede superar $PRIVATE_CHAT_MAX_BODY_LENGTH caracteres") }
            return onEnd(false)
        }
        viewModelScope.launch {
            runCatching { container.privateChatRepository.edit(chat.familyId, chat.conversationId, message.id, text) }
                .onSuccess { updated ->
                    showPrivate(chat, updated)
                    onEnd(true) // antes del aviso, que puede tener que esperar sitio
                    _userMessage.emit("Mensaje editado")
                }
                .onFailure {
                    onEnd(false)
                    _userMessage.emit("No se pudo editar el mensaje")
                }
        }
    }

    fun deletePrivateMessage(message: PrivateMessageDto) {
        val chat = privateChat ?: return
        if (message.authorUserId != myUserId || message.deleted) return
        viewModelScope.launch {
            runCatching { container.privateChatRepository.delete(chat.familyId, chat.conversationId, message.id) }
                .onSuccess { updated ->
                    showPrivate(chat, updated)
                    _userMessage.emit("Mensaje eliminado")
                }
                .onFailure { _userMessage.emit("No se pudo eliminar el mensaje") }
        }
    }

    fun clearPrivateChat(conversationId: String) {
        val chat = privateChatIn(conversationId) ?: return
        viewModelScope.launch {
            runCatching { container.privateChatRepository.clear(chat.familyId, chat.conversationId) }
                .onSuccess {
                    val current = privateChat?.takeIf(chat::sameConversation) ?: return@onSuccess
                    _privateMessages.value = emptyList()
                    _privateChatHasMoreOlder.value = false
                    privateChatOldestCursor = null
                    current.history = Any()
                    loadRecentPrivateChat(current) // puede haber mensajes posteriores al vaciado
                    _userMessage.emit("Conversación borrada para ti")
                }
                .onFailure { _userMessage.emit("No se pudo borrar la conversacion") }
        }
    }

    fun exportPrivateChat(onExported: (String) -> Unit) {
        val chat = privateChat ?: return
        viewModelScope.launch {
            runCatching { container.privateChatRepository.export(chat.familyId, chat.conversationId) }
                .onSuccess { export -> if (privateChat === chat) onExported(buildPrivateChatExportText(export)) }
                .onFailure { _userMessage.emit("No se pudo exportar la conversacion") }
        }
    }

    /** Mismo criterio que mergeChat, para mensajes de una conversacion privada. */
    private fun mergePrivateMessages(
        existing: List<PrivateMessageDto>,
        incoming: List<PrivateMessageDto>
    ): List<PrivateMessageDto> {
        val byId = LinkedHashMap<String, PrivateMessageDto>(existing.size + incoming.size)
        existing.forEach { byId[it.id] = it }
        incoming.forEach { if (it.syncVersion >= (byId[it.id]?.syncVersion ?: it.syncVersion)) byId[it.id] = it }
        return byId.values.sortedBy { it.createdAt }
    }

    private fun buildPrivateChatExportText(export: org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateMessageExportDto): String {
        val builder = StringBuilder("Conversacion privada - export\n\n")
        export.messages.forEach { message ->
            val attachments = message.attachments.orEmpty()
            val body = message.body ?: if (attachments.isEmpty()) "(mensaje eliminado)" else ""
            builder.append("[").append(message.createdAt).append("] ")
                .append(message.authorDisplayName).append(": ").append(body)
            if (attachments.isNotEmpty()) {
                if (body.isNotBlank()) builder.append(' ')
                builder.append('[').append(attachments.size)
                    .append(if (attachments.size == 1) " imagen]" else " imagenes]")
            }
            builder.append('\n')
        }
        return builder.toString()
    }

    /** Abre el chat: carga la pagina reciente, conecta en tiempo real y arranca el polling de respaldo. */
    fun openChat() {
        if (_noFamily.value) return
        val chat = OpenFamilyChat(container.sessionStore.familyId ?: return, account())
        familyChat = chat
        chatVisit++
        _chatUnread.value = 0
        loadRecentChat(chat)
        chatSocket = container.chatRepository.openRealtime(
            family = chat.familyId,
            onMessage = { msg -> onMain { if (familyChat === chat) showInChat(chat, msg) } },
            onConnectionChange = { connected -> onMain { if (familyChat === chat) _chatConnected.value = connected } },
            onPresenceUpdate = { online -> onMain { if (familyChat === chat) _onlineUserIds.value = online } }
        )
        startChatPolling(chat)
    }

    private fun loadRecentChat(chat: OpenFamilyChat) {
        _chatLoading.value = true
        val asked = chat.history
        val before = _chatMessages.value.toSet()
        viewModelScope.launch {
            val result = runCatching { container.chatRepository.loadHistory(chat.familyId) }
            if (!isCurrent(chat, asked)) return@launch
            result
                .onSuccess { history ->
                    _chatMessages.update { mergeChat(history.items, it - before) } // lo que ha llegado entretanto se queda
                    _chatHasMoreOlder.value = history.hasMore
                    chatOldestCursor = history.nextBefore
                }
                .onFailure { _userMessage.emit("No se pudo cargar el chat") }
            if (isCurrent(chat, asked)) _chatLoading.value = false
        }
    }

    /** Un mensaje ya confirmado: vale si se está viendo el chat de esa familia, aunque se haya cerrado y vuelto a abrir. */
    private fun showInChat(chat: OpenFamilyChat, message: ChatMessageDto) {
        if (chat.sameChat(familyChat)) _chatMessages.update { mergeChat(it, listOf(message)) }
    }

    fun closeChat() {
        familyChat = null
        chatSocket?.disconnect()
        chatSocket = null
        chatPollingJob?.cancel()
        chatPollingJob = null
        _chatConnected.value = false
        _chatLoading.value = false
        // Como en el privado: guardados, volverían a verse al reabrir si entretanto se ha vaciado el chat
        _chatMessages.value = emptyList()
        _chatHasMoreOlder.value = false
        chatOldestCursor = null
    }

    fun sendChat(body: String, onSent: () -> Unit = {}) {
        val chat = familyChat ?: return
        val text = body.trim()
        if (text.isEmpty()) return
        if (!_chatConnected.value) {
            viewModelScope.launch { _userMessage.emit("Sin conexión en tiempo real") }
            return
        }
        if (text.length > CHAT_MAX_BODY_LENGTH) {
            viewModelScope.launch { _userMessage.emit("El mensaje no puede superar $CHAT_MAX_BODY_LENGTH caracteres") }
            return
        }
        viewModelScope.launch {
            runCatching { container.chatRepository.send(chat.familyId, text) }
                .onSuccess { msg ->
                    showInChat(chat, msg)
                    onSent()
                }
                .onFailure { _userMessage.emit("No se pudo enviar el mensaje") }
        }
    }

    fun sendChatImage(context: Context, uri: Uri, caption: String, onSent: () -> Unit = {}) {
        val chat = familyChat ?: return
        val text = caption.trim()
        if (!_chatConnected.value) {
            viewModelScope.launch { _userMessage.emit("Sin conexión en tiempo real") }
            return
        }
        if (text.length > CHAT_MAX_BODY_LENGTH) {
            viewModelScope.launch { _userMessage.emit("El mensaje no puede superar $CHAT_MAX_BODY_LENGTH caracteres") }
            return
        }
        viewModelScope.launch {
            runCatching {
                asOneSession {
                    val image = compressImage(context, uri)
                    container.chatRepository.sendImages(chat.familyId, text, listOf(image))
                }
            }.onSuccess { msg ->
                showInChat(chat, msg)
                onSent()
            }.onFailure {
                if (account() == chat.account) _userMessage.emit("No se pudo enviar la imagen")
            }
        }
    }

    fun editChatMessage(message: ChatMessageDto, body: String, onEnd: (saved: Boolean) -> Unit = {}) {
        val chat = familyChat ?: return onEnd(false)
        val text = body.trim()
        if (message.deleted || message.authorUserId != myUserId || text.isEmpty()) return onEnd(false)
        if (text.length > CHAT_MAX_BODY_LENGTH) {
            viewModelScope.launch { _userMessage.emit("El mensaje no puede superar $CHAT_MAX_BODY_LENGTH caracteres") }
            return onEnd(false)
        }
        viewModelScope.launch {
            runCatching { container.chatRepository.edit(chat.familyId, message.id, text) }
                .onSuccess { updated ->
                    showInChat(chat, updated)
                    onEnd(true) // antes del aviso, que puede tener que esperar sitio
                    _userMessage.emit("Mensaje editado")
                }
                .onFailure {
                    onEnd(false)
                    _userMessage.emit("No se pudo editar el mensaje")
                }
        }
    }

    fun deleteChatMessage(message: ChatMessageDto) {
        val chat = familyChat ?: return
        if (message.deleted || message.authorUserId != myUserId) return
        viewModelScope.launch {
            runCatching { container.chatRepository.delete(chat.familyId, message.id) }
                .onSuccess { updated ->
                    showInChat(chat, updated)
                    _userMessage.emit("Mensaje eliminado")
                }
                .onFailure { _userMessage.emit("No se pudo eliminar el mensaje") }
        }
    }

    fun loadOlderChat() {
        val chat = familyChat ?: return
        if (!_chatHasMoreOlder.value) return
        val cursor = chatOldestCursor ?: return
        val asked = chat.history
        viewModelScope.launch {
            runCatching { container.chatRepository.loadHistory(chat.familyId, before = cursor) }
                .onSuccess { history ->
                    if (!isCurrent(chat, asked)) return@onSuccess
                    _chatMessages.update { mergeChat(it, history.items) }
                    _chatHasMoreOlder.value = history.hasMore
                    chatOldestCursor = history.nextBefore
                }
        }
    }

    fun clearChat() {
        val chat = familyChat ?: return
        viewModelScope.launch {
            runCatching { container.chatRepository.clear(chat.familyId) }
                .onSuccess {
                    val current = familyChat?.takeIf(chat::sameChat) ?: return@onSuccess
                    _chatMessages.value = emptyList()
                    _chatHasMoreOlder.value = false
                    chatOldestCursor = null
                    current.history = Any()
                    loadRecentChat(current) // puede haber mensajes posteriores al vaciado
                    _userMessage.emit("Chat borrado para ti")
                }
                .onFailure { _userMessage.emit("No se pudo borrar el chat") }
        }
    }

    fun exportChat(onReady: (String) -> Unit) {
        val chat = familyChat ?: return
        viewModelScope.launch {
            runCatching { container.chatRepository.export(chat.familyId) }
                .onSuccess { export ->
                    if (familyChat !== chat) return@onSuccess
                    val text = buildString {
                        append("💬 Chat familiar\n\n")
                        export.messages.forEach { m ->
                            append(m.createdAt).append(" — ")
                            append(m.authorDisplayName).append(": ")
                            val attachments = m.attachments.orEmpty()
                            append(m.body ?: if (attachments.isEmpty()) "(mensaje eliminado)" else "")
                            if (attachments.isNotEmpty()) {
                                if (!m.body.isNullOrBlank()) append(" ")
                                append("[${attachments.size} imagen")
                                if (attachments.size != 1) append("es")
                                append("]")
                            }
                            append("\n")
                        }
                    }
                    onReady(text.trim())
                }
                .onFailure { _userMessage.emit("No se pudo exportar el chat") }
        }
    }

    /**
     * Descarga el original del adjunto con el cliente autenticado (SEC-3) y lo
     * guarda en la galeria. En API 29+ usa MediaStore sin permiso; en versiones
     * anteriores el llamador debe garantizar WRITE_EXTERNAL_STORAGE.
     */
    fun saveChatImageToGallery(context: Context, url: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val request = Request.Builder().url(url).get().build()
                    container.httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("HTTP ${response.code}")
                        val bytes = response.body.bytes()
                        writeImageToGallery(context, bytes, response.header("Content-Type"))
                    }
                }
            }
                .onSuccess { _userMessage.emit("Imagen guardada en la galeria") }
                .onFailure { _userMessage.emit("No se pudo guardar la imagen") }
        }
    }

    private fun writeImageToGallery(context: Context, bytes: ByteArray, contentType: String?) {
        val extension = when (contentType?.substringBefore(';')?.trim()?.lowercase()) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val mime = when (extension) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "recetas-chat-${System.currentTimeMillis()}.$extension")
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/RecetasFamiliares"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("No se pudo crear el registro en la galeria")
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: error("No se pudo abrir el destino")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                if (resolver.update(uri, values, null, null) == 0) {
                    error("No se pudo finalizar el guardado en la galeria")
                }
            }
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    private fun startChatPolling(chat: OpenFamilyChat) {
        chatPollingJob?.cancel()
        chatPollingJob = viewModelScope.launch {
            while (isActive) {
                delay(CHAT_POLL_MS)
                if (!_chatConnected.value) {
                    val asked = chat.history
                    runCatching { container.chatRepository.loadHistory(chat.familyId) }
                        .onSuccess { history -> if (isCurrent(chat, asked)) _chatMessages.update { mergeChat(it, history.items) } }
                }
            }
        }
    }

    /** Une mensajes evitando duplicados por id, sin volver a una versión anterior, y mantiene orden cronologico ascendente. */
    private fun mergeChat(
        existing: List<ChatMessageDto>,
        incoming: List<ChatMessageDto>
    ): List<ChatMessageDto> {
        val byId = LinkedHashMap<String, ChatMessageDto>(existing.size + incoming.size)
        existing.forEach { byId[it.id] = it }
        incoming.forEach { if (it.syncVersion >= (byId[it.id]?.syncVersion ?: it.syncVersion)) byId[it.id] = it }
        return byId.values.sortedBy { it.createdAt }
    }

    override fun onCleared() {
        closeChat()
        closePrivateChat()
        stopChatBadge()
        super.onCleared()
    }

    /** Preparar una foto tarda: si la sesión termina entretanto, no se sube con la de otra persona. */
    private suspend fun <T> asOneSession(block: suspend () -> T): T =
        container.sessionStore.asOneSession { withContext(Dispatchers.IO) { block() } }

    private fun compressImage(context: Context, uri: Uri): Pair<ByteArray, String> {
        val maxDim = 1080
        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(
                ImageDecoder.createSource(context.contentResolver, uri)
            ) { decoder, info, _ ->
                // Downsample durante la decodificacion: no cargar el bitmap a
                // resolucion completa en memoria (evita OOM con fotos grandes).
                val sample = sampleSizeFor(info.size.width, info.size.height, maxDim)
                if (sample > 1) decoder.setTargetSampleSize(sample)
            }
        } else {
            @Suppress("DEPRECATION")
            android.provider.MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val ratio = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap, (bitmap.width * ratio).toInt(), (bitmap.height * ratio).toInt(), true
            )
        } else bitmap
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos)
        if (scaled !== bitmap) scaled.recycle()
        return Pair(baos.toByteArray(), "image/jpeg")
    }

    private fun sampleSizeFor(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var w = width
        var h = height
        // Duplica el factor mientras reducir a la mitad siga por encima del
        // objetivo: deja el bitmap decodificado cerca de maxDim, no a resolucion full.
        while (w / 2 >= maxDim && h / 2 >= maxDim) {
            w /= 2
            h /= 2
            sample *= 2
        }
        return sample
    }

    // ── Aviso de version nueva ────────────────────────────────────────────

    /**
     * Consulta la version recomendada al arrancar. Falla en silencio: enterarse
     * de una actualizacion es opcional, molestar por un fallo de red no.
     */
    fun checkForUpdate(currentVersion: String) {
        viewModelScope.launch {
            val release = container.updateRepository.latestAndroidRelease()
            if (AppUpdate.shouldNotify(release, currentVersion)) {
                _updateAvailable.value = release
            }
        }
    }

    /**
     * Comprobacion pedida a mano desde Perfil. A diferencia de la automatica,
     * siempre responde algo: si no hay nada nuevo lo dice, y si falla la red lo
     * dice tambien. Callar aqui pareceria que el boton no hace nada.
     */
    fun checkForUpdateManually(currentVersion: String) {
        viewModelScope.launch {
            val release = container.updateRepository.latestAndroidRelease()
            when {
                AppUpdate.shouldNotify(release, currentVersion) -> {
                    _updateAvailable.value = release
                }
                release == null -> _userMessage.emit(
                    "No se pudo comprobar si hay actualizaciones. Revisa tu conexión."
                )
                else -> _userMessage.emit("Ya tienes la última versión ($currentVersion).")
            }
        }
    }

    /** Descartado por el usuario: no se vuelve a mostrar hasta el proximo arranque. */
    fun dismissUpdate() {
        _updateAvailable.value = null
    }
}

class RecetasViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = RecetasViewModel(container) as T
}
