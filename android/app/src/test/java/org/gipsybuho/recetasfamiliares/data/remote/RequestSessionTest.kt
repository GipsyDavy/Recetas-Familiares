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
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.spyk
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.ServerUrlStore
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.repository.ChatRepository
import org.gipsybuho.recetasfamiliares.data.repository.FamilyMemberRepository
import org.gipsybuho.recetasfamiliares.data.repository.PrivateChatRepository
import org.gipsybuho.recetasfamiliares.data.repository.RecipePhotoRepository
import org.gipsybuho.recetasfamiliares.data.repository.UserRepository
import org.gipsybuho.recetasfamiliares.ui.RecetasViewModel
import org.junit.After
import org.junit.Assert.assertEquals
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
import kotlin.concurrent.thread

/** Dispositivo compartido: lo que se pidió con la sesión de una persona no sale, ni se repite, con la de otra. */
@RunWith(RobolectricTestRunner::class)
class RequestSessionTest {

    private lateinit var store: SessionStore
    private lateinit var server: ServerSocket
    private lateinit var client: OkHttpClient
    private lateinit var calls: SessionCallFactory
    private val requests = CopyOnWriteArrayList<String>()

    /** Qué responde el servidor a cada petición: la línea y su token. */
    private var answer: (path: String, token: String?) -> Pair<Int, String> = { _, _ -> 200 to "{}" }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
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
        val context = ApplicationProvider.getApplicationContext<Context>()
        val provider = Robolectric.setupContentProvider(SlowPhotos::class.java, "fotos")
        provider.file = File(context.cacheDir, "foto.png").apply {
            outputStream().use { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val photo = Uri.parse("content://fotos/1")
        answer = { path, _ -> 200 to if ("messages?" in path) """{"items":[],"hasMore":false}""" else "{}" }
        val sends = mapOf<String, (RecetasViewModel) -> Unit>(
            "privado" to { it.openPrivateChat("c-1"); it.sendPrivateImage("c-1", context, photo, "Mira") },
            "familiar" to { it.openChat(); it.sendChatImage(context, photo, "Mira") },
            "receta" to { it.launchUploadPhoto(context, "r-1", photo) },
            "perfil" to { it.uploadAvatar(context, photo) },
            "grupo" to { it.uploadFamilyAvatar("f", context, photo) }
        )
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            for ((name, send) in sends) for (changes in listOf(false, true)) {
                store.clear()
                logIn("ana")
                store.setActiveFamily("f", "ADMIN")
                val viewModel = RecetasViewModel(container())
                val messages = CopyOnWriteArrayList<String>()
                viewModel.viewModelScope.launch { viewModel.userMessage.collect { messages += it } }
                val opened = CountDownLatch(1)
                provider.whileOpening = {
                    if (changes) { store.clear(); logIn("luis"); store.setActiveFamily("f", "ADMIN") }
                    opened.countDown()
                }
                requests.clear()

                send(viewModel)

                assertTrue(name, opened.await(10, TimeUnit.SECONDS))
                val work = viewModel.viewModelScope.coroutineContext[Job]!!
                fun uploads() = requests.filter { it.startsWith("POST") }
                val end = System.nanoTime() + (if (changes) 1_000 else 10_000) * 1_000_000L
                while (uploads().isEmpty() && System.nanoTime() < end) Thread.sleep(20)
                if (changes) {
                    assertEquals(name, emptyList<String>(), uploads())
                    assertEquals("$name: a quien entra no se le dice nada", emptyList<String>(), messages.toList())
                } else {
                    assertEquals(name, listOf("ana-1"), uploads().map { it.substringAfterLast(" ") })
                }
                work.cancel()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    /** Lo de arriba, con las piezas como las monta la aplicación. */
    @Test
    fun `la aplicacion ata cada peticion a su sesion`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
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

    private fun container(): AppContainer {
        val api = Retrofit.Builder().baseUrl(url()).callFactory(calls).addConverterFactory(GsonConverterFactory.create()).build()
            .create(RecetasApi::class.java)
        val chat = spyk(ChatRepository(api, client, store, ::url))
        every { chat.openRealtime(any(), any(), any(), any(), any(), any(), any(), any()) } answers {
            arg<(Boolean) -> Unit>(2)(true)
            mockk(relaxed = true)
        }
        val database = mockk<RecetasDatabase>(relaxed = true)
        return mockk(relaxed = true) {
            every { sessionStore } returns store
            every { recipeRepository.recipes } returns emptyFlow()
            every { stockRepository.stockItems } returns emptyFlow()
            every { authRepository.isLoggedIn } answers { store.session != null }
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
                requests += (if (method == "POST" && !path.endsWith("/refresh")) "POST " else "") + "$path $token"
                val (code, body) = answer(path, token)
                if (code != CUT.first) it.getOutputStream().write(
                    "HTTP/1.1 $code X\r\nConnection: close\r\nContent-Length: ${body.length}\r\n\r\n$body".toByteArray()
                )
            }
        }
    }

    private companion object {
        /** El servidor cuelga sin contestar. */
        val CUT = 0 to ""
    }
}
