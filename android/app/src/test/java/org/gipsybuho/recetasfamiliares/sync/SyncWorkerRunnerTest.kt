package org.gipsybuho.recetasfamiliares.sync

import androidx.work.ListenableWorker.Result
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.gipsybuho.recetasfamiliares.data.repository.IncompletePullException
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class SyncWorkerRunnerTest {

    @Test
    fun `run devuelve success cuando pushThenPull completa`() = runTest {
        var called = false

        val result = SyncWorkerRunner.run(0) {
            called = true
        }

        assertEquals(Result.success(), result)
        assertEquals(true, called)
    }

    /** Se repite solo cada 30 minutos: reintentar además multiplicaría las llamadas con el servidor caído. */
    @Test
    fun `el trabajo periodico hace un intento por ciclo`() = runTest {
        for (error in listOf(IOException("sin red"), http(400), http(401), http(403), http(503))) {
            assertEquals("tras $error", Result.success(), SyncWorkerRunner.run(0) { throw error })
        }
    }

    /** Aquí cada reintento avanza: la descarga sigue desde donde se quedó. */
    @Test
    fun `una descarga a medias se continua, con tope`() = runTest {
        assertEquals(Result.retry(), SyncWorkerRunner.run(4) { throw IncompletePullException() })
        assertEquals(Result.success(), SyncWorkerRunner.run(5) { throw IncompletePullException() })
        assertEquals(Result.retry(), SyncWorkerRunner.runPending(4, { true }) { throw IncompletePullException() })
        assertEquals(Result.success(), SyncWorkerRunner.runPending(5, { true }) { throw IncompletePullException() })
    }

    /** Sin sesión o sin permiso, repetir solo gastaría batería. Lo intenta el trabajo periódico. */
    @Test
    fun `la subida al volver la red solo se reintenta si puede servir de algo`() = runTest {
        suspend fun after(error: Exception) = SyncWorkerRunner.runPending(0, { true }) { throw error }

        assertEquals(Result.retry(), after(IOException("sin red")))
        assertEquals(Result.retry(), after(http(503)))
        // La sincronización ya repite sola tras un 400, pero pudo cortarse al descargar qué sobraba
        assertEquals(Result.retry(), after(http(400)))
        // success y no failure: el fallo arrastraría a la subida que espera detrás, quizá de otra familia
        assertEquals(Result.success(), after(http(403)))
        assertEquals(Result.success(), after(http(401)))
        assertEquals(Result.success(), after(http(413)))
        assertEquals("límite de peticiones", Result.retry(), after(http(429)))
        assertEquals("el servidor cortó la espera", Result.retry(), after(http(408)))
    }

    /** La espera se dobla en cada intento: sin tope, lo guardado hoy podría tardar horas en subir. */
    @Test
    fun `tras varios intentos lo pendiente queda para el trabajo periodico`() = runTest {
        for (error in listOf(IOException("sin red"), http(503))) {
            assertEquals(Result.retry(), SyncWorkerRunner.runPending(4, { true }) { throw error })
            assertEquals(Result.success(), SyncWorkerRunner.runPending(5, { true }) { throw error })
        }
        assertEquals("un segundo 400 ya no cambia nada", Result.success(), SyncWorkerRunner.runPending(1, { true }) { throw http(400) })
        assertEquals("un conflicto que no se resuelve", Result.success(), SyncWorkerRunner.runPending(5, { true }) { })
    }

    @Test
    fun `sin nada pendiente la subida al volver la red no llama al servidor`() = runTest {
        var calls = 0

        assertEquals(Result.success(), SyncWorkerRunner.runPending(0, { false }) { calls++ })

        assertEquals(0, calls)
    }

    private fun http(code: Int) = HttpException(Response.error<Any>(code, "{}".toResponseBody(null)))

    @Test
    fun `run propaga CancellationException sin convertirla en retry`() = runTest {
        try {
            SyncWorkerRunner.run(0) {
                throw CancellationException("cancelado")
            }
            fail("Debe propagar CancellationException")
        } catch (_: CancellationException) {
            // esperado
        }
    }
}
