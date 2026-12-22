package org.gipsybuho.recetasfamiliares.sync

import androidx.work.ListenableWorker.Result
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class SyncWorkerRunnerTest {

    @Test
    fun `run devuelve success cuando pushThenPull completa`() = runTest {
        var called = false

        val result = SyncWorkerRunner.run {
            called = true
        }

        assertEquals(Result.success(), result)
        assertEquals(true, called)
    }

    @Test
    fun `run devuelve retry ante fallo recuperable`() = runTest {
        val result = SyncWorkerRunner.run {
            throw IOException("sin red")
        }

        assertEquals(Result.retry(), result)
    }

    /** Sin sesión o sin permiso, repetir solo gastaría batería. Lo intenta el trabajo periódico. */
    @Test
    fun `la subida al volver la red solo se reintenta si puede servir de algo`() = runTest {
        fun http(code: Int) = HttpException(Response.error<Any>(code, "{}".toResponseBody(null)))

        assertEquals(Result.retry(), SyncWorkerRunner.runPending({ true }) { throw IOException("sin red") })
        assertEquals(Result.retry(), SyncWorkerRunner.runPending({ true }) { throw http(503) })
        assertEquals(Result.failure(), SyncWorkerRunner.runPending({ true }) { throw http(403) })
        assertEquals(Result.failure(), SyncWorkerRunner.runPending({ true }) { throw http(401) })
        // Tras un 400 el siguiente lote ya no lleva los productos de una lista que otro borró
        assertEquals(Result.retry(), SyncWorkerRunner.runPending({ true }) { throw http(400) })
    }

    @Test
    fun `sin nada pendiente la subida al volver la red no llama al servidor`() = runTest {
        var calls = 0

        assertEquals(Result.success(), SyncWorkerRunner.runPending({ false }) { calls++ })

        assertEquals(0, calls)
    }

    @Test
    fun `lo editado durante la subida se sube despues sin esperar al trabajo periodico`() = runTest {
        var pending = true

        assertEquals(Result.retry(), SyncWorkerRunner.runPending({ pending }) { })
        assertEquals(Result.success(), SyncWorkerRunner.runPending({ pending }) { pending = false })
    }

    @Test
    fun `run propaga CancellationException sin convertirla en retry`() = runTest {
        try {
            SyncWorkerRunner.run {
                throw CancellationException("cancelado")
            }
            fail("Debe propagar CancellationException")
        } catch (_: CancellationException) {
            // esperado
        }
    }
}
