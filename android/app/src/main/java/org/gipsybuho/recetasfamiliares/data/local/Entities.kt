package org.gipsybuho.recetasfamiliares.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Lo común a las filas que se pueden cambiar sin red. */
interface SyncRow {
    val id: String
    val createdAt: String
    val updatedAt: String
    val syncVersion: Long
    val deleted: Boolean
}

@Entity(tableName = "recipes")
data class RecipeEntity(
    @PrimaryKey override val id: String,
    val familyId: String,
    val title: String,
    val description: String?,
    val servings: Int?,
    val prepMinutes: Int?,
    val cookMinutes: Int?,
    val difficulty: String?,
    override val createdAt: String,
    override val updatedAt: String,
    override val syncVersion: Long,
    override val deleted: Boolean,
    val createdByUserId: String? = null,
    val createdByDisplayName: String? = null
) : SyncRow

@Entity(tableName = "recipe_ingredients")
data class RecipeIngredientEntity(
    @PrimaryKey override val id: String,
    val recipeId: String,
    val position: Int,
    val name: String,
    val quantity: Double?,
    val unit: String?,
    val note: String?,
    override val createdAt: String,
    override val updatedAt: String,
    override val syncVersion: Long,
    override val deleted: Boolean
) : SyncRow

@Entity(tableName = "recipe_steps")
data class RecipeStepEntity(
    @PrimaryKey override val id: String,
    val recipeId: String,
    val position: Int,
    val instruction: String,
    val timerMinutes: Int?,
    override val createdAt: String,
    override val updatedAt: String,
    override val syncVersion: Long,
    override val deleted: Boolean
) : SyncRow

@Entity(tableName = "stock_items")
data class StockItemEntity(
    @PrimaryKey override val id: String,
    val familyId: String,
    val name: String,
    val quantity: Double?,
    val unit: String?,
    val lowStockThreshold: Double?,
    val expiresAt: String?,
    val note: String?,
    override val createdAt: String,
    override val updatedAt: String,
    override val syncVersion: Long,
    override val deleted: Boolean
) : SyncRow

@Entity(tableName = "menu_items")
data class MenuItemEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val recipeId: String?,
    val recipeTitle: String?,
    val plannedDate: String,
    val mealType: String,
    val note: String?,
    val createdAt: String,
    val updatedAt: String,
    val syncVersion: Long,
    val deleted: Boolean
)

@Entity(tableName = "shopping_lists")
data class ShoppingListEntity(
    @PrimaryKey override val id: String,
    val familyId: String,
    val name: String,
    val plannedFrom: String?,
    val plannedTo: String?,
    val note: String?,
    val completed: Boolean,
    override val createdAt: String,
    override val updatedAt: String,
    override val syncVersion: Long,
    override val deleted: Boolean
) : SyncRow

@Entity(tableName = "shopping_list_items")
data class ShoppingListItemEntity(
    @PrimaryKey override val id: String,
    val shoppingListId: String,
    val position: Int,
    val name: String,
    val quantity: Double?,
    val unit: String?,
    val checked: Boolean,
    val note: String?,
    override val createdAt: String,
    override val updatedAt: String,
    override val syncVersion: Long,
    override val deleted: Boolean
) : SyncRow

@Entity(tableName = "favorite_recipes")
data class FavoriteRecipeEntity(
    @PrimaryKey override val id: String,
    val familyId: String,
    val recipeId: String,
    val recipeTitle: String?,
    override val createdAt: String,
    override val updatedAt: String,
    override val syncVersion: Long,
    override val deleted: Boolean
) : SyncRow

@Entity(tableName = "family_notes")
data class FamilyNoteEntity(
    @PrimaryKey override val id: String,
    val familyId: String,
    val recipeId: String?,
    val recipeTitle: String?,
    val title: String,
    val body: String,
    val pinned: Boolean,
    override val createdAt: String,
    override val updatedAt: String,
    override val syncVersion: Long,
    override val deleted: Boolean
) : SyncRow

/**
 * Contenido (resumido) de un cambio que se envió y cuya respuesta aún no ha llegado. Si se pierde, la siguiente descarga
 * dirá si llegó: ver mergePulled. Una fila puede tener varios, uno por cada intento con contenido distinto.
 * [resultVersion] es la versión que le habrá dado el servidor si llegó: el mismo contenido en otra versión no salió de aquí.
 */
@Entity(tableName = "sent_changes", primaryKeys = ["id", "resultVersion", "content"])
data class SentChangeEntity(val id: String, val resultVersion: Long, val content: String, val familyId: String)

enum class DiscardedKind { RECIPE, STOCK, NOTE, SHOPPING_LIST, SHOPPING_ITEM }

enum class DiscardedChange {
    /** Se quedó el cambio que se hizo a la vez en otro dispositivo. */
    EDIT,

    /** Se cambió aquí algo que se había borrado en otro dispositivo. */
    EDIT_OF_DELETED,

    /** Se borró aquí algo que se había cambiado en otro dispositivo, así que sigue estando. */
    DELETE
}

/** Un cambio de aquí que perdió contra otro. Espera en Room porque suele saberse sin la aplicación a la vista. */
@Entity(tableName = "discarded_changes")
data class DiscardedChangeEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val kind: DiscardedKind,
    val name: String,
    val change: DiscardedChange,
    /** Distinta cada vez: darse por enterado de un aviso no se lleva otro posterior de lo mismo. */
    val occurrence: String
)

@Entity(tableName = "recipe_photos")
data class RecipePhotoEntity(
    @PrimaryKey val id: String,
    val recipeId: String,
    val position: Int,
    val url: String,
    val thumbnailUrl: String?,
    val caption: String?,
    val contentType: String?,
    val sizeBytes: Long?,
    val createdAt: String,
    val updatedAt: String,
    val syncVersion: Long,
    val deleted: Boolean
)
