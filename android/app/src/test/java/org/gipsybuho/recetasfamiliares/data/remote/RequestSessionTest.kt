package org.gipsybuho.recetasfamiliares.data.remote

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.lifecycle.viewModelScope
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.test.core.app.ApplicationProvider
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.spyk
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.ServerUrlStore
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.remote.dto.AuthFamilyDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.AuthResponseDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.AuthUserDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.LoginRequestDto
import org.gipsybuho.recetasfamiliares.data.repository.AuthRepository
import org.gipsybuho.recetasfamiliares.data.repository.ChatRepository
import org.gipsybuho.recetasfamiliares.data.repository.FamilyMemberRepository
import org.gipsybuho.recetasfamiliares.data.repository.PrivateChatRepository
import org.gipsybuho.recetasfamiliares.data.repository.RecipePhotoRepository
import org.gipsybuho.recetasfamiliares.data.repository.UserRepository
import org.gipsybuho.recetasfamiliares.ui.RecetasViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.io.IOException
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Dispositivo compartido: lo que se pidió con la sesión de una persona no sale, ni se repite, con la de otra. */
@RunWith(RobolectricTestRunner::class)
class RequestSessionTest {

    private lateinit var store: SessionStore
    private lateinit var server: ServerSocket
    private lateinit var client: OkHttpClient
    private lateinit var calls: SessionCallFactory
    private val requests = CopyOnWriteArrayList<String>()
    private val database = mockk<RecetasDatabase>(relaxed = true)
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** Qué responde el servidor a cada petición: la línea y su token. */
    private var answer: (path: String, token: String?) -> Pair<Int, String> = { _, _ -> 200 to "{}" }

    @Before
    fun setUp() {
        mockkConstructor(MasterKey.Builder::class)
        every { anyConstructed<MasterKey.Builder>().setKeyScheme(any()) } answers { self as MasterKey.Builder }
        every { anyConstructed<MasterKey.Builder>().build() } returns mockk()
        mockkStatic(EncryptedSharedPreferences::class)
        every { EncryptedSharedPreferences.create(any<Context>(), any(), any<MasterKey>(), any(), any()) } returns
            context.getSharedPreferences("peticiones", Context.MODE_PRIVATE)
        store = SessionStore(context)
        server = ServerSocket(0)
        thread(isDaemon = true) { serve() }
        client = OkHttpClient.Builder().addInterceptor(AuthInterceptor(store, ::url)).authenticator(TokenRefreshAuthenticator(store, ::url)).build()
        calls = SessionCallFactory(client, store)
    }

    @After
    fun tearDown() {
        server.close()
        unmockkAll()
    }

    @Test
    fun `con la sesion abierta lleva su token`() {
        logIn("ana")

        assertEquals(200, get().code)

        assertEquals(listOf("/datos ana-1"), requests)
    }

    @Test
    fun `lo preparado antes de cerrar la sesion no sale con la de otra persona`() {
        logIn("ana")
        val prepared = calls.newCall(request())
        store.clear()
        logIn("luis")

        assertTrue(runCatching { prepared.execute() }.exceptionOrNull() is IOException)

        assertEquals(emptyList<String>(), requests)
        assertEquals("luis-1", store.accessToken)
    }

    @Test
    fun `lo preparado sin sesion no lleva el token de quien entra despues`() {
        val prepared = calls.newCall(request())
        logIn("luis")

        prepared.execute()

        assertEquals(listOf("/datos null"), requests)
    }

    @Test
    fun `un trabajo empezado por una persona no termina en la cuenta de otra`() = runBlocking {
        logIn("ana")

        store.asOneSession {
            store.clear() // mientras se prepara la foto
            logIn("luis")
            assertTrue(runCatching { get() }.exceptionOrNull() is IOException)
        }

        assertEquals(emptyList<String>(), requests)
        get()
        assertEquals("fuera de él vuelve a valer la sesión abierta", listOf("/datos luis-1"), requests)
    }

    @Test
    fun `una sesion rechazada no se repite con la de otra persona`() {
        logIn("ana")
        answer = { _, _ -> store.clear(); logIn("luis"); 401 to "{}" }

        assertEquals(401, get().code)

        assertEquals(listOf("/datos ana-1"), requests)
        assertEquals("la suya sigue abierta", "luis-1", store.accessToken)
    }

    @Test
    fun `la renovacion que llega tarde no toca la sesion de otra persona`() {
        logIn("ana")
        answer = { path, _ ->
            if (path == "/datos") 401 to "{}" else { store.clear(); logIn("luis"); 200 to tokens("ana-2") }
        }

        assertEquals(401, get().code)

        assertEquals(listOf("/datos ana-1", "/api/v1/auth/refresh null"), requests)
        assertEquals("luis-1" to "r-luis-1", store.accessToken to store.refreshToken)
    }

    @Test
    fun `la renovacion rechazada tarde no cierra la sesion de otra persona`() {
        logIn("ana")
        answer = { path, _ -> if (path != "/datos") { store.clear(); logIn("luis") }; 401 to "{}" }

        assertEquals(401, get().code)

        assertEquals("luis-1", store.accessToken)
    }

    @Test
    fun `al caducar el token se renueva y se repite`() {
        logIn("ana")
        answer = { path, token -> if (path != "/datos") 200 to tokens("ana-2") else if (token == "ana-2") 200 to "{}" else 401 to "{}" }

        assertEquals(200, get().code)

        assertEquals(listOf("/datos ana-1", "/api/v1/auth/refresh null", "/datos ana-2"), requests)
        assertEquals("ana-2" to "r-ana-2", store.accessToken to store.refreshToken)
        assertEquals(200, get().code)
        assertEquals("/datos ana-2", requests.last())
    }

    /** Usan el cliente directamente, sin SessionCallFactory. */
    @Test
    fun `las imagenes y el chat tambien renuevan el token`() {
        logIn("ana")
        answer = { path, token -> if (path != "/datos") 200 to tokens("ana-2") else if (token == "ana-2") 200 to "{}" else 401 to "{}" }

        assertEquals(200, client.newCall(request()).execute().also { it.close() }.code)

        assertEquals("ana-2", store.accessToken)
    }

    @Test
    fun `si otra peticion ya renovo el token se repite con el nuevo`() {
        logIn("ana")
        answer = { _, token -> if (token == "ana-2") 200 to "{}" else { store.renew(store.session, "ana-2", "r-ana-2"); 401 to "{}" } }

        assertEquals(200, get().code)

        assertEquals(listOf("/datos ana-1", "/datos ana-2"), requests)
    }

    @Test
    fun `si el servidor no acepta la renovacion se cierra la sesion`() {
        logIn("ana")
        answer = { _, _ -> 401 to "{}" }

        assertEquals(401, get().code)

        assertNull(store.accessToken)
        assertNull(store.session)
    }

    @Test
    fun `si tampoco vale el token renovado se cierra la sesion`() {
        logIn("ana")
        answer = { path, _ -> if (path == "/datos") 401 to "{}" else 200 to tokens("ana-2") }

        assertEquals(401, get().code)

        assertNull(store.accessToken)
    }

    /** Antes, quedarse sin red justo al renovar obligaba a volver a entrar. */
    @Test
    fun `si la renovacion falla por la red o el servidor la sesion sigue abierta`() {
        logIn("ana")
        listOf(503 to "{}", 429 to "{}", 200 to "no es json", 200 to "{}", CUT).forEach { failure ->
            answer = { path, _ -> if (path == "/datos") 401 to "{}" else failure }

            assertTrue("$failure", runCatching { get() }.exceptionOrNull() is IOException)

            assertEquals("$failure", "ana-1" to "r-ana-1", store.accessToken to store.refreshToken)
            assertNotNull(store.session)
        }
    }

    @Test
    fun `una clave mal escrita al entrar no intenta renovar nada`() {
        answer = { _, _ -> 401 to "{}" }

        assertEquals(401, get().code)

        assertEquals(listOf("/datos null"), requests)
    }

    /** La foto puede tardar en llegar (está en la nube) y entretanto salir una persona y entrar otra de su familia. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // sin él no se decodifica ninguna imagen
    fun `la foto que prepara una persona no se sube con la cuenta de otra`() {
        val photos = photos()
        answer = { path, _ -> 200 to if ("messages?" in path) """{"items":[],"hasMore":false}""" else """{"avatarUrl":"de-ana"}""" }
        val sends = mapOf<String, Pair<(RecetasViewModel) -> Unit, (RecetasViewModel) -> Unit>>(
            "privado" to Pair({ it.openPrivateChat("c-1") }, { it.sendPrivateImage("c-1", context, PHOTO, "Mira") }),
            "familiar" to Pair({ it.openChat() }, { it.sendChatImage(context, PHOTO, "Mira") }),
            "receta" to Pair({ }, { it.launchUploadPhoto(context, "r-1", PHOTO) }),
            "perfil" to Pair({ }, { it.uploadAvatar(context, PHOTO) }),
            "grupo" to Pair({ }, { it.uploadFamilyAvatar("f", context, PHOTO) })
        )
        for ((name, steps) in sends) for (moment in listOf("nunca", "al abrir la foto", "antes de empezar")) withViewModel { viewModel, messages ->
            val case = "$name, $moment"
            val (prepare, send) = steps
            val change = { store.clear(); logIn("luis"); store.setActiveFamily("f", "ADMIN"); store.avatarUrl = "de-luis" }
            photos.whileOpening = { if (moment == "al abrir la foto") change() }
            prepare(viewModel)
            requests.clear()

            val work = if (moment == "antes de empezar") withBusyIO { viewModel.started { send(viewModel) }.also { change() } }
            else viewModel.started { send(viewModel) }
            work.finish(case)

            val uploads = requests.filter { it.startsWith("POST") }.map { it.substringAfterLast(" ") }
            if (moment == "nunca") assertEquals(case, listOf("ana-1"), uploads)
            else {
                assertEquals(case, emptyList<String>(), uploads)
                assertEquals("$case: a quien entra no se le dice nada", emptyList<String>(), messages)
                assertEquals(case, "de-luis", store.avatarUrl)
            }
        }
    }

    /** Antes se daba por añadida sin haber salido. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `la foto de una receta va a su familia aunque se cambie y si no sale no se da por añadida`() {
        val photos = photos()
        answer = { _, _ -> 200 to """{"id":"p","recipeId":"r-1","position":0,"url":"u","createdAt":"","updatedAt":"","syncVersion":1,"deleted":false}""" }
        for ((recipe, expected) in listOf("r-1" to "Foto añadida", "borrada" to "Error al subir la foto")) withViewModel { viewModel, messages ->
            photos.whileOpening = { store.setActiveFamily("g", "ADMIN") }
            requests.clear()

            viewModel.started { viewModel.launchUploadPhoto(context, recipe, PHOTO) }.finish(recipe)

            assertEquals(recipe, listOf(expected), messages)
            assertEquals(if (recipe == "r-1") listOf("POST /api/v1/families/f/recipes/r-1/photos/upload ana-1") else emptyList(), requests)
        }
    }

    /** Se puede elegir otro servidor mientras se entra: desde «¿Has olvidado tu contraseña?» o al volver a tocar «Entrar». */
    @Test
    fun `al cambiar de servidor el acceso a medias no llega a entrar`() {
        for (held in listOf(LOGIN, FAMILIES)) for ((name, choose) in SERVER_CHANGES + NO_CHANGE) withViewModel(signedIn = false) { viewModel, _ ->
            val case = "$held, $name"
            val arrived = CountDownLatch(1)
            val release = CountDownLatch(1)
            answer = { path, _ ->
                if (path == held) { arrived.countDown(); release.await(10, TimeUnit.SECONDS) }
                200 to if (path == LOGIN) tokens("ana-1") else "[]"
            }
            val errors = CopyOnWriteArrayList<String>()

            val work = viewModel.started { viewModel.login("ana@example.test", "clave") { errors += it } }
            assertTrue(case, arrived.await(10, TimeUnit.SECONDS))
            choose(viewModel)
            release.countDown()
            work.finish(case)

            val enters = name == "ninguno"
            assertEquals(case, enters, viewModel.isLoggedIn.value)
            assertEquals(case, if (enters) "ana-1" else null, store.accessToken)
            assertEquals(case, if (enters) "f" else null, store.familyId)
            assertEquals("$case: quien lo cambia no ha hecho nada mal", emptyList<String>(), errors)
        }
    }

    @Test
    fun `dos toques en entrar no abren dos sesiones`() = withViewModel(signedIn = false) { viewModel, _ ->
        val arrived = CountDownLatch(1)
        val release = CountDownLatch(1)
        val logins = AtomicInteger()
        answer = { path, _ ->
            if (path != LOGIN) 200 to "[]"
            else if (logins.incrementAndGet() == 1) { arrived.countDown(); release.await(10, TimeUnit.SECONDS); 200 to tokens("primera") }
            else 200 to tokens("segunda")
        }
        val errors = CopyOnWriteArrayList<String>()

        val work = viewModel.started {
            viewModel.login("ana@example.test", "clave") { errors += it }
            assertTrue(arrived.await(10, TimeUnit.SECONDS))
            viewModel.login("ana@example.test", "clave") { errors += it }
        }
        release.countDown()
        work.finish("dos toques")

        assertEquals(listOf("$FAMILIES segunda"), requests.filter { it.startsWith("$FAMILIES ") })
        assertEquals("segunda", store.accessToken)
        assertTrue(viewModel.isLoggedIn.value)
        assertEquals(emptyList<String>(), errors)
    }

    /** Un fallo que ya había llegado gana a la anulación: sin mirarlo, el acceso anulado seguía hasta entrar. */
    @Test
    fun `un acceso anulado no entra aunque su respuesta ya hubiera fallado`() {
        for (failing in listOf(LOGIN, FAMILIES)) {
            val scheduler = TestCoroutineScheduler()
            val late = CompletableDeferred<Nothing>()
            val api = mockk<RecetasApi>()
            val tokensAtLogin = mutableListOf<String?>()
            coEvery { api.login(any()) } coAnswers {
                tokensAtLogin += store.accessToken
                if (firstArg<LoginRequestDto>().email != "ana") throw IOException("Luis, sin red")
                if (failing == LOGIN) late.await() else auth("ana")
            }
            coEvery { api.families() } coAnswers { late.await() }
            withViewModel(signedIn = false, main = StandardTestDispatcher(scheduler), auth = AuthRepository(api, store) { }) { viewModel, _ ->
                val errors = mutableListOf<String>()
                viewModel.login("ana", "clave") { errors += it }
                scheduler.runCurrent()
                assertEquals(failing, if (failing == LOGIN) null else "ana-1", store.accessToken)

                late.completeExceptionally(IOException("Ana, sin red")) // ha llegado, pero aún no se ha atendido
                viewModel.login("luis", "clave") { errors += it }
                scheduler.advanceUntilIdle()

                assertFalse(failing, viewModel.isLoggedIn.value)
                assertNull(failing, store.accessToken)
                assertNull(failing, store.familyId)
                assertEquals("$failing: Luis no pide entrar con los datos de Ana", listOf(null, null), tokensAtLogin)
                assertEquals("$failing: solo se dice lo del último", listOf("Luis, sin red"), errors)
            }
        }
    }

    /** Anular no detiene un vaciado ya empezado, y borraría lo que descargue quien entre antes de que acabe. */
    @Test
    fun `ningun acceso empieza hasta que acaba el vaciado de otro anulado`() {
        for (last in listOf("ana", "eva")) { // de quién es lo que hay en el teléfono
            val scheduler = TestCoroutineScheduler()
            val wiped = CompletableDeferred<Unit>()
            val api = mockk<RecetasApi>()
            val steps = mutableListOf<String>()
            coEvery { api.login(any()) } coAnswers { firstArg<LoginRequestDto>().email.let { steps += "entra $it"; auth(it) } }
            coEvery { api.families() } returns emptyList()
            val auth = AuthRepository(api, store) {
                steps += "vacía"
                withContext(NonCancellable) { wiped.await() }
                steps += "vaciado"
                currentCoroutineContext().ensureActive() // como al volver de Dispatchers.IO, donde lo hace la aplicación
            }
            logIn(last)
            withViewModel(signedIn = false, main = StandardTestDispatcher(scheduler), auth = auth) { viewModel, _ ->
                viewModel.login("luis", "clave") { }
                scheduler.runCurrent()
                for (user in listOf("bea", "ana")) { viewModel.login(user, "clave") { }; scheduler.runCurrent() } // Bea no llega a entrar

                assertEquals(last, listOf("entra luis", "vacía"), steps)
                assertNull(last, store.accessToken)

                wiped.complete(Unit)
                scheduler.advanceUntilIdle()

                val again = if (last == "ana") emptyList() else listOf("vacía", "vaciado")
                assertEquals(last, listOf("entra luis", "vacía", "vaciado", "entra ana") + again, steps.toList())
                assertEquals(last, "ana-1", store.accessToken)
                assertTrue(last, viewModel.isLoggedIn.value)
            }
        }
    }

    /** Cerrar la sesión avisa en el acto a la pantalla: antes, al llegar al vaciado, ya no constaba que hubiera nada que vaciar. */
    @Test
    fun `al cambiar de servidor con la sesion abierta se vacia el telefono`() {
        for ((name, choose) in SERVER_CHANGES) withViewModel { viewModel, _ ->
            val generation = store.cacheGeneration
            clearMocks(database, answers = false)

            viewModel.started { choose(viewModel) }.finish(name)

            verify(exactly = 1) { database.clearAllTables() }
            assertEquals(name, generation + 1, store.cacheGeneration)
            assertFalse(name, store.pendingWipe)
            assertFalse(name, viewModel.isLoggedIn.value)
            assertNull(name, store.accessToken)
        }
    }

    /** Un ViewModel con la sesión, los repositorios y la red de verdad, y los avisos que da. */
    private fun withViewModel(
        signedIn: Boolean = true,
        main: CoroutineDispatcher = Dispatchers.Unconfined,
        auth: AuthRepository? = null,
        block: (RecetasViewModel, List<String>) -> Unit
    ) {
        Dispatchers.setMain(main)
        try {
            store.clear()
            if (signedIn) { logIn("ana"); store.setActiveFamily("f", "ADMIN") }
            val viewModel = RecetasViewModel(container(auth))
            val messages = CopyOnWriteArrayList<String>()
            viewModel.viewModelScope.launch { viewModel.userMessage.collect { messages += it } }
            try { block(viewModel, messages) } finally { viewModel.viewModelScope.cancel() }
        } finally {
            Dispatchers.resetMain()
        }
    }

    /** Los trabajos que empieza [action] y no han terminado al volver. */
    private fun RecetasViewModel.started(action: () -> Unit): List<Job> {
        val all = viewModelScope.coroutineContext[Job]!!
        val before = all.children.toSet()
        action()
        return all.children.filter { it !in before }.toList()
    }

    /** Espera a que acaben del todo: mirar antes lo que ha salido no demuestra que no vaya a salir. */
    private fun List<Job>.finish(case: String) = runBlocking {
        assertNotNull("$case: no termina", withTimeoutOrNull(20_000) { joinAll() })
        withBusyIO { } // el aviso llega justo después, en el mismo hilo: si se pueden ocupar todos, ya ha llegado
    }

    /** Con todos los hilos de IO ocupados: lo que pase a IO dentro de [block] no empieza hasta que termina. */
    private fun <T> withBusyIO(block: () -> T): T {
        val threads = maxOf(64, Runtime.getRuntime().availableProcessors())
        val busy = CountDownLatch(threads)
        val release = CountDownLatch(1)
        val scope = CoroutineScope(Dispatchers.IO)
        repeat(threads) { scope.launch { busy.countDown(); release.await(20, TimeUnit.SECONDS) } }
        try {
            assertTrue("hilos sin ocupar", busy.await(10, TimeUnit.SECONDS))
            return block()
        } finally {
            release.countDown()
        }
    }

    private fun photos() = Robolectric.setupContentProvider(SlowPhotos::class.java, "fotos").apply {
        file = File(this@RequestSessionTest.context.cacheDir, "foto.png").apply {
            outputStream().use { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Lo de arriba, con las piezas como las monta la aplicación. */
    @Test
    fun `la aplicacion ata cada peticion a su sesion`() = runBlocking {
        ServerUrlStore(context).baseUrl = url()
        val app = AppContainer(context)
        try {
            app.sessionStore.asOneSession {
                app.sessionStore.open(url(), "ana-1", "r-ana-1", "ana", null, null)
                app.userRepository.me()
            }
            assertEquals("empezado sin sesión, no lleva ninguna", listOf("/api/v1/users/me null"), requests)
            app.sessionStore.asOneSession {
                app.sessionStore.clear()
                app.sessionStore.open(url(), "luis-1", "r-luis-1", "luis", null, null)
                assertTrue(runCatching { app.userRepository.me() }.exceptionOrNull() is IOException)
            }
            assertEquals(1, requests.size)
            app.userRepository.me()
            assertEquals("/api/v1/users/me luis-1", requests.last())
        } finally {
            app.database.close()
        }
    }

    private fun container(auth: AuthRepository? = null): AppContainer {
        val api = Retrofit.Builder().baseUrl(url()).callFactory(calls).addConverterFactory(GsonConverterFactory.create()).build()
            .create(RecetasApi::class.java)
        val chat = spyk(ChatRepository(api, client, store, ::url))
        every { chat.openRealtime(any(), any(), any(), any(), any(), any(), any(), any(), any()) } answers {
            arg<(Boolean) -> Unit>(2)(true)
            mockk(relaxed = true)
        }
        coEvery { database.recipeDao().findByIdForFamily(any(), any()) } returns null
        coEvery { database.recipeDao().findByIdForFamily("r-1", "f") } returns mockk()
        return mockk(relaxed = true) {
            every { sessionStore } returns store
            every { recipeRepository.recipes } returns emptyFlow()
            every { stockRepository.stockItems } returns emptyFlow()
            every { authRepository } returns (auth ?: AuthRepository(api, store) { })
            every { database } returns this@RequestSessionTest.database
            every { serverUrlStore.baseUrl } returns "https://casa.example.test/"
            every { chatRepository } returns chat
            every { privateChatRepository } returns PrivateChatRepository(api, ::url)
            every { recipePhotoRepository } returns RecipePhotoRepository(api, database, store)
            every { userRepository } returns UserRepository(api, store)
            every { familyMemberRepository } returns FamilyMemberRepository(api, store)
        }
    }

    class SlowPhotos : ContentProvider() {
        lateinit var file: File
        var whileOpening: () -> Unit = {}
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            whileOpening()
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        override fun getType(uri: Uri) = "image/png"
        override fun getStreamTypes(uri: Uri, mimeTypeFilter: String) = arrayOf("image/png")
        override fun onCreate() = true
        override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<String>?) = 0
    }

    private fun logIn(user: String) {
        store.open("https://casa.example.test/", "$user-1", "r-$user-1", user, user, "$user@example.test")
    }

    private fun auth(user: String) = AuthResponseDto("$user-1", "r-$user-1", AuthUserDto(user, "$user@example.test", user), AuthFamilyDto("f", "F"))

    private fun url() = "http://127.0.0.1:${server.localPort}/"
    private fun request() = Request.Builder().url("${url()}datos").build()
    private fun get(): Response = calls.newCall(request()).execute().also { it.close() }
    private fun tokens(access: String) =
        """{"accessToken":"$access","refreshToken":"r-$access","user":{"id":"ana","email":"a","displayName":"Ana"},"family":{"id":"f","name":"F"}}"""

    private fun serve() {
        while (!server.isClosed) {
            val socket = runCatching { server.accept() }.getOrNull() ?: return
            socket.use {
                val input = it.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                val (method, path) = input.readLine().split(" ")
                val headers = generateSequence { input.readLine() }.takeWhile { line -> line.isNotEmpty() }.toList()
                fun header(name: String) = headers.firstOrNull { line -> line.startsWith("$name: ", ignoreCase = true) }?.substringAfter(": ")
                repeat(header("Content-Length")?.toInt() ?: 0) { input.read() }
                val token = header("Authorization")?.removePrefix("Bearer ")
                requests += (if (method == "POST" && "/auth/" !in path) "POST " else "") + "$path $token"
                val (code, body) = answer(path, token)
                if (code != CUT.first) runCatching { // quien preguntó puede haber colgado
                    it.getOutputStream().write("HTTP/1.1 $code X\r\nConnection: close\r\nContent-Length: ${body.length}\r\n\r\n$body".toByteArray())
                }
            }
        }
    }

    private companion object {
        /** El servidor cuelga sin contestar. */
        val CUT = 0 to ""
        const val LOGIN = "/api/v1/auth/login"
        const val FAMILIES = "/api/v1/families"
        val PHOTO: Uri = Uri.parse("content://fotos/1")
        val SERVER_CHANGES = listOf<Pair<String, (RecetasViewModel) -> Unit>>(
            "elegir otro" to { it.saveServerBaseUrl("https://otro.example.test") { } },
            "volver al de siempre" to { it.resetServerBaseUrl() }
        )
        val NO_CHANGE = Pair<String, (RecetasViewModel) -> Unit>("ninguno") { }
    }
}
