package org.gipsybuho.recetasfamiliares.data.remote

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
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

    /** Una redirección no es un intento de renovar. */
    @Test
    fun `un 401 tras una redireccion renueva la sesion en vez de cerrarla`() {
        logIn("ana")
        answer = { path, token ->
            when {
                path == "/datos" -> 307 to "{}"
                path == "/api/v1/auth/refresh" -> 200 to tokens("ana-2")
                token == "ana-2" -> 200 to "{}"
                else -> 401 to "{}"
            }
        }

        assertEquals(200, get().code)

        assertEquals("ana-2", store.accessToken)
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
                val input = it.getInputStream().bufferedReader()
                val path = input.readLine().split(" ")[1]
                val headers = generateSequence { input.readLine() }.takeWhile { line -> line.isNotEmpty() }.toList()
                fun header(name: String) = headers.firstOrNull { line -> line.startsWith("$name: ", ignoreCase = true) }?.substringAfter(": ")
                repeat(header("Content-Length")?.toInt() ?: 0) { input.read() }
                val token = header("Authorization")?.removePrefix("Bearer ")
                requests += "$path $token"
                val (code, body) = answer(path, token)
                if (code != CUT.first) it.getOutputStream().write(
                    "HTTP/1.1 $code X\r\nConnection: close\r\n${if (code == 307) "Location: /otro\r\n" else ""}Content-Length: ${body.length}\r\n\r\n$body".toByteArray()
                )
            }
        }
    }

    private companion object {
        /** El servidor cuelga sin contestar. */
        val CUT = 0 to ""
    }
}
