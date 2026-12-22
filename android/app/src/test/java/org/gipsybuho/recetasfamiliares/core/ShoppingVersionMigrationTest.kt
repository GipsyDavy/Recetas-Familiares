package org.gipsybuho.recetasfamiliares.core

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.gipsybuho.recetasfamiliares.data.repository.LEGACY_SYNC_VERSION
import org.gipsybuho.recetasfamiliares.data.repository.UNRESOLVED_SYNC_VERSION
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Antes de la versión 4, las listas copiadas del servidor llegaban con syncVersion 0, que ahora
 * significa «creada aquí y sin subir». No se sabe qué versión tienen en el servidor: se marcan como
 * copias antiguas, sin inventar una versión base ni olvidar el avance del resto de secciones.
 */
@RunWith(RobolectricTestRunner::class)
class ShoppingVersionMigrationTest {

    @Test
    fun `las listas y productos con version 0 pasan a copia antigua y lo demas no cambia`() {
        val db = openDatabase()
        db.execSQL("INSERT INTO shopping_lists (id, syncVersion) VALUES ('l-legacy', 0), ('l-edit', -3), ('l-ok', 4)")
        db.execSQL("INSERT INTO shopping_list_items (id, syncVersion) VALUES ('i-legacy', 0), ('i-ok', 2)")

        AppContainer.MIGRATION_3_4.migrate(db)

        assertEquals(mapOf("l-legacy" to LEGACY_SYNC_VERSION, "l-edit" to -3L, "l-ok" to 4L), versions(db, "shopping_lists"))
        assertEquals(mapOf("i-legacy" to LEGACY_SYNC_VERSION, "i-ok" to 2L), versions(db, "shopping_list_items"))
    }

    /** Allí un 0 puede ser una copia, una edición o un alta sin subir: lo decide la primera sincronización. */
    @Test
    fun `en el resto de tablas la version 0 queda sin resolver`() {
        val db = openDatabase()
        OTHER_TABLES.forEach { db.execSQL("INSERT INTO $it (id, syncVersion) VALUES ('zero', 0), ('edit', -3), ('ok', 4)") }

        AppContainer.MIGRATION_3_4.migrate(db)

        OTHER_TABLES.forEach {
            assertEquals(it, mapOf("zero" to UNRESOLVED_SYNC_VERSION, "edit" to -3L, "ok" to 4L), versions(db, it))
        }
    }

    private fun openDatabase(): SupportSQLiteDatabase {
        val config = SupportSQLiteOpenHelper.Configuration.builder(ApplicationProvider.getApplicationContext())
            .name(null)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    (OTHER_TABLES + listOf("shopping_lists", "shopping_list_items")).forEach {
                        db.execSQL("CREATE TABLE $it (id TEXT PRIMARY KEY NOT NULL, syncVersion INTEGER NOT NULL)")
                    }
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

    private companion object {
        val OTHER_TABLES =
            listOf("recipes", "recipe_ingredients", "recipe_steps", "stock_items", "favorite_recipes", "family_notes")
    }
}
