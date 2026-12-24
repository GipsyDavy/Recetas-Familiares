package org.gipsybuho.recetasfamiliares.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Lo nuevo es de la familia y la persona con las que se abrió el formulario, o no se guarda. Las recetas, en RecipeSaveTest. */
@RunWith(RobolectricTestRunner::class)
class FormOwnerTest {

    private var familyId: String? = "fam-1"
    private var userId: String? = "user-1"
    private var cacheGeneration = 0
    private var beforeWriting: () -> Unit = {}

    private val sessionStore = mockk<SessionStore> {
        every { familyId } answers { this@FormOwnerTest.familyId }
        every { userId } answers { this@FormOwnerTest.userId }
        every { cacheGeneration } answers { this@FormOwnerTest.cacheGeneration }
        every { familyIdFlow } returns MutableStateFlow("fam-1")
    }
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(), RecetasDatabase::class.java
    ).allowMainThreadQueries().build()
    private val transactor = object : Transactor {
        override suspend fun <R> run(block: suspend () -> R): R {
            beforeWriting()
            return RoomTransactor(database).run(block)
        }
    }
    private val stock = StockRepository(mockk(), database, sessionStore, transactor)
    private val notes = FamilyNoteRepository(database, sessionStore, transactor)
    private val shopping = ShoppingListRepository(database, sessionStore, transactor, mockk())

    @After
    fun tearDown() = database.close()

    @Test
    fun `un articulo o una nota no se guardan si ya no es la misma familia o persona`() = runTest {
        val changes = listOf({ familyId = "fam-2" }, { userId = "user-2" }, { cacheGeneration = 1 })
        for (change in changes) for (alreadyWriting in listOf(false, true)) for (create in creators()) {
            familyId = "fam-1"; userId = "user-1"; cacheGeneration = 0
            val owner = sessionStore.formOwner()
            if (alreadyWriting) beforeWriting = change else change()

            val problem = create(owner)

            beforeWriting = {}
            assertEquals("Ya no estás en la familia en la que empezaste a escribir, así que no se ha guardado. " +
                "Cancela y vuelve a crearlo en la familia actual.", problem)
            assertEquals(emptyList<String>(), saved())
        }
    }

    @Test
    fun `sin sesion al abrir el formulario no se guarda`() = runTest {
        familyId = null
        val owner = sessionStore.formOwner()
        familyId = "fam-1"

        assertEquals(listOf(NOT_SAVED, NOT_SAVED), creators().map { it(owner) })
        assertEquals(emptyList<String>(), saved())
    }

    /** Se crea con un toque, sin formulario: solo puede cambiar la sesión mientras se espera para escribir. */
    @Test
    fun `una lista de la compra no se crea si la sesion cambia antes de escribir`() = runTest {
        for (change in listOf({ familyId = "fam-2" }, { userId = "user-2" }, { cacheGeneration = 1 })) {
            familyId = "fam-1"; userId = "user-1"; cacheGeneration = 0
            beforeWriting = change

            assertEquals(null, shopping.createList("Compra"))

            beforeWriting = {}
            assertEquals(0, listOf("fam-1", "fam-2").sumOf { database.shoppingListDao().findPendingIds(it).size })
        }
    }

    @Test
    fun `si nada ha cambiado se guarda en su familia`() = runTest {
        assertEquals(listOf(null, null), creators().map { it(sessionStore.formOwner()) })

        assertEquals(listOf("fam-1", "fam-1"), saved())
    }

    private fun creators() = listOf<suspend (FormOwner?) -> String?>(
        { stock.create("Harina", 1.0, "kg", null, null, null, it) },
        { notes.create("Comprar", "Pan", false, it) }
    )

    private suspend fun saved() = listOf("fam-1", "fam-2").flatMap { family ->
        database.stockDao().findPendingCreate(family).map { it.familyId } + database.familyNoteDao().findPendingCreate(family).map { it.familyId }
    }
}
