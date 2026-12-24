package org.gipsybuho.recetasfamiliares.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RecipeDao {
    @Query("SELECT * FROM recipes WHERE familyId = :familyId AND deleted = 0 ORDER BY updatedAt DESC")
    fun observeRecipes(familyId: String): Flow<List<RecipeEntity>>

    @Query("SELECT * FROM recipes WHERE id = :id AND familyId = :familyId LIMIT 1")
    fun observeRecipe(id: String, familyId: String): Flow<RecipeEntity?>

    @Query("SELECT * FROM recipes WHERE familyId = :familyId AND deleted = 0 ORDER BY updatedAt DESC")
    suspend fun findAll(familyId: String): List<RecipeEntity>

    @Query("SELECT * FROM recipes WHERE familyId = :familyId AND syncVersion <= 0 AND deleted = 0")
    suspend fun findPendingCreate(familyId: String): List<RecipeEntity>

    @Query("SELECT * FROM recipes WHERE familyId = :familyId AND syncVersion <= 0 AND deleted = 1")
    suspend fun findPendingDelete(familyId: String): List<RecipeEntity>

    @Query("SELECT * FROM recipes WHERE id = :id AND familyId = :familyId AND deleted = 0 LIMIT 1")
    suspend fun findByIdForFamily(id: String, familyId: String): RecipeEntity?

    /** Estado local actual de lo que se subió: ver reconcileAcks. */
    @Query("SELECT * FROM recipes WHERE id IN (:ids)")
    suspend fun findByIds(ids: List<String>): List<RecipeEntity>

    /** Borrados de algo que nunca llegó al servidor: no contesta por ellos y volverían a subir siempre. */
    @Query("DELETE FROM recipes WHERE id IN (:ids) AND deleted = 1 AND syncVersion = 0")
    suspend fun forgetUnsentDeletes(ids: List<String>)

    @Upsert
    suspend fun upsertAll(recipes: List<RecipeEntity>)
}

@Dao
interface RecipeIngredientDao {
    @Query("""
        SELECT ri.* FROM recipe_ingredients ri
        INNER JOIN recipes r ON r.id = ri.recipeId
        WHERE ri.recipeId = :recipeId AND r.familyId = :familyId AND ri.deleted = 0
        ORDER BY ri.position ASC, ri.id ASC
    """)
    fun observeIngredients(recipeId: String, familyId: String): Flow<List<RecipeIngredientEntity>>

    @Query("SELECT * FROM recipe_ingredients WHERE recipeId IN (:recipeIds) AND deleted = 0 ORDER BY position ASC, id ASC")
    suspend fun findByRecipeIds(recipeIds: List<String>): List<RecipeIngredientEntity>

    @Query("""
        SELECT ri.* FROM recipe_ingredients ri
        INNER JOIN recipes r ON r.id = ri.recipeId
        WHERE r.familyId = :familyId AND r.deleted = 0 AND ri.deleted = 0
    """)
    fun observeAllIngredients(familyId: String): Flow<List<RecipeIngredientEntity>>

    /** Al borrar una receta el servidor borra su contenido: solo se sube el de las demás. */
    @Query("""
        SELECT ri.* FROM recipe_ingredients ri
        INNER JOIN recipes r ON r.id = ri.recipeId
        WHERE r.familyId = :familyId AND r.deleted = 0 AND ri.syncVersion <= 0
    """)
    suspend fun findPending(familyId: String): List<RecipeIngredientEntity>

    /** Lo pendiente frente a una descarga: también el de recetas borradas aquí, porque el servidor puede rechazar el borrado. */
    @Query("""
        SELECT ri.* FROM recipe_ingredients ri
        INNER JOIN recipes r ON r.id = ri.recipeId
        WHERE r.familyId = :familyId AND ri.syncVersion <= 0
    """)
    suspend fun findUnconfirmed(familyId: String): List<RecipeIngredientEntity>

    /** Estado local actual de lo que se subió: ver reconcileAcks. */
    @Query("SELECT * FROM recipe_ingredients WHERE id IN (:ids)")
    suspend fun findByIds(ids: List<String>): List<RecipeIngredientEntity>

    /** El servidor confirmó el borrado de la receta y, con ella, de su contenido: lo que nunca subió se olvida. */
    @Query("DELETE FROM recipe_ingredients WHERE recipeId = :recipeId AND syncVersion = 0")
    suspend fun forgetUnsentOfRecipe(recipeId: String)

    @Query("UPDATE recipe_ingredients SET deleted = 1, syncVersion = ABS(syncVersion) WHERE recipeId = :recipeId")
    suspend fun markDeletedWithRecipe(recipeId: String)

    /** Borrados de algo que nunca llegó al servidor: no contesta por ellos y volverían a subir siempre. */
    @Query("DELETE FROM recipe_ingredients WHERE id IN (:ids) AND deleted = 1 AND syncVersion = 0")
    suspend fun forgetUnsentDeletes(ids: List<String>)

    @Upsert
    suspend fun upsertAll(ingredients: List<RecipeIngredientEntity>)
}

@Dao
interface RecipeStepDao {
    @Query("""
        SELECT rs.* FROM recipe_steps rs
        INNER JOIN recipes r ON r.id = rs.recipeId
        WHERE rs.recipeId = :recipeId AND r.familyId = :familyId AND rs.deleted = 0
        ORDER BY rs.position ASC, rs.id ASC
    """)
    fun observeSteps(recipeId: String, familyId: String): Flow<List<RecipeStepEntity>>

    @Query("SELECT * FROM recipe_steps WHERE recipeId IN (:recipeIds) AND deleted = 0 ORDER BY position ASC, id ASC")
    suspend fun findByRecipeIds(recipeIds: List<String>): List<RecipeStepEntity>

    /** Al borrar una receta el servidor borra su contenido: solo se sube el de las demás. */
    @Query("""
        SELECT rs.* FROM recipe_steps rs
        INNER JOIN recipes r ON r.id = rs.recipeId
        WHERE r.familyId = :familyId AND r.deleted = 0 AND rs.syncVersion <= 0
    """)
    suspend fun findPending(familyId: String): List<RecipeStepEntity>

    /** Lo pendiente frente a una descarga: también el de recetas borradas aquí, porque el servidor puede rechazar el borrado. */
    @Query("""
        SELECT rs.* FROM recipe_steps rs
        INNER JOIN recipes r ON r.id = rs.recipeId
        WHERE r.familyId = :familyId AND rs.syncVersion <= 0
    """)
    suspend fun findUnconfirmed(familyId: String): List<RecipeStepEntity>

    /** Estado local actual de lo que se subió: ver reconcileAcks. */
    @Query("SELECT * FROM recipe_steps WHERE id IN (:ids)")
    suspend fun findByIds(ids: List<String>): List<RecipeStepEntity>

    /** El servidor confirmó el borrado de la receta y, con ella, de su contenido: lo que nunca subió se olvida. */
    @Query("DELETE FROM recipe_steps WHERE recipeId = :recipeId AND syncVersion = 0")
    suspend fun forgetUnsentOfRecipe(recipeId: String)

    @Query("UPDATE recipe_steps SET deleted = 1, syncVersion = ABS(syncVersion) WHERE recipeId = :recipeId")
    suspend fun markDeletedWithRecipe(recipeId: String)

    /** Borrados de algo que nunca llegó al servidor: no contesta por ellos y volverían a subir siempre. */
    @Query("DELETE FROM recipe_steps WHERE id IN (:ids) AND deleted = 1 AND syncVersion = 0")
    suspend fun forgetUnsentDeletes(ids: List<String>)

    @Upsert
    suspend fun upsertAll(steps: List<RecipeStepEntity>)
}

@Dao
interface StockDao {
    @Query("SELECT * FROM stock_items WHERE familyId = :familyId AND deleted = 0 ORDER BY name COLLATE NOCASE")
    fun observeStock(familyId: String): Flow<List<StockItemEntity>>

    @Query("SELECT * FROM stock_items WHERE familyId = :familyId AND syncVersion <= 0 AND deleted = 0")
    suspend fun findPendingCreate(familyId: String): List<StockItemEntity>

    @Query("SELECT * FROM stock_items WHERE familyId = :familyId AND syncVersion <= 0 AND deleted = 1")
    suspend fun findPendingDelete(familyId: String): List<StockItemEntity>

    /** Estado local actual de lo que se subió: ver reconcileAcks. */
    @Query("SELECT * FROM stock_items WHERE id IN (:ids)")
    suspend fun findByIds(ids: List<String>): List<StockItemEntity>

    /** Borrados de algo que nunca llegó al servidor: no contesta por ellos y volverían a subir siempre. */
    @Query("DELETE FROM stock_items WHERE id IN (:ids) AND deleted = 1 AND syncVersion = 0")
    suspend fun forgetUnsentDeletes(ids: List<String>)

    @Query("SELECT * FROM stock_items WHERE familyId = :familyId AND deleted = 0 AND expiresAt IS NOT NULL")
    suspend fun findExpiringItems(familyId: String): List<StockItemEntity>

    @Query("""
        SELECT * FROM stock_items WHERE familyId = :familyId AND deleted = 0 AND (
            (expiresAt IS NOT NULL AND expiresAt <= :threshold)
            OR (lowStockThreshold IS NOT NULL AND quantity IS NOT NULL AND quantity <= lowStockThreshold)
        )
    """)
    suspend fun findCriticalItems(threshold: String, familyId: String): List<StockItemEntity>

    @Upsert
    suspend fun upsertAll(items: List<StockItemEntity>)
}

@Dao
interface MenuItemDao {
    @Query("SELECT * FROM menu_items WHERE familyId = :familyId AND deleted = 0 ORDER BY plannedDate ASC")
    fun observeMenuItems(familyId: String): Flow<List<MenuItemEntity>>

    @Query("SELECT * FROM menu_items WHERE familyId = :familyId AND plannedDate >= :weekStart AND deleted = 0 ORDER BY plannedDate ASC")
    fun observeMenuItemsFrom(weekStart: String, familyId: String): Flow<List<MenuItemEntity>>

    @Upsert
    suspend fun upsertAll(items: List<MenuItemEntity>)
}

@Dao
interface ShoppingListDao {
    @Query("SELECT * FROM shopping_lists WHERE familyId = :familyId AND deleted = 0 ORDER BY updatedAt DESC")
    fun observeShoppingLists(familyId: String): Flow<List<ShoppingListEntity>>

    @Query("SELECT * FROM shopping_lists WHERE id = :id AND familyId = :familyId AND deleted = 0 LIMIT 1")
    suspend fun findByIdForFamily(id: String, familyId: String): ShoppingListEntity?

    @Query("SELECT * FROM shopping_lists WHERE familyId = :familyId AND syncVersion <= 0 AND deleted = 0")
    suspend fun findPendingUpsert(familyId: String): List<ShoppingListEntity>

    /** Con versión 0: quizá llegó al servidor con la respuesta perdida, así que el borrado también sube. */
    @Query("SELECT * FROM shopping_lists WHERE familyId = :familyId AND syncVersion <= 0 AND deleted = 1")
    suspend fun findPendingDelete(familyId: String): List<ShoppingListEntity>

    @Query("SELECT id FROM shopping_lists WHERE familyId = :familyId AND syncVersion <= 0")
    suspend fun findPendingIds(familyId: String): List<String>

    /** Estado local actual de lo que se subió, para no pisarlo con el ACK si cambió entretanto. */
    @Query("SELECT * FROM shopping_lists WHERE id IN (:ids)")
    suspend fun findByIds(ids: List<String>): List<ShoppingListEntity>

    @Query("DELETE FROM shopping_lists WHERE id = :id")
    suspend fun deleteById(id: String)

    @Upsert
    suspend fun upsertAll(lists: List<ShoppingListEntity>)
}

@Dao
interface ShoppingListItemDao {
    @Query("""
        SELECT sli.* FROM shopping_list_items sli
        INNER JOIN shopping_lists sl ON sl.id = sli.shoppingListId
        WHERE sli.shoppingListId = :shoppingListId AND sl.familyId = :familyId AND sli.deleted = 0
        ORDER BY sli.position ASC, sli.id ASC
    """)
    fun observeItems(shoppingListId: String, familyId: String): Flow<List<ShoppingListItemEntity>>

    /** Sin productos de listas borradas: el servidor rechazaría el lote entero (400). */
    @Query("""
        SELECT sli.* FROM shopping_list_items sli
        INNER JOIN shopping_lists sl ON sl.id = sli.shoppingListId
        WHERE sl.familyId = :familyId AND sl.deleted = 0 AND sli.syncVersion <= 0 AND sli.deleted = 0
    """)
    suspend fun findPendingUpsert(familyId: String): List<ShoppingListItemEntity>

    /** Tampoco de listas borradas: el servidor ya los borra en cascada y con versión vieja darían 409. */
    @Query("""
        SELECT sli.* FROM shopping_list_items sli
        INNER JOIN shopping_lists sl ON sl.id = sli.shoppingListId
        WHERE sl.familyId = :familyId AND sl.deleted = 0 AND sli.syncVersion <= 0 AND sli.deleted = 1
    """)
    suspend fun findPendingDelete(familyId: String): List<ShoppingListItemEntity>

    /** Productos vivos de listas vivas de la familia: fuente del historial de sugerencias. */
    @Query("""
        SELECT sli.* FROM shopping_list_items sli
        INNER JOIN shopping_lists sl ON sl.id = sli.shoppingListId
        WHERE sl.familyId = :familyId AND sl.deleted = 0 AND sli.deleted = 0
    """)
    fun observeHistory(familyId: String): Flow<List<ShoppingListItemEntity>>

    @Query("SELECT * FROM shopping_list_items WHERE shoppingListId = :shoppingListId")
    suspend fun findByList(shoppingListId: String): List<ShoppingListItemEntity>

    @Query("SELECT * FROM shopping_list_items WHERE id IN (:ids)")
    suspend fun findByIds(ids: List<String>): List<ShoppingListItemEntity>

    @Query("SELECT MAX(position) FROM shopping_list_items WHERE shoppingListId = :shoppingListId AND deleted = 0")
    suspend fun maxPosition(shoppingListId: String): Int?

    @Query("DELETE FROM shopping_list_items WHERE shoppingListId = :shoppingListId")
    suspend fun deleteByListId(shoppingListId: String)

    @Query("DELETE FROM shopping_list_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("""
        SELECT sli.id FROM shopping_list_items sli
        INNER JOIN shopping_lists sl ON sl.id = sli.shoppingListId
        WHERE sl.familyId = :familyId AND sli.syncVersion <= 0
    """)
    suspend fun findPendingIds(familyId: String): List<String>

    @Query("""
        SELECT EXISTS(
            SELECT 1 FROM shopping_list_items sli
            INNER JOIN shopping_lists sl ON sl.id = sli.shoppingListId
            WHERE sli.id = :itemId AND sl.familyId = :familyId AND sl.deleted = 0
        )
    """)
    suspend fun belongsToFamily(itemId: String, familyId: String): Boolean

    @Upsert
    suspend fun upsertAll(items: List<ShoppingListItemEntity>)
}

@Dao
interface FavoriteRecipeDao {
    @Query("SELECT * FROM favorite_recipes WHERE familyId = :familyId AND deleted = 0 ORDER BY updatedAt DESC")
    fun observeFavorites(familyId: String): Flow<List<FavoriteRecipeEntity>>

    /** Puede haber dos hasta la siguiente subida: el creado aquí sin red y el que ya tenía el servidor. */
    @Query("SELECT * FROM favorite_recipes WHERE familyId = :familyId AND recipeId = :recipeId AND deleted = 0")
    suspend fun findAllByRecipeId(recipeId: String, familyId: String): List<FavoriteRecipeEntity>

    /** Los que se quitaron y el servidor conoce. */
    @Query("SELECT * FROM favorite_recipes WHERE familyId = :familyId AND recipeId = :recipeId AND deleted = 1 AND syncVersion <> 0")
    suspend fun findRemoved(recipeId: String, familyId: String): List<FavoriteRecipeEntity>

    @Query("SELECT * FROM favorite_recipes WHERE familyId = :familyId AND syncVersion <= 0 AND deleted = 0")
    suspend fun findPendingCreate(familyId: String): List<FavoriteRecipeEntity>

    @Query("SELECT * FROM favorite_recipes WHERE familyId = :familyId AND syncVersion <= 0 AND deleted = 1")
    suspend fun findPendingDelete(familyId: String): List<FavoriteRecipeEntity>

    /** Estado local actual de lo que se subió: ver reconcileAcks. */
    @Query("SELECT * FROM favorite_recipes WHERE id IN (:ids)")
    suspend fun findByIds(ids: List<String>): List<FavoriteRecipeEntity>

    /** Borrados de algo que nunca llegó al servidor: no contesta por ellos y volverían a subir siempre. */
    @Query("DELETE FROM favorite_recipes WHERE id IN (:ids) AND deleted = 1 AND syncVersion = 0")
    suspend fun forgetUnsentDeletes(ids: List<String>)

    @Upsert
    suspend fun upsertAll(favorites: List<FavoriteRecipeEntity>)
}

@Dao
interface FamilyNoteDao {
    @Query("SELECT * FROM family_notes WHERE familyId = :familyId AND deleted = 0 ORDER BY pinned DESC, updatedAt DESC")
    fun observeNotes(familyId: String): Flow<List<FamilyNoteEntity>>

    @Query("SELECT * FROM family_notes WHERE familyId = :familyId AND syncVersion <= 0 AND deleted = 0")
    suspend fun findPendingCreate(familyId: String): List<FamilyNoteEntity>

    @Query("SELECT * FROM family_notes WHERE familyId = :familyId AND syncVersion <= 0 AND deleted = 1")
    suspend fun findPendingDelete(familyId: String): List<FamilyNoteEntity>

    /** Estado local actual de lo que se subió: ver reconcileAcks. */
    @Query("SELECT * FROM family_notes WHERE id IN (:ids)")
    suspend fun findByIds(ids: List<String>): List<FamilyNoteEntity>

    /** Borrados de algo que nunca llegó al servidor: no contesta por ellos y volverían a subir siempre. */
    @Query("DELETE FROM family_notes WHERE id IN (:ids) AND deleted = 1 AND syncVersion = 0")
    suspend fun forgetUnsentDeletes(ids: List<String>)

    /** Solo si el servidor confirmó el borrado: el que espera para subir puede no valer. */
    @Query("""
        UPDATE family_notes SET recipeId = NULL, recipeTitle = NULL
        WHERE familyId = :familyId AND syncVersion <= 0 AND recipeId IN (SELECT id FROM recipes WHERE deleted = 1 AND syncVersion > 0)
    """)
    suspend fun detachFromDeletedRecipes(familyId: String)

    @Upsert
    suspend fun upsertAll(notes: List<FamilyNoteEntity>)
}

@Dao
interface RecipePhotoDao {
    @Query("""
        SELECT rp.* FROM recipe_photos rp
        INNER JOIN recipes r ON r.id = rp.recipeId
        WHERE rp.recipeId = :recipeId AND r.familyId = :familyId AND rp.deleted = 0
        ORDER BY rp.position ASC, rp.id ASC
    """)
    fun observePhotos(recipeId: String, familyId: String): Flow<List<RecipePhotoEntity>>

    @Query("""
        SELECT rp.* FROM recipe_photos rp
        INNER JOIN recipes r ON r.id = rp.recipeId
        WHERE rp.recipeId = :recipeId AND r.familyId = :familyId AND rp.deleted = 0
        ORDER BY rp.position ASC, rp.id ASC LIMIT 1
    """)
    suspend fun findFirstByRecipeId(recipeId: String, familyId: String): RecipePhotoEntity?

    @Query("""
        SELECT rp.* FROM recipe_photos rp
        INNER JOIN recipes r ON r.id = rp.recipeId
        WHERE r.familyId = :familyId AND rp.deleted = 0 AND r.deleted = 0
        ORDER BY rp.recipeId ASC, rp.position ASC, rp.id ASC
    """)
    fun observeCovers(familyId: String): Flow<List<RecipePhotoEntity>>

    @Upsert
    suspend fun upsertAll(photos: List<RecipePhotoEntity>)
}

/** Una fila sin subir. Cada edición cambia su fecha; sincronizar, no. */
data class PendingRow(val id: String, val updatedAt: String)

/** Lo que la siguiente sincronización tiene que subir: versión 0 (alta) o negativa (cambio o borrado). */
@Dao
interface PendingSyncDao {
    // Lo que contiene una receta o una lista borrada no se sube
    @Query("""
        SELECT id, updatedAt FROM recipes WHERE familyId = :familyId AND syncVersion <= 0
        UNION ALL SELECT id, updatedAt FROM stock_items WHERE familyId = :familyId AND syncVersion <= 0
        UNION ALL SELECT id, updatedAt FROM favorite_recipes WHERE familyId = :familyId AND syncVersion <= 0
        UNION ALL SELECT id, updatedAt FROM family_notes WHERE familyId = :familyId AND syncVersion <= 0
        UNION ALL SELECT id, updatedAt FROM shopping_lists WHERE familyId = :familyId AND syncVersion <= 0
        UNION ALL SELECT id, updatedAt FROM shopping_list_items WHERE syncVersion <= 0
            AND shoppingListId IN (SELECT id FROM shopping_lists WHERE familyId = :familyId AND deleted = 0)
        UNION ALL SELECT id, updatedAt FROM recipe_ingredients WHERE syncVersion <= 0
            AND recipeId IN (SELECT id FROM recipes WHERE familyId = :familyId AND deleted = 0)
        UNION ALL SELECT id, updatedAt FROM recipe_steps WHERE syncVersion <= 0
            AND recipeId IN (SELECT id FROM recipes WHERE familyId = :familyId AND deleted = 0)
    """)
    fun observePending(familyId: String): Flow<List<PendingRow>>

    /** Lo mismo en cualquier familia: sin sesión no se sabe cuál era la activa. */
    @Query("""
        SELECT EXISTS(
            SELECT 1 FROM recipes WHERE syncVersion <= 0
            UNION ALL SELECT 1 FROM stock_items WHERE syncVersion <= 0
            UNION ALL SELECT 1 FROM favorite_recipes WHERE syncVersion <= 0
            UNION ALL SELECT 1 FROM family_notes WHERE syncVersion <= 0
            UNION ALL SELECT 1 FROM shopping_lists WHERE syncVersion <= 0
            UNION ALL SELECT 1 FROM shopping_list_items WHERE syncVersion <= 0
                AND shoppingListId IN (SELECT id FROM shopping_lists WHERE deleted = 0)
            UNION ALL SELECT 1 FROM recipe_ingredients WHERE syncVersion <= 0
                AND recipeId IN (SELECT id FROM recipes WHERE deleted = 0)
            UNION ALL SELECT 1 FROM recipe_steps WHERE syncVersion <= 0
                AND recipeId IN (SELECT id FROM recipes WHERE deleted = 0)
        )
    """)
    suspend fun hasAny(): Boolean
}

/** Avisos que la persona aún no ha visto: ver [DiscardedChangeEntity]. */
@Dao
interface DiscardedChangeDao {
    @Query("SELECT * FROM discarded_changes WHERE familyId = :familyId ORDER BY rowid")
    fun observe(familyId: String): Flow<List<DiscardedChangeEntity>>

    @Upsert
    suspend fun upsertAll(changes: List<DiscardedChangeEntity>)

    @Query("SELECT * FROM discarded_changes WHERE id = :id")
    suspend fun findById(id: String): DiscardedChangeEntity?

    /** Los de los productos de una lista, que guarda todo lo que se quitó de ella: pasar aquí sus identificadores no tendría tope. */
    @Query("SELECT * FROM discarded_changes WHERE id IN (SELECT id FROM shopping_list_items WHERE shoppingListId = :listId)")
    suspend fun findByItemsOf(listId: String): List<DiscardedChangeEntity>

    /** Por la vez que se avisó y no por lo avisado: puede haber llegado entretanto otro de lo mismo. */
    @Transaction
    suspend fun forget(occurrences: List<String>) = occurrences.chunked(MAX_QUERY_PARAMETERS).forEach { forgetChunk(it) }

    @Query("DELETE FROM discarded_changes WHERE occurrence IN (:occurrences)")
    suspend fun forgetChunk(occurrences: List<String>)

    private companion object {
        /** El tope de SQLite hasta Android 11. */
        const val MAX_QUERY_PARAMETERS = 999
    }
}

/** Cambios enviados cuya respuesta no ha llegado: ver [SentChangeEntity]. */
@Dao
interface SentChangeDao {
    /** Devuelve -1 por cada uno que ya estaba. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(changes: List<SentChangeEntity>): List<Long>

    @Delete
    suspend fun forget(changes: List<SentChangeEntity>)

    @Query("SELECT * FROM sent_changes WHERE familyId = :familyId")
    suspend fun findAll(familyId: String): List<SentChangeEntity>

    /** Los de filas que ya no tienen nada pendiente: otra persona podría escribir después lo mismo. */
    @Query("""
        DELETE FROM sent_changes WHERE familyId = :familyId AND id NOT IN (
            SELECT id FROM recipes WHERE syncVersion < 0
            UNION ALL SELECT id FROM recipe_ingredients WHERE syncVersion < 0
            UNION ALL SELECT id FROM recipe_steps WHERE syncVersion < 0
            UNION ALL SELECT id FROM stock_items WHERE syncVersion < 0
            UNION ALL SELECT id FROM favorite_recipes WHERE syncVersion <= 0
            UNION ALL SELECT id FROM family_notes WHERE syncVersion < 0
            UNION ALL SELECT id FROM shopping_lists WHERE syncVersion < 0
            UNION ALL SELECT id FROM shopping_list_items WHERE syncVersion < 0
        )
    """)
    suspend fun forgetSettled(familyId: String)
}

/** Filas que la migración desde la 1.4.1 dejó sin resolver: ver MIGRATION_3_4. */
@Dao
interface LegacyCopyDao {
    @Query("""
        SELECT EXISTS(SELECT 1 FROM recipes WHERE familyId = :familyId AND syncVersion = :version)
            OR EXISTS(SELECT 1 FROM stock_items WHERE familyId = :familyId AND syncVersion = :version)
            OR EXISTS(SELECT 1 FROM favorite_recipes WHERE familyId = :familyId AND syncVersion = :version)
            OR EXISTS(SELECT 1 FROM family_notes WHERE familyId = :familyId AND syncVersion = :version)
            OR EXISTS(SELECT 1 FROM recipe_ingredients WHERE syncVersion = :version AND recipeId IN (SELECT id FROM recipes WHERE familyId = :familyId))
            OR EXISTS(SELECT 1 FROM recipe_steps WHERE syncVersion = :version AND recipeId IN (SELECT id FROM recipes WHERE familyId = :familyId))
    """)
    suspend fun exist(familyId: String, version: Long): Boolean

    /** El servidor no las tiene: lo borrado se olvida y el resto son altas sin subir (versión 0). */
    @Transaction
    suspend fun settleUnknownToServer(familyId: String, version: Long) {
        forgetRecipes(familyId, version)
        forgetStock(familyId, version)
        forgetFavorites(familyId, version)
        forgetNotes(familyId, version)
        settleIngredients(familyId, version)
        settleSteps(familyId, version)
        settleRecipes(familyId, version)
        settleStock(familyId, version)
        settleFavorites(familyId, version)
        settleNotes(familyId, version)
    }

    @Query("DELETE FROM recipes WHERE familyId = :familyId AND syncVersion = :version AND deleted = 1")
    suspend fun forgetRecipes(familyId: String, version: Long)

    @Query("DELETE FROM stock_items WHERE familyId = :familyId AND syncVersion = :version AND deleted = 1")
    suspend fun forgetStock(familyId: String, version: Long)

    @Query("DELETE FROM favorite_recipes WHERE familyId = :familyId AND syncVersion = :version AND deleted = 1")
    suspend fun forgetFavorites(familyId: String, version: Long)

    @Query("DELETE FROM family_notes WHERE familyId = :familyId AND syncVersion = :version AND deleted = 1")
    suspend fun forgetNotes(familyId: String, version: Long)

    @Query("UPDATE recipes SET syncVersion = 0 WHERE familyId = :familyId AND syncVersion = :version")
    suspend fun settleRecipes(familyId: String, version: Long)

    @Query("UPDATE stock_items SET syncVersion = 0 WHERE familyId = :familyId AND syncVersion = :version")
    suspend fun settleStock(familyId: String, version: Long)

    @Query("UPDATE favorite_recipes SET syncVersion = 0 WHERE familyId = :familyId AND syncVersion = :version")
    suspend fun settleFavorites(familyId: String, version: Long)

    @Query("UPDATE family_notes SET syncVersion = 0 WHERE familyId = :familyId AND syncVersion = :version")
    suspend fun settleNotes(familyId: String, version: Long)

    @Query("UPDATE recipe_ingredients SET syncVersion = 0 WHERE syncVersion = :version AND recipeId IN (SELECT id FROM recipes WHERE familyId = :familyId)")
    suspend fun settleIngredients(familyId: String, version: Long)

    @Query("UPDATE recipe_steps SET syncVersion = 0 WHERE syncVersion = :version AND recipeId IN (SELECT id FROM recipes WHERE familyId = :familyId)")
    suspend fun settleSteps(familyId: String, version: Long)
}
