package org.gipsybuho.recetasfamiliares.sync

import androidx.work.Data
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.RecetasApplication
import org.gipsybuho.recetasfamiliares.data.repository.SyncRepository
import org.junit.Assert.assertEquals
import org.junit.Test

/** El trabajo de verdad: qué hace con su marca y con el número de intento que le da WorkManager. */
class SyncWorkerTest {

    private val syncRepository = mockk<SyncRepository>(relaxed = true)
    private val application = mockk<RecetasApplication> {
        every { container.syncRepository } returns this@SyncWorkerTest.syncRepository
    }

    @Test
    fun `la subida al volver la red no llama al servidor si ya no queda nada`() = runTest {
        coEvery { syncRepository.hasPending() } returns false

        assertEquals(Result.success(), worker(ONLY_PENDING).doWork())

        coVerify(exactly = 0) { syncRepository.pushThenPull() }
    }

    @Test
    fun `la subida al volver la red cuenta los intentos de WorkManager`() = runTest {
        coEvery { syncRepository.hasPending() } returns true
        coEvery { syncRepository.pushThenPull() } throws IOException("sin red")

        assertEquals(Result.retry(), worker(ONLY_PENDING, attempt = 4).doWork())
        assertEquals(Result.success(), worker(ONLY_PENDING, attempt = 5).doWork())
    }

    @Test
    fun `el trabajo periodico sincroniza aunque no haya nada que subir`() = runTest {
        coEvery { syncRepository.hasPending() } returns false

        assertEquals(Result.success(), worker(Data.EMPTY).doWork())

        coVerify(exactly = 1) { syncRepository.pushThenPull() }
    }

    private fun worker(input: Data, attempt: Int = 0) = SyncWorker(application, mockk<WorkerParameters>(relaxed = true) {
        every { inputData } returns input
        every { runAttemptCount } returns attempt
    })

    private companion object {
        val ONLY_PENDING = workDataOf(SyncWorker.ONLY_PENDING to true)
    }
}
