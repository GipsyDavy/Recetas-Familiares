package org.gipsybuho.recetasfamiliares.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker.Result
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import org.gipsybuho.recetasfamiliares.RecetasApplication
import retrofit2.HttpException

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val syncRepository = (applicationContext as RecetasApplication).container.syncRepository
        if (!inputData.getBoolean(ONLY_PENDING, false)) {
            return SyncWorkerRunner.run(runAttemptCount) { syncRepository.pushThenPull() }
        }
        return SyncWorkerRunner.runPending(runAttemptCount, syncRepository::hasPending, syncRepository::pushThenPull)
    }

    companion object {
        private const val ONLY_PENDING = "only-pending"
        private const val PENDING_DELAY_SECONDS = 10L
        private const val PENDING_QUEUE = "sync-pending"

        /**
         * Sube lo guardado sin red en cuanto la haya, aunque la aplicación esté cerrada. Con red, la
         * pantalla lo sube antes de que pase la espera y este trabajo no hace ninguna llamada.
         *
         * Sustituye a la subida que esté esperando, para no heredar su espera ni alargar la cola. Solo se
         * pone detrás de la que esté en marcha, que pudo leer lo pendiente antes de esta edición.
         */
        suspend fun enqueuePending(workManager: WorkManager) {
            val queue = workManager.getWorkInfosForUniqueWorkFlow(PENDING_QUEUE).first()
            val running = queue.any { it.state == WorkInfo.State.RUNNING }
            if (running && queue.any { it.state == WorkInfo.State.BLOCKED }) return
            workManager.enqueueUniqueWork(
                PENDING_QUEUE,
                if (running) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE,
                pendingRequest()
            )
        }

        fun cancelPending(workManager: WorkManager) {
            workManager.cancelUniqueWork(PENDING_QUEUE)
        }

        private fun pendingRequest(): OneTimeWorkRequest = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(PENDING_DELAY_SECONDS, TimeUnit.SECONDS)
            .setInputData(workDataOf(ONLY_PENDING to true))
            .build()
    }
}

internal object SyncWorkerRunner {
    /**
     * WorkManager dobla la espera en cada intento, hasta 5 horas, también en el trabajo periódico. Tras
     * 5 reintentos (unos 15 minutos) se deja: el periódico vuelve a su ritmo de 30 minutos y sube lo que quede.
     */
    private const val MAX_RETRIES = 5

    /**
     * Sin sesión o sin permiso no insiste: queda para el trabajo periódico. Al dejarlo devuelve success
     * porque failure haría fallar también a la subida que espera detrás, quizá de otra familia.
     */
    suspend fun runPending(attempt: Int, hasPending: suspend () -> Boolean, pushThenPull: suspend () -> Unit): Result {
        return try {
            if (!hasPending()) return Result.success()
            pushThenPull()
            // Lo editado durante la subida, o un segundo conflicto seguido, sigue pendiente
            if (hasPending()) retryOrLeave(attempt) else Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code() == 401 || e.code() == 403) Result.success() else retryOrLeave(attempt)
        } catch (_: Exception) {
            retryOrLeave(attempt)
        }
    }

    suspend fun run(attempt: Int, pushThenPull: suspend () -> Unit): Result {
        return try {
            pushThenPull()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            retryOrLeave(attempt)
        }
    }

    private fun retryOrLeave(attempt: Int): Result = if (attempt < MAX_RETRIES) Result.retry() else Result.success()
}
