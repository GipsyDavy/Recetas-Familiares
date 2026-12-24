package org.gipsybuho.recetasfamiliares.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity
import org.gipsybuho.recetasfamiliares.data.local.FavoriteRecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipePhotoEntity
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
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPushRequestDto
import org.gipsybuho.recetasfamiliares.sync.SyncWorkerRunner
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.HttpException
import retrofit2.Response

/**
 * Sincronización contra una base Room de verdad: qué cuenta como pendiente lo deciden las consultas
 * SQL. La versión 0 marca un alta sin subir; la app anterior también la guardaba en copias del servidor.
 */
@RunWith(RobolectricTestRunner::class)
class SyncRepositoryRoomTest {

    private val api = mockk<RecetasApi>()
    private val sessionStore = openSessionStore()
    private lateinit var database: RecetasDatabase
    private lateinit var repository: SyncRepository
    private var cursor: String? = null
    private var generation = 0

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), RecetasDatabase::class.java
        ).build()
        every { sessionStore.familyId } returns FAMILY_ID
        every { sessionStore.userId } returns "user-1"
        every { sessionStore.cacheGeneration } answers { generation }
        every { sessionStore.lastSyncTimeFor(FAMILY_ID) } answers { cursor }
        every { sessionStore.setLastSyncTime(FAMILY_ID, any(), any()) } answers { if (thirdArg<Int>() == generation) cursor = secondArg() }
        repository = SyncRepository(api, database, sessionStore, RoomTransactor(database))
    }

    @After
    fun tearDown() = database.close()

    /** Dos personas añaden algo en la misma posición: todos los teléfonos lo muestran en el mismo orden que el servidor. */
    @Test
    fun `lo que comparte posicion tiene un orden fijo`() = runTest {
        database.recipeDao().upsertAll(listOf(RecipeEntity("r-1", FAMILY_ID, "Sopa", null, 4, 0, 0, "EASY", T0, T0, 1, false)))
        database.shoppingListDao().upsertAll(listOf(ShoppingListEntity("l-1", FAMILY_ID, "Compra", null, null, null, false, T0, T0, 1, false)))
        val expected = listOf("a", "b", "c", "d")
        expected.reversed().forEach { id ->
            database.recipeIngredientDao().upsertAll(listOf(RecipeIngredientEntity(id, "r-1", 3, "Sal", null, null, null, T0, T0, 1, false)))
            database.recipeStepDao().upsertAll(listOf(RecipeStepEntity(id, "r-1", 3, "Salar", null, T0, T0, 1, false)))
            database.shoppingListItemDao().upsertAll(listOf(ShoppingListItemEntity(id, "l-1", 3, "Sal", null, null, false, null, T0, T0, 1, false)))
            database.recipePhotoDao().upsertAll(listOf(RecipePhotoEntity(id, "r-1", 3, "/uploads/$id.jpg", null, null, null, null, T0, T0, 1, false)))
        }

        assertEquals(expected, database.recipeIngredientDao().observeIngredients("r-1", FAMILY_ID).first().map { it.id })
        assertEquals(expected, database.recipeIngredientDao().findByRecipeIds(listOf("r-1")).map { it.id })
        assertEquals(expected, database.recipeStepDao().observeSteps("r-1", FAMILY_ID).first().map { it.id })
        assertEquals(expected, database.recipeStepDao().findByRecipeIds(listOf("r-1")).map { it.id })
        assertEquals(expected, database.shoppingListItemDao().observeItems("l-1", FAMILY_ID).first().map { it.id })
        assertEquals(expected, database.recipePhotoDao().observePhotos("r-1", FAMILY_ID).first().map { it.id })
        assertEquals("a", database.recipePhotoDao().findFirstByRecipeId("r-1", FAMILY_ID)?.id)
    }

    @Test
    fun `un 409 ajeno conserva lo editado sin red`() = runTest {
        givenOfflineEditsAndAnotherMembersChange()
        coEvery { api.pullSync(FAMILY_ID, T0, any()) } returns serverState(serverTime = T1)

        repository.pushThenPull()

        assertOfflineEditsSurviveAndAreUploaded()
    }

    @Test
    fun `un 409 buscado desde el principio conserva lo editado sin red`() = runTest {
        givenOfflineEditsAndAnotherMembersChange()
        coEvery { api.pullSync(FAMILY_ID, T0, any()) } returns pull(serverTime = T1)
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns serverState(serverTime = T1)

        repository.pushThenPull()

        coVerify(exactly = 1) { api.pullSync(FAMILY_ID, null, any()) }
        assertOfflineEditsSurviveAndAreUploaded()
    }

    /** Quien vuelve a tener red no tiene por qué pulsar «Actualizar» dos veces. */
    @Test
    fun `tras un 409 lo que no chocaba se sube en la misma sincronizacion`() = runTest {
        givenOfflineEditsAndAnotherMembersChange()
        val pushes = mutableListOf<SyncPushRequestDto>()
        coEvery { api.pushSync(FAMILY_ID, capture(pushes)) } answers {
            if (pushes.size == 1) throw http(409)
            uploaded(pushes.last(), serverTime = T2)
        }
        coEvery { api.pullSync(FAMILY_ID, T0, any()) } returns serverState(serverTime = T1)
        coEvery { api.pullSync(FAMILY_ID, T1, any()) } returns pull(serverTime = T2)

        repository.pushThenPull()

        assertEquals(2, pushes.size)
        assertEquals(listOf("s-1" to 1L), pushes[1].stockItems.orEmpty().map { it.id to it.baseSyncVersion })
        assertEquals(5.0, pushes[1].stockItems.orEmpty().single().quantity)
        assertEquals(listOf("n-1" to "Mía"), pushes[1].familyNotes.orEmpty().map { it.id to it.body })
        assertNull("lo que ganó el servidor no se vuelve a subir", pushes[1].shoppingListItems)
        assertEquals("nada queda pendiente", false, repository.hasPending())
        assertEquals(5.0, database.stockDao().observeStock(FAMILY_ID).first().single().quantity)
        assertEquals("Pan integral", database.shoppingListItemDao().findByIds(listOf("p-1")).single().name)
        assertEquals(T2, cursor)
    }

    /** La segunda subida es de la familia que tuvo el conflicto, aunque la pantalla ya esté en otra. */
    @Test
    fun `la segunda subida tras un 409 no cambia de familia`() = runTest {
        givenOfflineEditsAndAnotherMembersChange()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers {
            // Cambia justo después de comprobar que sigue siendo la misma
            every { sessionStore.familyId } returnsMany listOf(FAMILY_ID, "fam-2")
            serverState(serverTime = T1)
        }

        repository.pushThenPull()

        coVerify(exactly = 2) { api.pushSync(FAMILY_ID, any()) }
    }

    @Test
    fun `si cambia la persona mientras se prepara el lote no se envia`() = runTest {
        givenOfflineEditsAndAnotherMembersChange()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns serverState(serverTime = T1)
        val room = RoomTransactor(database)
        val sync = SyncRepository(api, database, sessionStore, object : Transactor {
            override suspend fun <R> run(block: suspend () -> R): R =
                room.run(block).also { every { sessionStore.userId } returns "user-2" }
        })

        sync.pushThenPull()

        coVerify(exactly = 0) { api.pushSync(any(), any()) }
    }

    /** Sin permiso no se insiste, aunque la red se corte justo al traer lo que cambió. */
    @Test
    fun `un corte de red tras un 403 no lo convierte en reintento`() = runTest {
        givenOfflineEditsAndAnotherMembersChange()
        coEvery { api.pushSync(FAMILY_ID, any()) } throws http(403)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } throws IOException("sin red")

        assertEquals(403, (runCatching { repository.pushThenPull() }.exceptionOrNull() as? HttpException)?.code())
    }

    @Test
    fun `lo editado mientras se sube se sube en el siguiente intento`() = runTest {
        givenOfflineEditsAndAnotherMembersChange()
        val pushes = mutableListOf<SyncPushRequestDto>()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns pull(serverTime = T2)
        coEvery { api.pushSync(FAMILY_ID, capture(pushes)) } coAnswers {
            if (pushes.size == 1) database.stockDao().upsertAll(listOf(
                StockItemEntity("s-1", FAMILY_ID, "Leche", 7.0, null, null, null, null, T0, T2, -1L, false)))
            uploaded(pushes.last(), serverTime = T2, version = pushes.size + 1L)
        }

        assertEquals(ListenableWorker.Result.retry(), SyncWorkerRunner.runPending(0, repository::hasPending, repository::pushThenPull))
        assertEquals(ListenableWorker.Result.success(), SyncWorkerRunner.runPending(1, repository::hasPending, repository::pushThenPull))

        assertEquals(listOf(1L to 5.0, 2L to 7.0), pushes.map { push -> push.stockItems.orEmpty().single().let { it.baseSyncVersion to it.quantity } })
        val stored = database.stockDao().observeStock(FAMILY_ID).first().single()
        assertEquals(7.0 to 3L, stored.quantity to stored.syncVersion)
        assertEquals(false, repository.hasPending())
        repository.pushThenPull()
        assertEquals("no queda nada que volver a subir", 2, pushes.size)
    }

    /**
     * WorkManager corta la subida al sustituirla o al perder la red. Si el servidor ya la aceptó y no se
     * guardara su respuesta, lo que se edite después chocaría con esa versión y ganaría el servidor.
     */
    @Test
    fun `una subida cortada a medias no pierde lo que se edita despues`() = runTest {
        cursor = T0
        val milk = StockItemEntity("s-1", FAMILY_ID, "Leche", 5.0, null, null, null, null, T0, T1, -1L, false)
        database.stockDao().upsertAll(listOf(milk))
        val sent = CompletableDeferred<Unit>()
        val accepted = CompletableDeferred<Unit>()
        val pushes = mutableListOf<SyncPushRequestDto>()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns pull(serverTime = T2)
        coEvery { api.pushSync(FAMILY_ID, capture(pushes)) } coAnswers {
            sent.complete(Unit)
            accepted.await()
            uploaded(pushes.last(), serverTime = T2, version = pushes.size + 1L)
        }

        val upload = launch { repository.pushThenPull() }
        sent.await()
        upload.cancel()
        accepted.complete(Unit)
        upload.join()

        val stored = database.stockDao().observeStock(FAMILY_ID).first().single()
        assertEquals("la respuesta se guarda aunque se corte", 2L, stored.syncVersion)
        coVerify(exactly = 0) { api.pullSync(any(), any(), any()) }
        database.stockDao().upsertAll(listOf(stored.copy(quantity = 7.0, updatedAt = T2, syncVersion = -stored.syncVersion)))
        repository.pushThenPull()
        assertEquals(listOf(1L to 5.0, 2L to 7.0), pushes.map { push -> push.stockItems.orEmpty().single().let { it.baseSyncVersion to it.quantity } })
        assertEquals(7.0, database.stockDao().observeStock(FAMILY_ID).first().single().quantity)
    }

    /** Cerrar sesión vacía Room: la fila que falta no la borró nadie. */
    @Test
    fun `una respuesta que llega tras cerrar sesion y volver a entrar no borra nada`() = runTest {
        cursor = T0
        database.stockDao().upsertAll(listOf(
            StockItemEntity("s-1", FAMILY_ID, "Leche", 5.0, null, null, null, null, T0, T1, -1L, false)))
        val sent = CompletableDeferred<Unit>()
        val accepted = CompletableDeferred<Unit>()
        val pushes = mutableListOf<SyncPushRequestDto>()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns pull(serverTime = T2)
        coEvery { api.pushSync(FAMILY_ID, capture(pushes)) } coAnswers {
            sent.complete(Unit)
            accepted.await()
            uploaded(pushes.last(), serverTime = T2, version = pushes.size + 1L)
        }

        val upload = launch { repository.pushThenPull() }
        sent.await()
        logOutAndBackIn()
        accepted.complete(Unit)
        upload.join()

        assertEquals("no queda ningún borrado por subir", false, repository.hasPending())
        repository.pushThenPull()
        assertEquals("solo se subió la edición", 1, pushes.size)
    }

    /** Con el cursor avanzado sobre una Room recién vaciada, lo anterior no volvería a bajar. */
    @Test
    fun `una descarga de la sesion anterior no mueve el cursor de la nueva`() = runTest {
        cursor = T0
        val asked = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<Unit>()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } coAnswers {
            asked.complete(Unit)
            answer.await()
            serverState(serverTime = T1)
        }

        val download = launch { repository.pullOnce() }
        asked.await()
        logOutAndBackIn()
        answer.complete(Unit)
        download.join()

        assertEquals(null, cursor)
        assertEquals(emptyList<StockItemEntity>(), database.stockDao().observeStock(FAMILY_ID).first())
    }

    @Test
    fun `un lote preparado antes de vaciar Room no se envia despues`() = runTest {
        givenOfflineEditsAndAnotherMembersChange()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns serverState(serverTime = T1)
        val room = RoomTransactor(database)
        val sync = SyncRepository(api, database, sessionStore, object : Transactor {
            override suspend fun <R> run(block: suspend () -> R): R = room.run(block).also { generation++ }
        })

        sync.pushThenPull()

        coVerify(exactly = 0) { api.pushSync(any(), any()) }
    }

    @Test
    fun `tras un 409 no se repite la subida en otra sesion de la misma persona`() = runTest {
        givenOfflineEditsAndAnotherMembersChange()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers {
            generation++
            serverState(serverTime = T1)
        }

        repository.pushThenPull()

        coVerify(exactly = 1) { api.pushSync(any(), any()) }
    }

    /** Otro borró la lista: el lote entero se rechaza por sus productos, pero lo demás es válido. */
    @Test
    fun `tras un 400 se sube en la misma sincronizacion lo que sigue siendo valido`() = runTest {
        cursor = T0
        database.shoppingListDao().upsertAll(listOf(
            ShoppingListEntity("l-1", FAMILY_ID, "Semana", null, null, null, false, T0, T0, 1L, false)))
        database.shoppingListItemDao().upsertAll(listOf(
            ShoppingListItemEntity("p-1", "l-1", 1, "Pan", null, null, false, null, T0, T0, 0L, false)))
        database.stockDao().upsertAll(listOf(
            StockItemEntity("s-1", FAMILY_ID, "Leche", 5.0, null, null, null, null, T0, T1, -1L, false)))
        val pushes = mutableListOf<SyncPushRequestDto>()
        coEvery { api.pushSync(FAMILY_ID, capture(pushes)) } answers {
            if (pushes.last().shoppingListItems != null) throw http(400)
            uploaded(pushes.last(), serverTime = T2, version = 2L)
        }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns pull(serverTime = T1).copy(
            shoppingLists = listOf(
                ShoppingListDto("l-1", FAMILY_ID, "Semana", null, null, null, false, T0, T1, 2L, true)))

        repository.pushThenPull()

        assertEquals(listOf(true, false), pushes.map { it.shoppingListItems != null })
        assertEquals("s-1", pushes.last().stockItems.orEmpty().single().id)
        assertEquals(false, repository.hasPending())
    }

    /** Volver a guardar lo mismo cambia la fecha local, que no se envía: el servidor lo rechazaría igual. */
    @Test
    fun `tras un 400 no se repite una peticion identica`() = runTest {
        val milk = givenARejectedStockEdit()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } coAnswers {
            database.stockDao().upsertAll(listOf(milk.copy(updatedAt = T2)))
            pull(serverTime = T1)
        }

        assertRejectedAfterASinglePush()
    }

    @Test
    fun `tras un 400 no se repite si no se pudo descargar que sobraba`() = runTest {
        val milk = givenARejectedStockEdit()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } coAnswers {
            database.stockDao().upsertAll(listOf(milk.copy(quantity = 7.0, updatedAt = T2)))
            throw IOException("sin red")
        }

        assertRejectedAfterASinglePush()
    }

    @Test
    fun `tras un 400 no se repite si ya se esta en otra familia`() = runTest {
        val milk = givenARejectedStockEdit()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } coAnswers {
            database.stockDao().upsertAll(listOf(milk.copy(quantity = 7.0, updatedAt = T2)))
            every { sessionStore.familyId } returns "fam-2"
            pull(serverTime = T1)
        }

        assertRejectedAfterASinglePush()
    }

    /** La pantalla puede deshacer el cambio, o cambiar de familia, justo después de leer lo pendiente. */
    @Test
    fun `tras un 400 se envia lo mismo que se comparo`() = runTest {
        val milk = givenARejectedStockEdit()
        val sent = mutableListOf<Double?>()
        coEvery { api.pushSync(FAMILY_ID, any()) } answers {
            sent += secondArg<SyncPushRequestDto>().stockItems.orEmpty().single().quantity
            throw http(400)
        }

        val error = runCatching { syncWithChangeAfterComparing(milk) { database.stockDao().upsertAll(listOf(milk)) } }.exceptionOrNull()

        assertEquals(400, (error as? HttpException)?.code())

        assertEquals(listOf(5.0, 7.0), sent)
    }

    @Test
    fun `tras un 400 no se repite si se cambia de familia al leer lo pendiente`() = runTest {
        val milk = givenARejectedStockEdit()

        val error = runCatching { syncWithChangeAfterComparing(milk) { every { sessionStore.familyId } returns "fam-2" } }.exceptionOrNull()

        assertEquals(400, (error as? HttpException)?.code())

        coVerify(exactly = 1) { api.pushSync(any(), any()) }
    }

    /** Sincroniza con [milk] editada durante la descarga y [change] justo tras la primera lectura de lo pendiente. */
    private suspend fun syncWithChangeAfterComparing(milk: StockItemEntity, change: suspend () -> Unit) {
        var readsSincePull = -1
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } coAnswers {
            database.stockDao().upsertAll(listOf(milk.copy(quantity = 7.0, updatedAt = T2)))
            readsSincePull = 0
            pull(serverTime = T1)
        }
        val room = RoomTransactor(database)
        SyncRepository(api, database, sessionStore, object : Transactor {
            override suspend fun <R> run(block: suspend () -> R): R = room.run(block).also {
                // 1: aplicar la descarga; 2: leer lo pendiente
                if (readsSincePull >= 0 && ++readsSincePull == 2) change()
            }
        }).pushThenPull()
    }

    @Test
    fun `si se cancela durante una subida que falla no se pide la descarga`() = runTest {
        for (error in listOf(http(409), http(400), IOException("sin red"))) {
            givenARejectedStockEdit()
            val sent = CompletableDeferred<Unit>()
            val answer = CompletableDeferred<Unit>()
            coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns pull(serverTime = T1)
            coEvery { api.pushSync(FAMILY_ID, any()) } coAnswers {
                sent.complete(Unit)
                answer.await()
                throw error
            }
            var ended: Throwable? = null

            val upload = launch { ended = runCatching { repository.pushThenPull() }.exceptionOrNull() }
            sent.await()
            upload.cancel()
            answer.complete(Unit)
            upload.join()

            assertTrue("con $error acabó en $ended", ended is CancellationException)
        }
        coVerify(exactly = 0) { api.pullSync(any(), any(), any()) }
    }

    private suspend fun givenARejectedStockEdit(): StockItemEntity {
        cursor = T0
        coEvery { api.pushSync(FAMILY_ID, any()) } throws http(400)
        return StockItemEntity("s-1", FAMILY_ID, "Leche", 5.0, null, null, null, null, T0, T1, -1L, false)
            .also { database.stockDao().upsertAll(listOf(it)) }
    }

    private suspend fun assertRejectedAfterASinglePush() {
        assertEquals(400, (runCatching { repository.pushThenPull() }.exceptionOrNull() as? HttpException)?.code())
        coVerify(exactly = 1) { api.pushSync(any(), any()) }
    }

    /** Lo que hace la aplicación al salir (vacía sesión y Room) y al volver a entrar con la misma cuenta. */
    private fun logOutAndBackIn() {
        generation++
        cursor = null
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    @Test
    fun `un segundo 409 seguido no entra en bucle`() = runTest {
        givenOfflineEditsAndAnotherMembersChange()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns serverState(serverTime = T1)

        repository.pushThenPull()

        coVerify(exactly = 2) { api.pushSync(FAMILY_ID, any()) }
        coVerify(exactly = 1) { api.pullSync(FAMILY_ID, any(), any()) }
        assertEquals(5.0, database.stockDao().observeStock(FAMILY_ID).first().single().quantity)
    }

    @Test
    fun `tras un 409 no se repite la subida con la sesion de otra persona`() = runTest {
        givenOfflineEditsAndAnotherMembersChange()
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers {
            every { sessionStore.userId } returns "user-2"
            serverState(serverTime = T1)
        }

        repository.pushThenPull()

        coVerify(exactly = 1) { api.pushSync(any(), any()) }
    }

    @Test
    fun `se sabe si queda algo sin subir de la familia`() = runTest {
        suspend fun hasPending(familyId: String) = database.pendingSyncDao().observePending(familyId).first().isNotEmpty()
        assertEquals(false, hasPending(FAMILY_ID))

        database.shoppingListDao().upsertAll(listOf(
            ShoppingListEntity("l-1", FAMILY_ID, "Semana", null, null, null, false, T0, T0, 1L, false)))
        assertEquals("lo que ya está en el servidor no cuenta", false, hasPending(FAMILY_ID))

        database.shoppingListItemDao().upsertAll(listOf(
            ShoppingListItemEntity("p-1", "l-1", 1, "Pan", null, null, false, null, T0, T0, 0L, false)))
        assertEquals(true, hasPending(FAMILY_ID))
        assertEquals("lo de otra familia no cuenta", false, hasPending("fam-2"))

        // Los productos de una lista borrada no se suben: el servidor los borra con ella
        database.shoppingListDao().upsertAll(listOf(
            ShoppingListEntity("l-1", FAMILY_ID, "Semana", null, null, null, false, T0, T0, 2L, true)))
        assertEquals(false, hasPending(FAMILY_ID))

        database.familyNoteDao().upsertAll(listOf(
            FamilyNoteEntity("n-1", FAMILY_ID, null, null, "Nota", "Mía", false, T0, T1, -1L, true)))
        assertEquals("un borrado sin subir también cuenta", true, hasPending(FAMILY_ID))
    }

    /** -Long.MAX_VALUE: filas de la aplicación 1.4.1 que aún no se sabe si se subieron. */
    @Test
    fun `cuenta lo pendiente de recetas, despensa y favoritos y lo heredado de la version anterior`() = runTest {
        suspend fun counts(what: String, save: suspend (Long) -> Unit) {
            for (version in listOf(0L, -1L, UNRESOLVED_SYNC_VERSION)) {
                save(version)
                assertEquals("$what con versión $version", true, repository.hasPending())
            }
            save(1L)
            assertEquals("$what ya subido", false, repository.hasPending())
        }
        counts("receta") {
            database.recipeDao().upsertAll(listOf(RecipeEntity("r-1", FAMILY_ID, "Tarta", null, null, null, null, null, T0, T0, it, false)))
        }
        counts("despensa") {
            database.stockDao().upsertAll(listOf(StockItemEntity("s-1", FAMILY_ID, "Leche", 1.0, null, null, null, null, T0, T0, it, false)))
        }
        counts("favorito") {
            database.favoriteRecipeDao().upsertAll(listOf(FavoriteRecipeEntity("f-1", FAMILY_ID, "r-1", null, T0, T0, it, false)))
        }
    }

    /** Volver a recibir una copia sin cambios no es un conflicto: retener el cursor la repetiría siempre. */
    @Test
    fun `ingredientes y pasos que se repiten no retienen el cursor`() = runTest {
        val asked = mutableListOf<String?>()
        val times = listOf(T0, T1, T2)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } answers {
            asked += secondArg<String?>()
            recipeWithContent(serverTime = times[asked.size - 1])
        }

        repeat(3) { repository.pushThenPull() }

        assertEquals(listOf(null, T0, T1), asked)
        assertEquals(T2, cursor)
        coVerify(exactly = 0) { api.pushSync(any(), any()) }
    }

    @Test
    fun `el borrado de un ingrediente se aplica`() = runTest {
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns recipeWithContent(serverTime = T0)
        coEvery { api.pullSync(FAMILY_ID, T0, any()) } returns pull(
            serverTime = T1, ingredients = listOf(ingredientDto(syncVersion = 2L, deleted = true))
        )

        repeat(2) { repository.pushThenPull() }

        assertEquals(emptyList<String>(), database.recipeIngredientDao().observeIngredients("r-1", FAMILY_ID).first().map { it.id })
        assertEquals(T1, cursor)
    }

    /** El alta llegó y su respuesta se perdió: el servidor ya lo tiene, y eso no retiene el avance. */
    @Test
    fun `lo creado sin red que el servidor ya tiene se da por subido`() = runTest {
        database.recipeDao().upsertAll(listOf(
            RecipeEntity("r-1", FAMILY_ID, "Tarta", null, null, null, null, null, T0, T0, 0L, false)))
        database.recipeIngredientDao().upsertAll(listOf(
            RecipeIngredientEntity("i-1", "r-1", 1, "Harina mía", null, null, null, T0, T0, 0L, false)))
        coEvery { api.pullSync(FAMILY_ID, null, any()) } returns recipeWithContent(serverTime = T1)

        repository.pullOnce()

        assertEquals(2L, database.recipeDao().findByIdForFamily("r-1", FAMILY_ID)!!.syncVersion)
        assertEquals("Harina", database.recipeIngredientDao().findByRecipeIds(listOf("r-1")).single().name)
        assertEquals(T1, cursor)
    }

    /** Sin permiso para editar, lo pendiente no subirá nunca: no puede dejar parado el avance. */
    @Test
    fun `con la subida prohibida lo que otro cambio se aplica y el avance sigue`() = runTest {
        givenOfflineEditsAndAnotherMembersChange()
        coEvery { api.pushSync(FAMILY_ID, any()) } throws
            HttpException(Response.error<Any>(403, "{}".toResponseBody(null)))
        coEvery { api.pullSync(FAMILY_ID, T0, any()) } returns serverState(serverTime = T1)

        assertEquals(403, (runCatching { repository.pushThenPull() }.exceptionOrNull() as HttpException).code())

        assertEquals("Pan integral", database.shoppingListItemDao().findByIds(listOf("p-1")).single().name)
        assertEquals("lo que nadie más tocó se conserva", 5.0, database.stockDao().observeStock(FAMILY_ID).first().single().quantity)
        assertEquals(T1, cursor)
    }

    private suspend fun givenOfflineEditsAndAnotherMembersChange() {
        cursor = T0
        database.stockDao().upsertAll(listOf(
            StockItemEntity("s-1", FAMILY_ID, "Leche", 5.0, null, null, null, null, T0, T1, -1L, false)))
        database.familyNoteDao().upsertAll(listOf(
            FamilyNoteEntity("n-1", FAMILY_ID, null, null, "Nota", "Mía", false, T0, T1, -1L, false)))
        database.shoppingListDao().upsertAll(listOf(
            ShoppingListEntity("l-1", FAMILY_ID, "Semana", null, null, null, false, T0, T0, 1L, false)))
        database.shoppingListItemDao().upsertAll(listOf(
            ShoppingListItemEntity("p-1", "l-1", 1, "Pan mío", null, null, false, null, T0, T0, -1L, false)))
        coEvery { api.pushSync(FAMILY_ID, any()) } throws
            HttpException(Response.error<Any>(409, "{}".toResponseBody(null)))
    }

    private suspend fun assertOfflineEditsSurviveAndAreUploaded() {
        assertEquals("Pan integral", database.shoppingListItemDao().findByIds(listOf("p-1")).single().name)
        val uploaded = mutableListOf<SyncPushRequestDto>()
        coEvery { api.pushSync(FAMILY_ID, capture(uploaded)) } returns pull(serverTime = T2)
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } returns pull(serverTime = T2)

        repository.pushThenPull()

        assertEquals(5.0, uploaded.single().stockItems.orEmpty().single().quantity)
        assertEquals("Mía", uploaded.single().familyNotes.orEmpty().single().body)
    }

    private fun http(code: Int) = HttpException(Response.error<Any>(code, "{}".toResponseBody(null)))

    /** El servidor confirma justo lo que se le envió, en la versión [version]. */
    private fun uploaded(request: SyncPushRequestDto, serverTime: String, version: Long = 2L) = pull(
        serverTime = serverTime,
        stockItems = request.stockItems.orEmpty().map {
            StockItemDto(it.id, FAMILY_ID, it.name!!, it.quantity, null, null, null, null, T0, T2, version, false) },
        familyNotes = request.familyNotes.orEmpty().map {
            FamilyNoteDto(it.id, FAMILY_ID, null, null, it.title!!, it.body!!, false, T0, T2, version, false) },
        shoppingListItems = request.shoppingListItems.orEmpty().map {
            ShoppingListItemDto(it.id, it.shoppingListId, 1, it.name!!, null, null, false, null, T0, T2, version, false) }
    )

    private fun serverState(serverTime: String) = pull(
        serverTime = serverTime,
        stockItems = listOf(StockItemDto("s-1", FAMILY_ID, "Leche", 1.0, null, null, null, null, T0, T0, 1L, false)),
        familyNotes = listOf(FamilyNoteDto("n-1", FAMILY_ID, null, null, "Nota", "Vieja", false, T0, T0, 1L, false)),
        shoppingListItems = listOf(
            ShoppingListItemDto("p-1", "l-1", 1, "Pan integral", null, null, false, null, T0, T1, 2L, false))
    )

    private fun recipeWithContent(serverTime: String) = pull(
        serverTime = serverTime,
        recipes = listOf(RecipeDto("r-1", FAMILY_ID, "Tarta", null, null, null, null, null, T0, T0, 2L, false)),
        ingredients = listOf(ingredientDto(syncVersion = 1L)),
        steps = listOf(RecipeStepDto("st-1", "r-1", 1, "Mezclar", null, T0, T0, 1L, false))
    )

    private fun ingredientDto(syncVersion: Long, deleted: Boolean = false) =
        RecipeIngredientDto("i-1", "r-1", 1, "Harina", null, null, null, T0, T0, syncVersion, deleted)

    private fun pull(
        serverTime: String,
        recipes: List<RecipeDto> = emptyList(),
        ingredients: List<RecipeIngredientDto> = emptyList(),
        steps: List<RecipeStepDto> = emptyList(),
        stockItems: List<StockItemDto> = emptyList(),
        shoppingListItems: List<ShoppingListItemDto> = emptyList(),
        familyNotes: List<FamilyNoteDto> = emptyList()
    ) = SyncPullDto(
        serverTime = serverTime, recipes = recipes, ingredients = ingredients, steps = steps,
        stockItems = stockItems, menuItems = null, shoppingLists = null, shoppingListItems = shoppingListItems,
        favoriteRecipes = null, familyNotes = familyNotes, recipePhotos = null, hasMore = false, nextSince = null
    )

    private companion object {
        const val FAMILY_ID = "fam-1"
        const val T0 = "2026-12-22T10:00:00Z"
        const val T1 = "2026-12-22T10:01:00Z"
        const val T2 = "2026-12-22T10:02:00Z"
    }
}
