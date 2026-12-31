package org.gipsybuho.recetasfamiliares.data.repository

import android.content.Context
import androidx.room.Room
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.ServerUrlStore
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.AuthFamilyDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.AuthResponseDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.AuthUserDto
import org.gipsybuho.recetasfamiliares.data.remote.RequestSession
import org.gipsybuho.recetasfamiliares.data.remote.SessionCallFactory
import okhttp3.OkHttpClient
import okhttp3.Request
import org.gipsybuho.recetasfamiliares.data.remote.dto.StockItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPullDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPushRequestDto
import org.gipsybuho.recetasfamiliares.ui.RecetasViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

/**
 * Qué pasa con una subida en vuelo cuando la sesión termina. Room, [SessionStore] y [ServerUrlStore] son los de
 * verdad; solo se sustituye el cifrado de las preferencias, que necesita el almacén de claves de Android.
 */
@RunWith(RobolectricTestRunner::class)
class SessionChangeSyncTest {

    private val api = mockk<RecetasApi>()
    private val pushes = mutableListOf<SyncPushRequestDto>()
    private val sent = CompletableDeferred<Unit>()
    private val answer = CompletableDeferred<Unit>()
    private lateinit var database: RecetasDatabase
    private lateinit var sessionStore: SessionStore
    private lateinit var serverUrlStore: ServerUrlStore
    private lateinit var auth: AuthRepository
    private lateinit var sync: SyncRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        mockkConstructor(MasterKey.Builder::class)
        every { anyConstructed<MasterKey.Builder>().setKeyScheme(any()) } answers { self as MasterKey.Builder }
        every { anyConstructed<MasterKey.Builder>().build() } returns mockk()
        mockkStatic(EncryptedSharedPreferences::class)
        every { EncryptedSharedPreferences.create(any<Context>(), any(), any<MasterKey>(), any(), any()) } returns
            context.getSharedPreferences("sesion-de-prueba", Context.MODE_PRIVATE)
        sessionStore = SessionStore(context)
        serverUrlStore = ServerUrlStore(context).apply { baseUrl = HOME }
        database = Room.inMemoryDatabaseBuilder(context, RecetasDatabase::class.java).build()
        auth = AuthRepository(api, sessionStore) { wipe() }
        sync = SyncRepository(api, database, sessionStore, RoomTransactor(database))
        coEvery { api.families() } returns emptyList()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns pull(T2)
        // El servidor acepta la primera subida enseguida, pero su respuesta tarda
        coEvery { api.pushSync(FAMILY_ID, capture(pushes)) } coAnswers {
            val request = pushes.last()
            val version = pushes.size + 1L
            sent.complete(Unit)
            answer.await()
            pull(T2, request.stockItems.orEmpty().map {
                StockItemDto(it.id, FAMILY_ID, it.name ?: "Leche", it.quantity, null, null, null, null, T0, T2, version, it.deleted)
            })
        }
    }

    @After
    fun tearDown() {
        database.close()
        unmockkAll()
    }

    /** Al caducar la sesión, Room sigue intacta: el ACK dice sobre qué versión va lo que se editó después. */
    @Test
    fun `si la sesion caduca y vuelve la misma persona no se pierde lo editado durante la subida`() = runTest {
        val upload = givenAnUploadInFlightAndALaterEdit()

        sessionStore.clear()
        logIn("user-1")
        answer.complete(Unit)
        upload.join()
        sync.pushThenPull()

        assertTheLaterEditWasUploaded()
    }

    @Test
    fun `si la respuesta llega con la sesion caducada tampoco se pierde`() = runTest {
        val upload = givenAnUploadInFlightAndALaterEdit()

        sessionStore.clear()
        answer.complete(Unit)
        upload.join()
        logIn("user-1")
        sync.pushThenPull()

        assertTheLaterEditWasUploaded()
    }

    @Test
    fun `si cierra la sesion y vuelve la misma persona no se borra nada`() = runTest {
        val upload = givenAnUploadInFlightAndALaterEdit()

        logOut()
        logIn("user-1")
        answer.complete(Unit)
        upload.join()
        sync.pushThenPull()

        assertEquals("solo la edición; ningún borrado", listOf(false), pushes.map { it.stockItems.orEmpty().single().deleted })
        assertEquals(emptyList<StockItemEntity>(), stock())
    }

    /** Una dirección mal escrita en la pantalla de acceso: los datos siguen siendo del servidor de siempre. */
    @Test
    fun `si caduca la sesion y se elige otro servidor sin entrar no se pierde lo editado durante la subida`() = runTest {
        val upload = givenAnUploadInFlightAndALaterEdit()

        sessionStore.clear()
        chooseServer(OTHER)
        sessionStore.clear() // otra petición que recibe su 401 más tarde
        coEvery { api.login(any()) } throws IOException("no responde")
        assertTrue(runCatching { logInHere() }.isFailure)
        chooseServer(HOME)
        logIn("user-1")
        answer.complete(Unit)
        upload.join()
        sync.pushThenPull()

        assertTheLaterEditWasUploaded()
    }

    @Test
    fun `si la respuesta llega con otro servidor elegido tampoco se pierde`() = runTest {
        val upload = givenAnUploadInFlightAndALaterEdit()

        sessionStore.clear()
        chooseServer(OTHER)
        answer.complete(Unit)
        upload.join()
        chooseServer(HOME)
        logIn("user-1")
        sync.pushThenPull()

        assertTheLaterEditWasUploaded()
    }

    /** Una copia del servidor tiene las mismas cuentas: la persona coincide, los datos no. */
    @Test
    fun `al entrar en otro servidor no quedan datos ni respuestas del anterior`() = runTest {
        val upload = givenAnUploadInFlightAndALaterEdit()

        sessionStore.clear()
        chooseServer(OTHER)
        logIn("user-1")
        answer.complete(Unit)
        upload.join()
        sync.pushThenPull()

        assertEquals(emptyList<StockItemEntity>(), stock())
        assertEquals("solo la subida al servidor anterior", 1, pushes.size)
    }

    /** La versión anterior no guardaba de qué servidor eran los datos. */
    @Test
    fun `al entrar en otro servidor tampoco quedan datos de una sesion anterior a la actualizacion`() = runTest {
        logIn("user-1")
        sessionStore.cacheServer = null
        database.stockDao().upsertAll(listOf(milk(quantity = 5.0, updatedAt = T1)))

        sessionStore.clear()
        chooseServer(OTHER)
        logIn("user-1")

        assertEquals(emptyList<StockItemEntity>(), stock())
    }

    /** Dispositivo compartido: lo de la persona anterior no vuelve a Room. */
    @Test
    fun `si la sesion caduca y entra otra persona no recibe la respuesta de la anterior`() = runTest {
        val upload = givenAnUploadInFlightAndALaterEdit()

        sessionStore.clear()
        logIn("user-2")
        answer.complete(Unit)
        upload.join()

        assertEquals(emptyList<StockItemEntity>(), stock())
        assertEquals(false, sync.hasPending())
    }

    /** Con el cursor avanzado y Room vacía, lo anterior no volvería a bajar. */
    /** Entre comprobar la sesión y preparar la petición puede entrar otra persona: no puede salir con su cuenta. */
    @Test
    fun `lo que pide una sincronizacion va con la sesion con la que empezo`() = runTest {
        val calls = SessionCallFactory(OkHttpClient(), sessionStore)
        var prepared: RequestSession? = null
        coEvery { api.pullSync(any(), any(), any()) } coAnswers {
            sessionStore.clear()
            sessionStore.open(HOME, "otro", "otro", "user-2", null, null)
            prepared = calls.newCall(Request.Builder().url(HOME).build()).request().tag(RequestSession::class.java)
            throw IOException()
        }

        for (work in listOf<suspend () -> Unit>({ sync.pullOnce() }, { sync.pushThenPull() })) {
            sessionStore.clear()
            logIn("user-1")
            val session = sessionStore.session
            prepared = null

            runCatching { work() }

            assertSame(session, prepared?.session)
        }
    }

    @Test
    fun `tras cerrar la sesion una descarga anterior no deja su cursor`() = runTest {
        logIn("user-1")
        val before = sessionStore.cacheGeneration

        sessionStore.clear()
        sessionStore.setLastSyncTime(FAMILY_ID, T1, before)
        assertEquals("sin sesión no se escribe", null, sessionStore.lastSyncTimeFor(FAMILY_ID))
        logOut()
        logIn("user-1")
        sessionStore.setLastSyncTime(FAMILY_ID, T1, before)

        assertEquals(null, sessionStore.lastSyncTimeFor(FAMILY_ID))
        sessionStore.setLastSyncTime(FAMILY_ID, T2, sessionStore.cacheGeneration)
        assertEquals(T2, sessionStore.lastSyncTimeFor(FAMILY_ID))
    }

    private suspend fun TestScope.givenAnUploadInFlightAndALaterEdit(): Job {
        logIn("user-1")
        database.stockDao().upsertAll(listOf(milk(quantity = 5.0, updatedAt = T1)))
        val upload = launch { sync.pushThenPull() }
        sent.await()
        database.stockDao().upsertAll(listOf(milk(quantity = 7.0, updatedAt = T2)))
        return upload
    }

    private suspend fun assertTheLaterEditWasUploaded() {
        assertEquals(listOf(1L to 5.0, 2L to 7.0), pushes.map { push -> push.stockItems.orEmpty().single().let { it.baseSyncVersion to it.quantity } })
        assertEquals(7.0 to 3L, stock().single().let { it.quantity to it.syncVersion })
        assertEquals(false, sync.hasPending())
    }

    private suspend fun logIn(userId: String) {
        coEvery { api.login(any()) } returns AuthResponseDto(
            accessToken = "a", refreshToken = "r",
            user = AuthUserDto(id = userId, email = "u@example.com", displayName = "U"),
            family = AuthFamilyDto(id = FAMILY_ID, name = "Familia")
        )
        logInHere()
    }

    private suspend fun logInHere() = auth.login("u@example.com", "x", serverUrlStore.baseUrl)

    /** Lo que hace la pantalla de acceso, sin sesión, al pulsar «Entrar» o «¿Has olvidado tu contraseña?». */
    private fun chooseServer(url: String) {
        val container = mockk<AppContainer>(relaxed = true)
        every { container.sessionStore } returns sessionStore
        every { container.serverUrlStore } returns serverUrlStore
        every { container.authRepository } returns auth
        every { container.database } returns database
        assertTrue(RecetasViewModel(container).saveServerBaseUrl(url) { error(it) })
    }

    /** Lo mismo que hace la pantalla al cerrar la sesión; que lo haga lo comprueba RecetasViewModelTest. */
    private suspend fun logOut() {
        auth.logout()
        sessionStore.invalidateCache()
        wipe()
    }

    private suspend fun wipe() = withContext(Dispatchers.IO) { database.clearAllTables() }

    private suspend fun stock() = database.stockDao().observeStock(FAMILY_ID).first()

    private fun milk(quantity: Double, updatedAt: String) =
        StockItemEntity("s-1", FAMILY_ID, "Leche", quantity, null, null, null, null, T0, updatedAt, -1L, false)

    private fun pull(serverTime: String, stockItems: List<StockItemDto> = emptyList()) = SyncPullDto(
        serverTime = serverTime, recipes = emptyList(), ingredients = emptyList(), steps = emptyList(),
        stockItems = stockItems, menuItems = null, shoppingLists = null, shoppingListItems = null,
        favoriteRecipes = null, familyNotes = null, recipePhotos = null, hasMore = false, nextSince = null
    )

    private companion object {
        const val FAMILY_ID = "fam-1"
        const val HOME = "https://casa.example.test/"
        const val OTHER = "https://otro.example.test/"
        const val T0 = "2026-12-22T10:00:00Z"
        const val T1 = "2026-12-22T10:01:00Z"
        const val T2 = "2026-12-22T10:02:00Z"
    }
}
