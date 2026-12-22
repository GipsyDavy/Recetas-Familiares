package org.gipsybuho.recetasfamiliares.data.repository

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
