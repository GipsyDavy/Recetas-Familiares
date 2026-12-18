package org.gipsybuho.recetasfamiliares.core

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Antes de la versión 4, las listas copiadas del servidor llegaban con syncVersion 0, que ahora
 * significa «creada aquí y sin subir». Sin esta migración se subirían sin versión base y podrían
 * pisar o resucitar lo que otro dispositivo cambió.
 */
@RunWith(RobolectricTestRunner::class)
class ShoppingVersionMigrationTest {

    @Test
    fun `las listas y productos con version 0 pasan a 1 y se olvidan los cursores`() {
        val db = openDatabase()
        db.execSQL("INSERT INTO shopping_lists (id, syncVersion) VALUES ('l-legacy', 0), ('l-edit', -3), ('l-ok', 4)")
        db.execSQL("INSERT INTO shopping_list_items (id, syncVersion) VALUES ('i-legacy', 0), ('i-ok', 2)")
        var cursorsCleared = 0

        AppContainer.migration3To4 { cursorsCleared++ }.migrate(db)

        assertEquals(mapOf("l-legacy" to 1L, "l-edit" to -3L, "l-ok" to 4L), versions(db, "shopping_lists"))
        assertEquals(mapOf("i-legacy" to 1L, "i-ok" to 2L), versions(db, "shopping_list_items"))
        assertEquals(1, cursorsCleared)
    }

    private fun openDatabase(): SupportSQLiteDatabase {
        val config = SupportSQLiteOpenHelper.Configuration.builder(ApplicationProvider.getApplicationContext())
            .name(null)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE shopping_lists (id TEXT PRIMARY KEY NOT NULL, syncVersion INTEGER NOT NULL)")
                    db.execSQL("CREATE TABLE shopping_list_items (id TEXT PRIMARY KEY NOT NULL, syncVersion INTEGER NOT NULL)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        return FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase
    }

    private fun versions(db: SupportSQLiteDatabase, table: String): Map<String, Long> =
        db.query("SELECT id, syncVersion FROM $table").use { cursor ->
            buildMap { while (cursor.moveToNext()) put(cursor.getString(0), cursor.getLong(1)) }
        }
}
