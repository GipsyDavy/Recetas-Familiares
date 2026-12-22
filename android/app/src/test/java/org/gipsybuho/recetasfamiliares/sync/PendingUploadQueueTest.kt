package org.gipsybuho.recetasfamiliares.sync

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.work.BackoffPolicy
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkInfo.State
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.impl.WorkManagerImpl
import androidx.work.impl.close
import io.mockk.every
import io.mockk.mockk
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import org.gipsybuho.recetasfamiliares.MainDispatcherRule
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.data.local.PendingSyncDao
import org.gipsybuho.recetasfamiliares.ui.RecetasViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** La cola de subidas contra un WorkManager de verdad: qué espera a qué lo decide su base de datos. */
@RunWith(RobolectricTestRunner::class)
class PendingUploadQueueTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val familyId = MutableStateFlow<String?>(FAMILY_A)
    private val pendingA = MutableStateFlow(false)
    private val pendingB = MutableStateFlow(false)
    private lateinit var workManager: WorkManagerImpl
    private lateinit var viewModel: RecetasViewModel

    @Before
    fun setUp() {
        PreviousUpload.behaviour = { awaitCancellation() }
        val pendingDao = mockk<PendingSyncDao>()
        every { pendingDao.observeAny(FAMILY_A) } returns pendingA
        every { pendingDao.observeAny(FAMILY_B) } returns pendingB
        val container = mockk<AppContainer>(relaxed = true)
        every { container.sessionStore.familyIdFlow } returns familyId
        every { container.database.pendingSyncDao() } returns pendingDao
        workManager = WorkManagerImpl(
            ApplicationProvider.getApplicationContext<Context>(),
            Configuration.Builder().setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(appContext: Context, workerClassName: String, params: WorkerParameters): ListenableWorker =
                    PreviousUpload(appContext, params)
            }).build()
        )
        viewModel = RecetasViewModel(container)
    }

    @After
    fun tearDown() = workManager.close()

    @Test
    fun `lo guardado sin subir programa una subida que espera a que haya red`() {
        viewModel.scheduleSync(workManager)
        settle()
        assertEquals("sin nada pendiente no se programa nada", emptyList<WorkInfo>(), unfinished())

        pendingA.value = true

        val upload = awaitQueue { it.size == 1 }.single()
        assertEquals(NetworkType.CONNECTED, upload.constraints.requiredNetworkType)
        assertStartsSoon(upload)
    }

    /** Con el servidor caído un rato, la espera entre reintentos crece hasta horas. */
    @Test
    fun `lo nuevo no hereda la espera de un intento anterior`() {
        val waiting = givenAnUploadWaitingHoursToRetry()
        viewModel.scheduleSync(workManager)

        pendingA.value = true

        val upload = awaitQueue { queue -> queue.isNotEmpty() && queue.none { it.id == waiting.id } }.single()
        assertStartsSoon(upload)
    }

    @Test
    fun `lo guardado con una subida en marcha espera detras sin cancelarla`() {
        val release = CompletableDeferred<Unit>()
        PreviousUpload.behaviour = { release.await(); ListenableWorker.Result.success() }
        val running = enqueuePrevious()
        awaitQueue { queue -> queue.singleOrNull()?.state == State.RUNNING }
        viewModel.scheduleSync(workManager)

        pendingA.value = true
        val next = awaitQueue { it.size == 2 }.single { it.id != running }
        assertEquals(State.BLOCKED, next.state)
        assertEquals(State.RUNNING, info(running).state)
        // Más ediciones no alargan la fila: la que espera lee lo pendiente al empezar
        editAgain(times = 3)
        assertEquals(setOf(running, next.id), unfinished().map { it.id }.toSet())

        release.complete(Unit)
        assertStartsSoon(awaitQueue { queue -> queue.singleOrNull()?.state == State.ENQUEUED }.single())
    }

    /** Con red, cada producto marcado se sube al momento: pasa a pendiente y deja de estarlo. */
    @Test
    fun `marcar muchos productos seguidos deja una sola subida programada`() {
        viewModel.scheduleSync(workManager)
        pendingA.value = true
        awaitQueue { it.size == 1 }

        editAgain(times = 5)

        assertEquals(1, unfinished().size)
    }

    @Test
    fun `volver a crear la pantalla no reinicia la espera de la subida`() {
        viewModel.scheduleSync(workManager)
        pendingA.value = true
        val upload = awaitQueue { it.size == 1 }.single()

        viewModel.scheduleSync(workManager)
        settle()

        assertEquals(listOf(upload.id), unfinished().map { it.id })
    }

    @Test
    fun `al pasar de una familia con pendientes a otra tambien se programa su subida`() {
        viewModel.scheduleSync(workManager)
        pendingA.value = true
        pendingB.value = true
        val uploadA = awaitQueue { it.size == 1 }.single()
        // La de la primera familia terminó sin poder subir, por ejemplo por falta de permiso
        workManager.cancelWorkById(uploadA.id).result.get()

        familyId.value = FAMILY_B

        assertStartsSoon(awaitQueue { it.size == 1 }.single())
    }

    @Test
    fun `al cerrar la sesion se cancela la subida programada`() {
        viewModel.scheduleSync(workManager)
        pendingA.value = true
        awaitQueue { it.size == 1 }

        familyId.value = null

        awaitQueue { it.isEmpty() }
    }

    private fun givenAnUploadWaitingHoursToRetry(): WorkInfo {
        PreviousUpload.behaviour = { ListenableWorker.Result.retry() }
        val id = enqueuePrevious()
        awaitQueue { queue -> queue.singleOrNull()?.let { it.state == State.ENQUEUED && it.runAttemptCount == 1 } == true }
        val waiting = info(id)
        assertTrue(waiting.nextScheduleTimeMillis - System.currentTimeMillis() > TimeUnit.HOURS.toMillis(4))
        return waiting
    }

    private fun enqueuePrevious(): java.util.UUID {
        val request = OneTimeWorkRequestBuilder<PreviousUpload>()
            .setBackoffCriteria(BackoffPolicy.LINEAR, 5, TimeUnit.HOURS).build()
        workManager.enqueueUniqueWork(QUEUE, ExistingWorkPolicy.REPLACE, request).result.get()
        return request.id
    }

    private fun editAgain(times: Int) = repeat(times) {
        pendingA.value = false
        settle()
        pendingA.value = true
        settle()
    }

    private fun assertStartsSoon(upload: WorkInfo) {
        assertEquals(State.ENQUEUED, upload.state)
        assertEquals(0, upload.runAttemptCount)
        val wait = upload.nextScheduleTimeMillis - System.currentTimeMillis()
        assertTrue("empieza en $wait ms", wait <= TimeUnit.SECONDS.toMillis(10))
    }

    private fun info(id: java.util.UUID): WorkInfo = workManager.getWorkInfoById(id).get()!!

    private fun unfinished(): List<WorkInfo> =
        workManager.getWorkInfosForUniqueWork(QUEUE).get().filterNot { it.state.isFinished }

    /** Da tiempo a los hilos de WorkManager y a la corrutina de la pantalla. */
    private fun settle() = repeat(15) {
        advance()
        Thread.sleep(10)
    }

    /** La pantalla usa el dispatcher de la prueba; WorkManager arranca los trabajos en el hilo principal. */
    private fun advance() {
        mainDispatcherRule.dispatcher.scheduler.advanceUntilIdle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun awaitQueue(condition: (List<WorkInfo>) -> Boolean): List<WorkInfo> {
        val deadline = System.currentTimeMillis() + 5_000
        while (true) {
            advance()
            val queue = unfinished()
            if (condition(queue)) return queue
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("La cola quedó en " + queue.map { "${it.state} intento ${it.runAttemptCount}" })
            }
            Thread.sleep(10)
        }
    }

    /** Hace de subida: las que programa la pantalla no llegan a terminar durante la prueba. */
    class PreviousUpload(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result = behaviour()

        companion object {
            var behaviour: suspend () -> Result = { awaitCancellation() }
        }
    }

    private companion object {
        const val QUEUE = "sync-pending"
        const val FAMILY_A = "fam-a"
        const val FAMILY_B = "fam-b"
    }
}
