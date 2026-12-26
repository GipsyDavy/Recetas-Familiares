package org.gipsybuho.recetasfamiliares.data.repository

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChange.DELETE
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChange.EDIT
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChange.EDIT_OF_DELETED
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChangeEntity
import org.gipsybuho.recetasfamiliares.data.local.DiscardedKind.NOTE
import org.gipsybuho.recetasfamiliares.data.local.DiscardedKind.RECIPE
import org.gipsybuho.recetasfamiliares.data.local.DiscardedKind.SHOPPING_ITEM
import org.gipsybuho.recetasfamiliares.data.local.DiscardedKind.SHOPPING_LIST
import org.gipsybuho.recetasfamiliares.data.local.DiscardedKind.STOCK
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyNoteDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeIngredientDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeStepDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ShoppingListDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ShoppingListItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.StockItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPullDto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Lo cambiado aquí que pierde contra otro dispositivo en despensa, notas y compra. Las recetas, en [RecipeSaveTest]. */
@RunWith(RobolectricTestRunner::class)
class DiscardedChangeTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val api = mockk<RecetasApi>()
    private val sessionStore = mockk<SessionStore> { every { session } returns "sesión" }
    private lateinit var database: RecetasDatabase
    private lateinit var sync: SyncRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, RecetasDatabase::class.java).build()
        every { sessionStore.familyId } returns FAMILY_ID
        every { sessionStore.userId } returns "user-1"
        every { sessionStore.cacheGeneration } returns 0
        every { sessionStore.lastSyncTimeFor(FAMILY_ID) } returns T0
        every { sessionStore.setLastSyncTime(FAMILY_ID, any(), any()) } returns Unit
        sync = SyncRepository(api, database, sessionStore, RoomTransactor(database))
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun `se avisa de cada cambio que pierde en despensa notas y compra`() = runTest {
        pending()

        conflictingWith(deleted = false)

        assertEquals(
            listOf(Triple(STOCK, "Leche", EDIT), Triple(SHOPPING_LIST, "Compra de Lola", EDIT), Triple(SHOPPING_ITEM, "Pan", EDIT), Triple(NOTE, "Nota", EDIT)),
            discarded()
        )
        assertEquals(false, sync.hasPending())
    }

    /** Con la lista borrada, sus productos no se cuentan aparte. */
    @Test
    fun `se avisa si lo que se cambio aqui se habia borrado en otro dispositivo`() = runTest {
        pending()

        conflictingWith(deleted = true)

        assertEquals(
            listOf(Triple(STOCK, "Leche", EDIT_OF_DELETED), Triple(SHOPPING_LIST, "Compra", EDIT_OF_DELETED), Triple(NOTE, "Nota", EDIT_OF_DELETED)),
            discarded()
        )
    }

    @Test
    fun `se avisa si algo que se borro aqui sigue estando`() = runTest {
        pending(deleted = true)

        conflictingWith(deleted = false)

        assertEquals(
            listOf(Triple(STOCK, "Leche", DELETE), Triple(SHOPPING_LIST, "Compra de Lola", DELETE), Triple(NOTE, "Nota", DELETE)),
            discarded()
        )
    }

    /** La lista no se había tocado aquí, pero sí sus productos, que se van con ella sin que haya un choque. */
    @Test
    fun `se avisa si otra persona borra una lista con productos sin subir`() = runTest {
        database.shoppingListDao().upsertAll(listOf(list(syncVersion = 3L)))
        database.shoppingListItemDao().upsertAll(listOf(item().copy(syncVersion = 0L)))
        coEvery { api.pushSync(FAMILY_ID, any()) } throws FakeRecipeServer.http(400)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(lists = listOf(listDto(deleted = true)))

        runCatching { sync.pushThenPull() }

        assertEquals(listOf(Triple(SHOPPING_LIST, "Compra", EDIT_OF_DELETED)), discarded())
    }

    /** Se borró en los dos sitios, o aquí nadie había tocado nada. */
    @Test
    fun `no se avisa de una lista que otra persona borra si aqui no se pierde nada`() = runTest {
        coEvery { api.pushSync(FAMILY_ID, any()) } throws FakeRecipeServer.http(409)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(lists = listOf(listDto(deleted = true)))
        database.shoppingListDao().upsertAll(listOf(list(syncVersion = 3L)))
        database.shoppingListItemDao().upsertAll(listOf(item().copy(syncVersion = 3L)))
        sync.pullOnce()
        assertEquals(emptyList<Any>(), discarded())

        database.shoppingListDao().upsertAll(listOf(list(syncVersion = -3L).copy(deleted = true)))
        database.shoppingListItemDao().upsertAll(listOf(item()))
        sync.pushThenPull()
        assertEquals(emptyList<Any>(), discarded())
    }

    /** Lo creado aquí llegó sin que se supiera y otra persona lo cambió: solo se pierde algo si aquí se volvió a tocar. */
    @Test
    fun `de algo creado aqui que otra persona cambio solo se avisa si se toco despues`() = runTest {
        val created = stock().copy(updatedAt = T0, syncVersion = 0L)
        for ((local, expected) in listOf(
            created to emptyList(),
            created.copy(quantity = 2.0, updatedAt = T1) to listOf(Triple(STOCK, "Leche", EDIT)),
            created.copy(updatedAt = T1, deleted = true) to listOf(Triple(STOCK, "Leche", DELETE))
        )) {
            database.stockDao().upsertAll(listOf(local))
            rejecting(page(stock = listOf(stockDto(deleted = false))))
            sync.pushThenPull()
            assertEquals(expected, discarded())
            assertEquals(false, sync.hasPending())
            sync.forgetDiscarded(database.discardedChangeDao().observe(FAMILY_ID).first())
        }
    }

    @Test
    fun `los avisos son de la familia activa`() = runTest {
        pending()
        conflictingWith(deleted = false)

        assertEquals(4, discarded().size)
        assertEquals(emptyList<Any>(), database.discardedChangeDao().observe("fam-2").first())
    }

    /** Los dos hicieron lo mismo, o es la propia subida cuya respuesta se perdió: aquí no se ha perdido nada. */
    @Test
    fun `no se avisa si queda lo mismo que se habia puesto`() = runTest {
        database.stockDao().upsertAll(listOf(stock(quantity = 9.0)))
        rejecting(page(stock = listOf(stockDto(deleted = false))))
        sync.pushThenPull()
        database.stockDao().upsertAll(listOf(stock(quantity = 9.0).copy(deleted = true)))
        rejecting(page(stock = listOf(stockDto(deleted = true))))
        sync.pushThenPull()

        assertEquals(emptyList<Any>(), discarded())
    }

    /** Se creó aquí, llegó y otra persona lo borró. Si no se volvió a tocar, no se pierde nada; si se editó, sí. */
    @Test
    fun `de algo creado aqui que otra persona borro solo se avisa si se edito despues`() = runTest {
        for ((updatedAt, expected) in listOf(T0 to emptyList(), T1 to listOf(Triple(STOCK, "Leche", EDIT_OF_DELETED)))) {
            database.stockDao().upsertAll(listOf(stock().copy(updatedAt = updatedAt, syncVersion = 0L)))
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(stock = listOf(stockDto(deleted = true)))
            sync.pullOnce()
            assertEquals(expected, discarded())
        }
    }

    /** Un aviso nuevo de lo mismo, llegado con el anterior en pantalla, no se da por visto. */
    @Test
    fun `solo se olvida lo que se ha visto`() = runTest {
        pending()
        conflictingWith(deleted = false)
        val seen = database.discardedChangeDao().observe(FAMILY_ID).first()
        database.stockDao().upsertAll(listOf(stock().copy(syncVersion = -4L)))
        rejecting(page(stock = listOf(stockDto(deleted = true).copy(syncVersion = 5L))))
        sync.pushThenPull()

        sync.forgetDiscarded(seen)

        assertEquals(listOf(Triple(STOCK, "Leche", EDIT_OF_DELETED)), discarded())
    }

    /** Lo mismo otra vez, con el anterior en pantalla: es otro cambio perdido y aún no se ha visto. */
    @Test
    fun `otro aviso igual del mismo articulo no se da por visto`() = runTest {
        pending()
        conflictingWith(deleted = false)
        val seen = database.discardedChangeDao().observe(FAMILY_ID).first()
        database.stockDao().upsertAll(listOf(stock().copy(syncVersion = -4L)))
        rejecting(page(stock = listOf(stockDto(deleted = false).copy(syncVersion = 5L))))
        sync.pushThenPull()

        sync.forgetDiscarded(seen)

        assertEquals(listOf(Triple(STOCK, "Leche", EDIT)), discarded())
    }

    /** El servidor reparte la descarga en páginas y una lista puede llegar antes o después que sus productos. */
    @Test
    fun `da igual en que orden lleguen una lista borrada y sus productos`() = runTest {
        val lists = page(lists = listOf(listDto(deleted = true)))
        val items = page(items = listOf(itemDto(deleted = true)))
        for (order in listOf(listOf(lists.copy(shoppingListItems = items.shoppingListItems)), listOf(lists, items), listOf(items, lists))) {
            for (deletedHere in listOf(false, true)) {
                database.shoppingListDao().upsertAll(listOf(list(syncVersion = if (deletedHere) -3L else 3L).copy(deleted = deletedHere)))
                database.shoppingListItemDao().upsertAll(listOf(item()))
                rejecting(order)
                sync.pushThenPull()

                val expected = if (deletedHere) emptyList() else listOf(Triple(SHOPPING_LIST, "Compra", EDIT_OF_DELETED))
                assertEquals("$deletedHere ${order.map { it.shoppingLists }}", expected, discarded())
                sync.forgetDiscarded(database.discardedChangeDao().observe(FAMILY_ID).first())
            }
        }
    }

    @Test
    fun `si pierden una lista y su producto se avisa de los dos lleguen como lleguen`() = runTest {
        val lists = page(lists = listOf(listDto(deleted = false)))
        val items = page(items = listOf(itemDto(deleted = false)))
        for (order in listOf(listOf(lists, items), listOf(items, lists))) {
            database.shoppingListDao().upsertAll(listOf(list(syncVersion = -3L)))
            database.shoppingListItemDao().upsertAll(listOf(item()))
            rejecting(order)
            sync.pushThenPull()

            assertEquals(setOf(Triple(SHOPPING_LIST, "Compra de Lola", EDIT), Triple(SHOPPING_ITEM, "Pan", EDIT)), discarded().toSet())
            sync.forgetDiscarded(database.discardedChangeDao().observe(FAMILY_ID).first())
        }
    }

    /** Perdió contra otra versión, no por el borrado de la lista, que llega después. */
    @Test
    fun `borrar la lista no cambia el aviso de un producto que ya habia perdido`() = runTest {
        val lost = page(items = listOf(itemDto(deleted = false)))
        val deleted = page(lists = listOf(listDto(deleted = true)))
        for (sameDownload in listOf(false, true)) {
            database.shoppingListDao().upsertAll(listOf(list(syncVersion = 3L)))
            database.shoppingListItemDao().upsertAll(listOf(item()))
            rejecting(if (sameDownload) listOf(lost, deleted) else listOf(lost))
            sync.pushThenPull()
            if (!sameDownload) {
                coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns deleted
                sync.pullOnce()
            }

            assertEquals("$sameDownload", listOf(Triple(SHOPPING_ITEM, "Pan", EDIT)), discarded())
            sync.forgetDiscarded(database.discardedChangeDao().observe(FAMILY_ID).first())
        }
    }

    @Test
    fun `si la lista que se borro aqui sigue estando sus productos no se cuentan aparte`() = runTest {
        val lists = page(lists = listOf(listDto(deleted = false)))
        val items = page(items = listOf(itemDto(deleted = false)))
        for (order in listOf(listOf(lists, items), listOf(items, lists))) {
            database.shoppingListDao().upsertAll(listOf(list(syncVersion = -3L).copy(deleted = true)))
            database.shoppingListItemDao().upsertAll(listOf(item()))
            rejecting(order)
            sync.pushThenPull()

            assertEquals(listOf(Triple(SHOPPING_LIST, "Compra de Lola", DELETE)), discarded())
            sync.forgetDiscarded(database.discardedChangeDao().observe(FAMILY_ID).first())
        }
    }

    @Test
    fun `da igual en que orden lleguen una receta borrada y su contenido`() = runTest {
        val recipes = page().copy(recipes = listOf(recipeDto(deleted = true)))
        val content = page().copy(
            ingredients = listOf(RecipeIngredientDto("g-1", "r-1", 1, "Harina", null, null, null, T0, T1, 4L, true)),
            steps = listOf(RecipeStepDto("p-1", "r-1", 1, "Mezclar", null, T0, T1, 4L, true))
        )
        for (order in listOf(listOf(recipes.copy(ingredients = content.ingredients, steps = content.steps)), listOf(recipes, content), listOf(content, recipes))) {
            for (deletedHere in listOf(false, true)) {
                database.recipeDao().upsertAll(listOf(recipe(if (deletedHere) -3L else 3L, deletedHere)))
                database.recipeIngredientDao().upsertAll(listOf(ingredient(-3L)))
                database.recipeStepDao().upsertAll(listOf(RecipeStepEntity("p-1", "r-1", 1, "Batir", null, T0, T1, -3L, false)))
                rejecting(order)
                sync.pushThenPull()

                assertEquals("$deletedHere", if (deletedHere) emptyList() else listOf(Triple(RECIPE, "Tarta", EDIT_OF_DELETED)), discarded())
                sync.forgetDiscarded(database.discardedChangeDao().observe(FAMILY_ID).first())
            }
        }
    }

    /** La descarga interrumpida se repite, y lo ya avisado no es otro cambio perdido. */
    @Test
    fun `repetir la descarga no repite el aviso`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(-3L)))
        repeat(2) {
            rejecting(page().copy(recipes = listOf(recipeDto(deleted = true))))
            sync.pushThenPull()
        }
        val seen = database.discardedChangeDao().observe(FAMILY_ID).first()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page().copy(recipes = listOf(recipeDto(deleted = true)))
        sync.pullOnce()

        assertEquals(1, seen.size)
        assertEquals(seen, database.discardedChangeDao().observe(FAMILY_ID).first())
    }

    @Test
    fun `si la receta que se borro aqui sigue estando su contenido no cambia el aviso`() = runTest {
        val recipes = page().copy(recipes = listOf(recipeDto(deleted = false)))
        val content = page().copy(
            ingredients = listOf(RecipeIngredientDto("g-1", "r-1", 1, "Azúcar", null, null, null, T0, T1, 4L, false)),
            steps = listOf(RecipeStepDto("p-1", "r-1", 1, "Mezclar", null, T0, T1, 4L, false))
        )
        for (order in listOf(listOf(recipes, content), listOf(content, recipes))) {
            database.recipeDao().upsertAll(listOf(recipe(-3L, deleted = true)))
            database.recipeIngredientDao().upsertAll(listOf(ingredient(-3L)))
            database.recipeStepDao().upsertAll(listOf(RecipeStepEntity("p-1", "r-1", 1, "Batir", null, T0, T1, -3L, false)))
            rejecting(order)
            sync.pushThenPull()

            assertEquals(listOf(Triple(RECIPE, "Tarta", DELETE)), discarded())
            sync.forgetDiscarded(database.discardedChangeDao().observe(FAMILY_ID).first())
        }
    }

    /** El aviso de que no se borró sigue sin leer cuando se pierde otro cambio, esta vez dentro. */
    @Test
    fun `un aviso sin leer de que no se borro no tapa lo que se pierde despues`() = runTest {
        val content = page(items = listOf(itemDto(deleted = false)))
            .copy(ingredients = listOf(RecipeIngredientDto("g-1", "r-1", 1, "Azúcar", null, null, null, T0, T1, 4L, false)))
        database.recipeDao().upsertAll(listOf(recipe(-3L, deleted = true)))
        database.shoppingListDao().upsertAll(listOf(list(syncVersion = -3L).copy(deleted = true)))
        rejecting(page(lists = listOf(listDto(deleted = false))).copy(recipes = listOf(recipeDto(deleted = false))))
        sync.pushThenPull()
        assertEquals(listOf(Triple(RECIPE, "Tarta", DELETE), Triple(SHOPPING_LIST, "Compra de Lola", DELETE)), discarded())

        database.recipeIngredientDao().upsertAll(listOf(ingredient(-3L)))
        database.shoppingListItemDao().upsertAll(listOf(item()))
        rejecting(content)
        sync.pushThenPull()

        assertEquals(
            listOf(Triple(RECIPE, "Tarta", EDIT), Triple(SHOPPING_LIST, "Compra de Lola", DELETE), Triple(SHOPPING_ITEM, "Pan", EDIT)),
            discarded()
        )
    }

    /** Mientras llega la página siguiente se sigue usando la aplicación: lo que se cambie entonces no es del borrado rechazado. */
    @Test
    fun `se avisa de lo que se cambia entre dos paginas aunque su lista o su receta acabe de volver`() = runTest {
        val first = page(lists = listOf(listDto(deleted = false))).copy(recipes = listOf(recipeDto(deleted = false)))
        val second = page(items = listOf(itemDto(deleted = false)))
            .copy(ingredients = listOf(RecipeIngredientDto("g-1", "r-1", 1, "Azúcar", null, null, null, T0, T1, 4L, false)))
        for (changedBefore in listOf(false, true)) {
            database.recipeDao().upsertAll(listOf(recipe(-3L, deleted = true)))
            database.shoppingListDao().upsertAll(listOf(list(syncVersion = -3L).copy(deleted = true)))
            val version = if (changedBefore) -3L else 3L
            database.recipeIngredientDao().upsertAll(listOf(ingredient(version)))
            database.shoppingListItemDao().upsertAll(listOf(item().copy(syncVersion = version)))
            coEvery { api.pushSync(FAMILY_ID, any()) } throws FakeRecipeServer.http(409)
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns first.copy(hasMore = true, nextSince = T1) coAndThen {
                database.recipeIngredientDao().upsertAll(listOf(ingredient(-3L).copy(name = "Harina de maíz", updatedAt = T2)))
                database.shoppingListItemDao().upsertAll(listOf(item().copy(name = "Pan de molde", updatedAt = T2)))
                second
            }
            sync.pushThenPull()

            assertEquals(
                "$changedBefore",
                listOf(Triple(RECIPE, "Tarta", EDIT), Triple(SHOPPING_LIST, "Compra de Lola", DELETE), Triple(SHOPPING_ITEM, "Pan", EDIT)),
                discarded()
            )
            sync.forgetDiscarded(database.discardedChangeDao().observe(FAMILY_ID).first())
        }
    }

    @Test
    fun `que vuelva una receta no calla lo que se pierde en otra`() = runTest {
        database.recipeDao().upsertAll(listOf(recipe(-3L, deleted = true), recipe(3L).copy(id = "r-2", title = "Flan"), recipe(3L).copy(id = "r-3", title = "Gazpacho")))
        database.recipeIngredientDao().upsertAll(listOf(ingredient(-3L).copy(id = "g-2", recipeId = "r-2")))
        database.recipeStepDao().upsertAll(listOf(RecipeStepEntity("p-3", "r-3", 1, "Batir", null, T0, T1, -3L, false)))
        rejecting(listOf(
            page().copy(recipes = listOf(recipeDto(deleted = false))),
            page().copy(
                ingredients = listOf(RecipeIngredientDto("g-2", "r-2", 1, "Azúcar", null, null, null, T0, T1, 4L, false)),
                steps = listOf(RecipeStepDto("p-3", "r-3", 1, "Mezclar", null, T0, T1, 4L, false))
            )
        ))
        sync.pushThenPull()

        assertEquals(listOf(Triple(RECIPE, "Tarta", DELETE), Triple(RECIPE, "Flan", EDIT), Triple(RECIPE, "Gazpacho", EDIT)), discarded())
    }

    /** Se avisó en otra descarga y se dejó para más tarde. Que después se borre la lista o la receta no lo cambia. */
    @Test
    fun `un borrado posterior no toca los avisos de otra descarga`() = runTest {
        for (deletedHere in listOf(true, false)) {
            database.shoppingListDao().upsertAll(listOf(list(syncVersion = 3L)))
            database.shoppingListItemDao().upsertAll(listOf(item()))
            database.recipeDao().upsertAll(listOf(recipe(3L)))
            database.recipeIngredientDao().upsertAll(listOf(ingredient(-3L)))
            rejecting(page(items = listOf(itemDto(deleted = true)))
                .copy(ingredients = listOf(RecipeIngredientDto("g-1", "r-1", 1, "Azúcar", null, null, null, T0, T1, 4L, false))))
            sync.pushThenPull()
            val postponed = database.discardedChangeDao().observe(FAMILY_ID).first()
            assertEquals(listOf(Triple(RECIPE, "Tarta", EDIT), Triple(SHOPPING_ITEM, "Pan", EDIT_OF_DELETED)), discarded())

            database.shoppingListDao().upsertAll(listOf(list(syncVersion = 4L).copy(deleted = deletedHere)))
            database.recipeDao().upsertAll(listOf(recipe(4L, deleted = deletedHere)))
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns
                page(lists = listOf(listDto(deleted = true))).copy(recipes = listOf(recipeDto(deleted = true)))
            sync.pullOnce()

            assertEquals("$deletedHere", postponed, database.discardedChangeDao().observe(FAMILY_ID).first())
            sync.forgetDiscarded(postponed)
        }
    }

    /** Las dos cosas acaban borradas aquí: no hay aviso de la lista que sustituya al del producto, que quizá ya se había visto. */
    @Test
    fun `borrar aqui la lista entre dos paginas no quita el aviso de su producto`() = runTest {
        database.shoppingListDao().upsertAll(listOf(list(syncVersion = 3L)))
        database.shoppingListItemDao().upsertAll(listOf(item()))
        coEvery { api.pushSync(FAMILY_ID, any()) } throws FakeRecipeServer.http(409)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(items = listOf(itemDto(deleted = true))).copy(hasMore = true, nextSince = T1) coAndThen {
            database.shoppingListDao().upsertAll(listOf(list(syncVersion = -3L).copy(deleted = true, updatedAt = T2)))
            page(lists = listOf(listDto(deleted = true)))
        }
        sync.pushThenPull()

        assertEquals(listOf(Triple(SHOPPING_ITEM, "Pan", EDIT_OF_DELETED)), discarded())
    }

    /** SQLite limita los parámetros de una consulta (999 hasta Android 11, 32766 aquí), y una lista guarda todo lo que se quitó de ella. */
    @Test
    fun `una lista con miles de productos quitados no atasca la descarga`() = runTest {
        database.shoppingListDao().upsertAll(listOf(list(syncVersion = 3L)))
        database.shoppingListItemDao().upsertAll((1..MANY).map { item().copy(id = "viejo-$it", syncVersion = 3L, deleted = true) } + item())
        rejecting(listOf(page(items = listOf(itemDto(deleted = true))), page(lists = listOf(listDto(deleted = true)))))
        sync.pushThenPull()

        assertEquals(listOf(Triple(SHOPPING_LIST, "Compra", EDIT_OF_DELETED)), discarded())
    }

    @Test
    fun `se olvidan de una vez miles de avisos`() = runTest {
        val seen = (1..MANY).map { DiscardedChangeEntity("s-$it", FAMILY_ID, STOCK, "Leche", EDIT, "vez-$it") }
        val unseen = DiscardedChangeEntity("n-1", FAMILY_ID, NOTE, "Nota", EDIT, "otra vez")
        database.discardedChangeDao().upsertAll(seen + unseen)

        sync.forgetDiscarded(seen)

        assertEquals(listOf(unseen), database.discardedChangeDao().observe(FAMILY_ID).first())
    }

    /** Lo creado aquí llegó sin que se supiera, y se fue con la lista o la receta. Si no llegó, o se cambió después, sí se pierde. */
    @Test
    fun `de lo creado en algo que otra persona borra solo se avisa si se pierde`() = runTest {
        val created = 0L
        for ((updatedAt, arrived, deleted, lost) in listOf(
            Created(T0, arrived = true, deleted = false, lost = false), Created(T0, arrived = false, deleted = false, lost = true),
            Created(T1, arrived = true, deleted = false, lost = true), Created(T1, arrived = true, deleted = true, lost = false)
        )) {
            database.shoppingListDao().upsertAll(listOf(list(syncVersion = 3L)))
            database.shoppingListItemDao().upsertAll(listOf(item().copy(updatedAt = updatedAt, syncVersion = created, deleted = deleted)))
            database.recipeDao().upsertAll(listOf(recipe(3L)))
            database.recipeIngredientDao().upsertAll(listOf(ingredient(created).copy(updatedAt = updatedAt, deleted = deleted)))
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns page(
                lists = listOf(listDto(deleted = true)), items = listOf(itemDto(deleted = true)).filter { arrived }
            ).copy(
                recipes = listOf(recipeDto(deleted = true)),
                ingredients = listOf(RecipeIngredientDto("g-1", "r-1", 1, "Harina", null, null, null, T0, T1, 4L, true)).filter { arrived }
            )
            sync.pullOnce()

            assertEquals(
                "$updatedAt $arrived $deleted",
                if (lost) listOf(Triple(RECIPE, "Tarta", EDIT_OF_DELETED), Triple(SHOPPING_LIST, "Compra", EDIT_OF_DELETED)) else emptyList(),
                discarded()
            )
            sync.forgetDiscarded(database.discardedChangeDao().observe(FAMILY_ID).first())
        }
    }

    /** Sin el aviso no se pierde el cambio: la página entera se deshace y se volverá a pedir. */
    @Test
    fun `si el aviso no se puede guardar tampoco se aplica la descarga`() = runTest {
        pending()
        database.openHelper.writableDatabase.execSQL("CREATE TRIGGER falla BEFORE INSERT ON discarded_changes BEGIN SELECT RAISE(ABORT, 'lleno'); END")

        val failure = runCatching { conflictingWith(deleted = false) }.exceptionOrNull()

        assertEquals(true, generateSequence(failure) { it.cause }.any { "lleno" in it.message.orEmpty() })
        assertEquals(listOf(stock()), database.stockDao().findPendingCreate(FAMILY_ID))
        assertEquals(emptyList<Any>(), discarded())
        verify(exactly = 0) { sessionStore.setLastSyncTime(any(), any(), any()) }
    }

    /** La base de la versión 5 se abre con la tabla nueva y conserva lo que tenía. */
    @Test
    fun `actualizar desde la version 5 conserva lo pendiente`() = runTest {
        val name = "recetas-familiares.db"
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val schema = org.json.JSONObject(java.io.File("schemas/org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase/5.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) with(tables.getJSONObject(i)) { old.execSQL(getString("createSql").replace("\${TABLE_NAME}", getString("tableName"))) }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.execSQL("INSERT INTO sent_changes VALUES ('s-1', 4, 'resumen', '$FAMILY_ID')")
            old.version = 5
        }
        val upgraded = org.gipsybuho.recetasfamiliares.core.AppContainer.openDatabase(context)
        try {
            assertEquals(listOf("s-1"), upgraded.sentChangeDao().findAll(FAMILY_ID).map { it.id })
            assertEquals(emptyList<Any>(), upgraded.discardedChangeDao().observe(FAMILY_ID).first())
        } finally {
            upgraded.close()
            context.deleteDatabase(name)
        }
    }

    private suspend fun discarded() = database.discardedChangeDao().observe(FAMILY_ID).first().map { Triple(it.kind, it.name, it.change) }

    private suspend fun pending(deleted: Boolean = false) {
        database.stockDao().upsertAll(listOf(stock().copy(deleted = deleted)))
        database.shoppingListDao().upsertAll(listOf(list(syncVersion = -3L).copy(deleted = deleted)))
        database.shoppingListItemDao().upsertAll(listOf(item()))
        database.familyNoteDao().upsertAll(listOf(FamilyNoteEntity("n-1", FAMILY_ID, null, null, "Nota", "Mía", false, T0, T1, -3L, deleted)))
    }

    private suspend fun conflictingWith(deleted: Boolean) {
        rejecting(page(
            stock = listOf(stockDto(deleted)), lists = listOf(listDto(deleted)),
            items = listOf(itemDto(deleted)),
            notes = listOf(FamilyNoteDto("n-1", FAMILY_ID, null, null, "Nota", "De Lola", false, T0, T1, 4L, deleted))
        ))
        sync.pushThenPull()
    }

    private fun rejecting(changes: SyncPullDto) = rejecting(listOf(changes))

    private fun rejecting(pages: List<SyncPullDto>) {
        coEvery { api.pushSync(FAMILY_ID, any()) } throws FakeRecipeServer.http(409)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returnsMany
            pages.mapIndexed { i, page -> if (i < pages.lastIndex) page.copy(hasMore = true, nextSince = T1) else page }
    }

    private data class Created(val updatedAt: String, val arrived: Boolean, val deleted: Boolean, val lost: Boolean)

    private fun recipe(syncVersion: Long, deleted: Boolean = false) =
        RecipeEntity("r-1", FAMILY_ID, "Tarta", null, null, null, null, null, T0, T1, syncVersion, deleted)
    private fun recipeDto(deleted: Boolean) = RecipeDto("r-1", FAMILY_ID, "Tarta", "De Lola", null, null, null, null, T0, T1, 4L, deleted)
    private fun ingredient(syncVersion: Long) = RecipeIngredientEntity("g-1", "r-1", 1, "Harina integral", null, null, null, T0, T1, syncVersion, false)

    private fun stock(quantity: Double = 1.0) = StockItemEntity("s-1", FAMILY_ID, "Leche", quantity, null, null, null, null, T0, T1, -3L, false)
    private fun stockDto(deleted: Boolean) = StockItemDto("s-1", FAMILY_ID, "Leche", 9.0, null, null, null, null, T0, T1, 4L, deleted)
    private fun list(syncVersion: Long) = ShoppingListEntity("l-1", FAMILY_ID, "Compra", null, null, null, false, T0, T1, syncVersion, false)
    private fun listDto(deleted: Boolean) =
        ShoppingListDto("l-1", FAMILY_ID, if (deleted) "Compra" else "Compra de Lola", null, null, null, false, T0, T1, 4L, deleted)
    private fun itemDto(deleted: Boolean) = ShoppingListItemDto("i-1", "l-1", 1, "Pan", 6.0, null, false, null, T0, T1, 4L, deleted)
    private fun item() = ShoppingListItemEntity("i-1", "l-1", 1, "Pan", null, null, true, null, T0, T1, -3L, false)

    private fun page(
        stock: List<StockItemDto> = emptyList(), lists: List<ShoppingListDto> = emptyList(),
        items: List<ShoppingListItemDto> = emptyList(), notes: List<FamilyNoteDto> = emptyList()
    ) = SyncPullDto(
        serverTime = T1, recipes = null, ingredients = null, steps = null, stockItems = stock, menuItems = null,
        shoppingLists = lists, shoppingListItems = items, favoriteRecipes = null, familyNotes = notes, recipePhotos = null,
        hasMore = false, nextSince = null
    )

    private companion object {
        const val FAMILY_ID = "fam-1"
        const val MANY = 33_000
        const val T0 = "2026-12-20T10:00:00Z"
        const val T1 = "2026-12-21T10:00:00Z"
        const val T2 = "2026-12-22T10:00:00Z"
    }
}
