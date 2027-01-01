package org.gipsybuho.recetasfamiliares.data.remote

import android.os.Looper
import com.google.gson.Gson
import io.mockk.every
import io.mockk.mockk
import okhttp3.OkHttpClient
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.repository.ChatRepository
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.IOException
import java.time.Duration

/** Cuándo se vuelve a conectar el chat, y cuándo se avisa de que el servidor ha dejado fuera a la persona. */
@RunWith(RobolectricTestRunner::class)
class ChatSocketReconnectTest {

    private val listeners = mutableListOf<WebSocketListener>()
    private val transport = mockk<WebSocket>(relaxed = true)
    private val http = mockk<OkHttpClient> {
        every { newWebSocket(any(), any()) } answers { listeners += secondArg<WebSocketListener>(); transport }
    }
    private val session = mockk<SessionStore>(relaxed = true) { every { accessToken } returns "jwt" }
    private var rejections = 0
    private val socket = ChatSocket(
        http, "https://recetas.test/", session, "fam-1", "yo", Gson(),
        onMessage = {}, onConnectionChange = {}, onPresenceUpdate = {}, onRejected = { rejections++ }
    )

    @Test
    fun `si el servidor rechaza las suscripciones cada intento espera mas`() {
        socket.connect()

        val waits = List(7) {
            accept()
            reject()
            secondsUntilNextAttempt()
        }

        assertEquals(listOf(2, 4, 8, 16, 30, 30, 30), waits)
    }

    @Test
    fun `una conexion que ha aguantado vuelve enseguida al cortarse`() {
        socket.connect()
        repeat(4) { accept(); reject(); secondsUntilNextAttempt() }

        accept()
        pass(30)
        listeners.last().onFailure(transport, IOException("sin red"), null)

        assertEquals(2, secondsUntilNextAttempt())
    }

    @Test
    fun `una conexion que cae enseguida sigue contando`() {
        socket.connect()
        repeat(3) { accept(); reject(); secondsUntilNextAttempt() }

        accept()
        pass(29)
        listeners.last().onFailure(transport, IOException("sin red"), null)

        assertEquals(16, secondsUntilNextAttempt())
    }

    @Test
    fun `lo que duro una conexion no vale para la siguiente`() {
        socket.connect()
        accept()
        pass(60)
        fail()
        assertEquals(2, secondsUntilNextAttempt())

        val waits = List(3) { fail(); secondsUntilNextAttempt() }

        assertEquals(listOf(4, 8, 16), waits)
    }

    @Test
    fun `avisa una vez por conexion cuando el servidor corta o rechaza`() {
        socket.connect()
        accept()
        close(1008)
        assertEquals("Expulsión", 1, rejections)

        secondsUntilNextAttempt()
        accept()
        reject()
        assertEquals("Suscripción rechazada", 2, rejections)
    }

    /** Una conexión puede traer varios rechazos, y el corte detrás: con uno basta para volver a mirar las familias. */
    @Test
    fun `varios rechazos de la misma conexion avisan una vez`() {
        socket.connect()
        accept()
        listeners.last().onMessage(transport, "ERROR\nmessage:no\n\n\u0000ERROR\nmessage:no\n\n\u0000")
        listeners.last().onMessage(transport, "ERROR\nmessage:no\n\n\u0000")
        close(1008)
        assertEquals(1, rejections)

        secondsUntilNextAttempt()
        accept()
        close(1008)
        assertEquals("La conexión siguiente sí vuelve a avisar", 2, rejections)
    }

    @Test
    fun `el repositorio pasa el aviso`() {
        var notified = 0
        val chat = ChatRepository(mockk(), http, session, { "https://recetas.test/" })
        chat.openRealtime("fam-1", {}, {}, {}, onRejected = { notified++ })
        accept()
        close(1008)

        assertEquals(1, notified)
    }

    @Test
    fun `una caida normal no avisa`() {
        socket.connect()
        accept()
        close(1001)
        secondsUntilNextAttempt()
        fail()

        assertEquals(0, rejections)
    }

    @Test
    fun `al cerrar el chat ni avisa ni vuelve a conectar`() {
        socket.connect()
        accept()
        socket.disconnect()
        close(1008)
        pass(120)

        assertEquals(0, rejections)
        assertEquals(1, listeners.size)
    }

    private fun accept() {
        listeners.last().onOpen(transport, mockk(relaxed = true))
        listeners.last().onMessage(transport, "CONNECTED\nversion:1.2\n\n\u0000")
    }

    private fun reject() {
        listeners.last().onMessage(transport, "ERROR\nmessage:Family subscription denied\n\n\u0000")
        close(1002)
    }

    private fun close(code: Int) {
        listeners.last().onClosing(transport, code, "")
        listeners.last().onClosed(transport, code, "")
    }

    private fun fail() = listeners.last().onFailure(transport, IOException("sin red"), null)

    private fun pass(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    private fun secondsUntilNextAttempt(): Int {
        val before = listeners.size
        return (1..60).first { pass(1); listeners.size > before }
    }
}
