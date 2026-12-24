package org.gipsybuho.recetasfamiliares.data.repository

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.spyk
import io.mockk.unmockkAll
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.ServerUrlStore
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipePhotoEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.local.wipe
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.AuthFamilyDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.AuthResponseDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.AuthUserDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.MenuItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PageDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipePhotoDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RefreshRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.StockItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPullDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPushRequestDto
import org.gipsybuho.recetasfamiliares.ui.RecetasViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import okhttp3.OkHttpClient
import okhttp3.Request
import org.gipsybuho.recetasfamiliares.data.remote.RequestSession
import org.gipsybuho.recetasfamiliares.data.remote.SessionCallFactory
import org.junit.Assert.assertSame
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
    private var wipe: suspend () -> Unit = { withContext(Dispatchers.IO) { database.wipe() } }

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
        auth = AuthRepository(api, sessionStore, database.pendingSyncDao()::hasAny) { wipe() }
        sync = SyncRepository(api, database, sessionStore, RoomTransactor(database))
        coEvery { api.families() } returns emptyList()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns pull(T2)
        // El servidor acepta la primera subida enseguida, pero su respuesta tarda
        coEvery { api.pushSync(FAMILY_ID, capture(pushes)) } coAnswers {
            val request = pushes.last()
            val version = pushes.size + 1L
            sent.complete(Unit)
            withContext(Dispatchers.IO) { withTimeout(10_000) { answer.await() } } // si la prueba falla antes de contestar, que no se quede esperando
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

    /** Room sigue como estaba: lo que responda a la subida anterior todavía vale. */
    @Test
    fun `si no se puede vaciar al entrar otra persona no se pierde lo editado durante la subida`() = runTest {
        val upload = givenAnUploadInFlightAndALaterEdit()
        val realWipe = wipe

        sessionStore.clear()
        wipe = { throw IOException("disco lleno") }
        assertTrue(runCatching { logIn("user-2") }.isFailure)
        assertEquals(null, sessionStore.session)
        wipe = realWipe
        answer.complete(Unit)
        upload.join()
        logIn("user-1")
        sync.pushThenPull()

        assertTheLaterEditWasUploaded()
    }

    @Test
    fun `si la respuesta llega tras un vaciado fallido y volver a entrar tampoco se pierde`() = runTest {
        val upload = givenAnUploadInFlightAndALaterEdit()
        val realWipe = wipe

        sessionStore.clear()
        wipe = { throw IOException("disco lleno") }
        assertTrue(runCatching { logIn("user-2") }.isFailure)
        wipe = realWipe
        logIn("user-1")
        answer.complete(Unit)
        upload.join()
        sync.pushThenPull()

        assertTheLaterEditWasUploaded()
    }

    /** Con Room vacía y sin anotarlo, la respuesta tomaría por borrado lo que falta y lo borraría en el servidor. */
    @Test
    fun `si se descarta el acceso mientras se vacia queda anotado que se vacio`() = runTest {
        val upload = givenAnUploadInFlightAndALaterEdit()
        val realWipe = wipe
        lateinit var access: Job

        sessionStore.clear()
        wipe = { realWipe(); access.cancel() }
        access = launch { logIn("user-2") }
        access.join()
        val opened = sessionStore.session
        wipe = realWipe
        answer.complete(Unit)
        upload.join() // antes de comprobar nada: con la subida a medias la prueba no acabaría
        assertEquals("no se llega a abrir", null, opened)
        assertEquals(emptyList<StockItemEntity>(), stock())
        logIn("user-1")
        sync.pushThenPull()

        assertEquals("solo la edición; ningún borrado", listOf(false), pushes.map { it.stockItems.orEmpty().single().deleted })
    }

    /** Quien los hizo puede volver a entrar y subirlos: no se descartan sin preguntar. */
    @Test
    fun `si quedan cambios sin subir de otra persona no se entra sin confirmarlo`() = runTest {
        logIn("user-1")
        database.stockDao().upsertAll(listOf(milk(quantity = 7.0, updatedAt = T2)))
        sessionStore.clear()
        val revoked = CompletableDeferred<String>()
        coEvery { api.logout(any()) } answers { revoked.complete(firstArg<RefreshRequestDto>().refreshToken) }

        val refused = runCatching { logIn("user-2", discardUnsent = false) }

        assertTrue("${refused.exceptionOrNull()}", refused.exceptionOrNull() is UnsentChangesException)
        assertEquals(null, sessionStore.session)
        assertEquals("la sesión que ha dado el servidor no se queda abierta", "r", withContext(Dispatchers.IO) { withTimeout(10_000) { revoked.await() } })
        assertEquals(7.0, stock().single().quantity)
        logIn("user-1", discardUnsent = false)
        assertEquals("quien los hizo los conserva", 7.0, stock().single().quantity)

        sessionStore.clear()
        logIn("user-2", discardUnsent = true)

        assertEquals(emptyList<StockItemEntity>(), stock())
        assertEquals("user-2", sessionStore.userId)
    }

    @Test
    fun `sin nada por subir otra persona entra sin que se le pregunte`() = runTest {
        logIn("user-1")
        database.stockDao().upsertAll(listOf(milk(quantity = 7.0, updatedAt = T2).copy(syncVersion = 3L)))
        sessionStore.clear()

        logIn("user-2", discardUnsent = false)

        assertEquals("user-2", sessionStore.userId)
        assertEquals(emptyList<StockItemEntity>(), stock())
    }

    /** Al cerrar la sesión ya se avisa de que se pierden: si el vaciado falló entonces, se completa sin preguntar. */
    @Test
    fun `lo que ya se acepto perder al salir no se vuelve a preguntar`() = runTest {
        logIn("user-1")
        database.stockDao().upsertAll(listOf(milk(quantity = 7.0, updatedAt = T2)))
        sessionStore.clear()
        sessionStore.pendingWipe = true

        logIn("user-2", discardUnsent = false)

        assertEquals("user-2", sessionStore.userId)
        assertEquals(emptyList<StockItemEntity>(), stock())
    }

    /** Lo mismo que cuenta la sincronización, pero en todas las familias. */
    @Test
    fun `se detecta cualquier cambio sin subir`() = runTest {
        val pending = database.pendingSyncDao()
        val recipe = RecipeEntity("r-1", FAMILY_ID, "Sopa", null, null, null, null, null, T0, T0, 1L, false)
        assertEquals(false, pending.hasAny())
        database.recipeDao().upsertAll(listOf(recipe))
        assertEquals(false, pending.hasAny())
        val tables = listOf(
            "recipes", "stock_items", "favorite_recipes", "family_notes", "shopping_lists", "shopping_list_items", "recipe_ingredients", "recipe_steps"
        )
        for (table in tables) {
            for ((version, expected) in listOf(0L to true, -3L to true, 4L to false)) {
                insertRow(table, version)
                assertEquals("$table $version", expected, pending.hasAny())
                withContext(Dispatchers.IO) { database.openHelper.writableDatabase.execSQL("DELETE FROM $table WHERE id = 'nueva'") }
            }
        }
    }

    /** La respuesta espera a que acabe el vaciado; si no, vería Room vacía y todavía sin anotar. */
    @Test
    fun `la respuesta que llega durante el vaciado no toma por borrado lo que ya no esta`() = runTest {
        val upload = givenAnUploadInFlightAndALaterEdit()
        val realWipe = wipe

        sessionStore.clear()
        wipe = { realWipe(); answer.complete(Unit); withContext(Dispatchers.IO) { Thread.sleep(300) } }
        logIn("user-2")
        upload.join()

        assertEquals(emptyList<StockItemEntity>(), stock())
        assertEquals(false, sync.hasPending())
    }

    /** clearAllTables compacta el archivo después de borrar: si eso falla, Room ya está vacía. */
    @Test
    fun `un vaciado que falla con todo ya borrado cuenta como hecho`() = runTest {
        logIn("user-1")
        database.stockDao().upsertAll(listOf(milk(quantity = 5.0, updatedAt = T1)))
        val failing = spyk(database)
        every { failing.clearAllTables() } answers { throw SQLiteException("disco lleno") }

        assertTrue("sin borrar, se avisa", withContext(Dispatchers.IO) { runCatching { failing.wipe() } }.exceptionOrNull() is SQLiteException)
        withContext(Dispatchers.IO) { database.wipe() }
        assertEquals(emptyList<StockItemEntity>(), stock())
        withContext(Dispatchers.IO) { failing.wipe() }
    }

    /** Lo descargado para una persona no aparece en Room cuando ya ha salido, ni cuando ha entrado otra. */
    @Test
    fun `una descarga que llega tras cerrar la sesion no guarda nada`() = runTest {
        val transactor = RoomTransactor(database)
        val recipes = RecipeRepository(api, database, sessionStore, transactor)
        val stock = StockRepository(api, database, sessionStore, transactor)
        val menu = MenuItemRepository(api, database, sessionStore, transactor)
        val photos = RecipePhotoRepository(api, database, sessionStore, transactor)
        val recipeDto = RecipeDto("r-1", FAMILY_ID, "Sopa nueva", null, null, null, null, null, T0, T1, 2L, false)
        val stockDto = StockItemDto("s-9", FAMILY_ID, "Sal", 1.0, null, null, null, null, T0, T0, 1L, false)
        val menuDto = MenuItemDto("m-1", FAMILY_ID, "r-1", "Sopa", "2026-12-24", "DINNER", null, T0, T0, 1L, false)
        val photoDto = RecipePhotoDto("p-1", "r-1", 0, "/p-1.jpg", null, null, null, null, T0, T0, 1L, false)
        var meanwhile: suspend () -> Unit = {}
        coEvery { api.recipes(any(), any(), any()) } coAnswers { meanwhile(); PageDto(listOf(recipeDto), 0, 30, 1L, 1) }
        coEvery { api.stockItems(any(), any(), any()) } coAnswers { meanwhile(); PageDto(listOf(stockDto), 0, 30, 1L, 1) }
        coEvery { api.assignMenuItem(any(), any()) } coAnswers { meanwhile(); menuDto }
        coEvery { api.removeMenuItem(any(), any()) } coAnswers { meanwhile() }
        coEvery { api.photos(any(), any()) } coAnswers { meanwhile(); listOf(photoDto) }
        coEvery { api.uploadPhoto(any(), any(), any(), any()) } coAnswers { meanwhile(); photoDto }
        coEvery { api.deletePhoto(any(), any(), any()) } coAnswers { meanwhile() }
        val recipe = RecipeEntity("r-1", FAMILY_ID, "Sopa", null, null, null, null, null, T0, T0, 1L, false)
        val planned = MenuItemEntity("m-1", FAMILY_ID, "r-1", "Sopa", "2026-12-24", "DINNER", null, T0, T0, 1L, false)
        val photo = RecipePhotoEntity("p-1", "r-1", 0, "/p-1.jpg", null, null, null, null, T0, T0, 1L, false)
        val downloads = listOf<Pair<String, suspend () -> Unit>>(
            "recetas" to { recipes.refresh() }, "página de recetas" to { recipes.loadPage(1) }, "despensa" to { stock.refresh() },
            "poner en el menú" to { menu.assign("r-1", "2026-12-24", "DINNER") }, "quitar del menú" to { menu.remove(planned) },
            "fotos" to { photos.loadPhotos("r-1") }, "subir foto" to { photos.upload("r-1", ByteArray(1), "image/jpeg", null) },
            "quitar foto" to { photos.delete(photo) }
        )

        for (next in listOf(null, "user-1", "user-2")) for ((name, download) in downloads) {
            logIn("user-1")
            database.recipeDao().upsertAll(listOf(recipe))
            meanwhile = { logOut(); next?.let { logIn(it) } }

            download()

            assertEquals("$name, después $next", emptyList<String>(), rows())
            logOut()
        }
        meanwhile = {}
        for ((name, download) in downloads) {
            logIn("user-1")
            database.recipeDao().upsertAll(listOf(recipe))
            val before = rows()
            download()
            assertNotEquals("$name se guarda si la sesión sigue", before, rows())
            logOut()
        }
    }

    /** Entre comprobar la sesión y preparar la petición puede entrar otra persona: no puede salir con su cuenta. */
    @Test
    fun `lo que pide una sincronizacion va con la sesion con la que empezo`() = runTest {
        logIn("user-1")
        val session = sessionStore.session
        val calls = SessionCallFactory(OkHttpClient(), sessionStore)
        var prepared: RequestSession? = null
        coEvery { api.pullSync(any(), any(), any()) } coAnswers {
            sessionStore.clear()
            sessionStore.open("https://casa.example.test/", "otro", "otro", "user-2", null, null)
            prepared = calls.newCall(Request.Builder().url("https://casa.example.test/").build()).request().tag(RequestSession::class.java)
            throw IOException()
        }

        runCatching { sync.pullOnce() }

        assertSame(session, prepared?.session)
    }

    @Test
    fun `al salir se avisa al servidor con el token de esa sesion`() = runTest {
        val revoked = CompletableDeferred<String>()
        coEvery { api.logout(any()) } answers { revoked.complete(firstArg<RefreshRequestDto>().refreshToken) }
        logIn("user-1")

        auth.logout()

        assertEquals(null, sessionStore.session)
        assertEquals("r", withContext(Dispatchers.IO) { withTimeout(5_000) { revoked.await() } })
    }

    /** Si la sesión termina mientras se pide el papel en la familia, no queda la familia puesta sin sesión. */
    @Test
    fun `si la sesion termina antes de completar el acceso no se da por hecho`() = runTest {
        coEvery { api.families() } answers { sessionStore.clear(); emptyList() }

        assertTrue(runCatching { logIn("user-1") }.exceptionOrNull() is IOException)

        assertEquals(null to null, sessionStore.familyId to sessionStore.session)
        sessionStore.setActiveFamily(FAMILY_ID, "OWNER")
        assertEquals("sin sesión no hay familia activa", null, sessionStore.familyIdFlow.value)
    }

    @Test
    fun `si se descarta el acceso antes de completarlo no queda la sesion abierta`() = runTest {
        val asked = CompletableDeferred<Unit>()
        coEvery { api.families() } coAnswers { asked.complete(Unit); awaitCancellation() }
        val access = launch { logIn("user-1") }
        asked.await()

        access.cancelAndJoin()

        assertEquals(null to null, sessionStore.accessToken to sessionStore.session)
    }

    @Test
    fun `borrar la cuenta no cierra la sesion de quien entra entretanto`() = runTest {
        logIn("user-1")
        coEvery { api.deleteAccount(any()) } coAnswers { sessionStore.clear(); logIn("user-2") }

        auth.deleteAccount("x")

        assertEquals("user-2", sessionStore.userId)
    }

    /** Con el cursor avanzado y Room vacía, lo anterior no volvería a bajar. */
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

    /** Una fila cualquiera, con lo obligatorio relleno, sin depender de cómo es cada tabla. */
    private suspend fun insertRow(table: String, version: Long) = withContext(Dispatchers.IO) {
        val db = database.openHelper.writableDatabase
        val columns = db.query("PRAGMA table_info(`$table`)").use { rows ->
            generateSequence { if (rows.moveToNext()) Triple(rows.getString(1), rows.getString(2), rows.getInt(3) == 1) else null }.toList()
        }.filter { (name, _, required) -> required || name == "syncVersion" }
        val values: List<Any> = columns.map { (name, type, _) ->
            when {
                name == "id" -> "nueva"
                name == "syncVersion" -> version
                name == "familyId" -> "otra-familia"
                name == "recipeId" -> "r-1"
                type == "TEXT" -> "x"
                else -> 0
            }
        }
        if (table == "shopping_list_items") db.execSQL(
            "INSERT OR REPLACE INTO shopping_lists (id, familyId, name, completed, createdAt, updatedAt, syncVersion, deleted) VALUES ('x', 'otra-familia', 'x', 0, 'x', 'x', 1, 0)"
        )
        db.execSQL(
            "INSERT INTO `$table` (${columns.joinToString { it.first }}) VALUES (${columns.joinToString { "?" }})", values.toTypedArray<Any>()
        )
    }

    private suspend fun logIn(userId: String, discardUnsent: Boolean = true) {
        coEvery { api.login(any()) } returns AuthResponseDto(
            accessToken = "a", refreshToken = "r",
            user = AuthUserDto(id = userId, email = "u@example.com", displayName = "U"),
            family = AuthFamilyDto(id = FAMILY_ID, name = "Familia")
        )
        logInHere(discardUnsent)
    }

    private suspend fun logInHere(discardUnsent: Boolean = true) = auth.login("u@example.com", "x", serverUrlStore.baseUrl, discardUnsent)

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

    private suspend fun rows(): List<String> = withContext(Dispatchers.IO) {
        listOf("recipes", "stock_items", "menu_items", "recipe_photos").flatMap { table ->
            database.query("SELECT id || ' ' || syncVersion || ' ' || deleted FROM $table", null).use { rows ->
                generateSequence { if (rows.moveToNext()) "$table ${rows.getString(0)}" else null }.toList()
            }
        }
    }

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
