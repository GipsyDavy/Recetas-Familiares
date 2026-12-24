package org.gipsybuho.recetasfamiliares.data.local

import android.database.sqlite.SQLiteException
import androidx.room.RoomDatabase

/**
 * Vacía Room. Si lanza, no se ha borrado nada: clearAllTables borra en una transacción, pero después compacta el archivo, y
 * eso puede fallar (disco lleno) con todo ya borrado.
 */
internal fun RoomDatabase.wipe() = try {
    clearAllTables()
} catch (e: SQLiteException) {
    if (hasRows()) throw e else Unit
}

private fun RoomDatabase.hasRows(): Boolean = query(
    "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT IN ('android_metadata', 'room_master_table') AND name NOT LIKE 'sqlite_%'",
    null
).use { tables ->
    generateSequence { if (tables.moveToNext()) tables.getString(0) else null }
        .any { table -> query("SELECT 1 FROM `$table` LIMIT 1", null).use { it.moveToFirst() } }
}
