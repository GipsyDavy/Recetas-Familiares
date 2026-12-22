package org.gipsybuho.recetasfamiliares.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker.Result
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import org.gipsybuho.recetasfamiliares.RecetasApplication
import retrofit2.HttpException

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val syncRepository = (applicationContext as RecetasApplication).container.syncRepository
        if (!inputData.getBoolean(ONLY_PENDING, false)) {
            return SyncWorkerRunner.run { syncRepository.pushThenPull() }
        }
        return SyncWorkerRunner.runPending(syncRepository::hasPending, syncRepository::pushThenPull)
    }

    companion object {
        private const val ONLY_PENDING = "only-pending"
        private const val PENDING_DELAY_SECONDS = 10L

        /**
         * Sube lo guardado sin red en cuanto la haya, aunque la aplicación esté cerrada. Con red, la
         * pantalla lo sube antes de que pase la espera y este trabajo no hace ninguna llamada.
         */
        fun pendingRequest(): OneTimeWorkRequest = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(PENDING_DELAY_SECONDS, TimeUnit.SECONDS)
            .setInputData(workDataOf(ONLY_PENDING to true))
            .build()
    }
}

internal object SyncWorkerRunner {
    /** Sin sesión o sin permiso no insiste: queda para el trabajo periódico. */
    suspend fun runPending(hasPending: suspend () -> Boolean, pushThenPull: suspend () -> Unit): Result {
        return try {
            if (!hasPending()) return Result.success()
            pushThenPull()
            // Lo editado durante la subida, o un segundo conflicto seguido, sigue pendiente
            if (hasPending()) Result.retry() else Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code() == 401 || e.code() == 403) Result.failure() else Result.retry()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    suspend fun run(pushThenPull: suspend () -> Unit): Result {
        return try {
            pushThenPull()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
