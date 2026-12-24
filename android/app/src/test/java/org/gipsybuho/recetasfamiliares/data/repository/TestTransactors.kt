package org.gipsybuho.recetasfamiliares.data.repository

import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.sync.Mutex
import org.gipsybuho.recetasfamiliares.core.SessionStore

/** Con la sesión de user-1 abierta. Cada prueba dice lo demás. */
internal fun openSessionStore(): SessionStore = mockk {
    every { session } returns "sesión"
    every { cacheReplacement } returns Mutex()
    every { userId } returns "user-1"
    every { cacheGeneration } returns 0
}

/** Ejecuta el bloque tal cual: para pruebas que no miran la atomicidad. */
internal object PassThroughTransactor : Transactor {
    override suspend fun <R> run(block: suspend () -> R): R = block()
}

/** Indica si el código corre dentro de una transacción, para comprobar qué lecturas y escrituras van juntas. */
internal class RecordingTransactor : Transactor {
    var inTransaction = false
        private set

    override suspend fun <R> run(block: suspend () -> R): R {
        inTransaction = true
        try {
            return block()
        } finally {
            inTransaction = false
        }
    }
}
