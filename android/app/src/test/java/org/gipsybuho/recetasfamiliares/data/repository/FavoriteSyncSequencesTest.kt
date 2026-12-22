package org.gipsybuho.recetasfamiliares.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import java.time.Instant
import java.util.UUID
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.local.FavoriteRecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.FavoriteRecipeDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncFavoriteRecipePushItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPullDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPushRequestDto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.HttpException
import retrofit2.Response

/**
 * Una sola persona marca y quita el favorito de una receta con red, sin ella, perdiendo la respuesta y
 * mientras se sincroniza, en todos los órdenes posibles. Nadie más interviene, así que lo último que
 * hizo tiene que quedar igual en el móvil y en el servidor, y sin nada pendiente de subir.
 *
 * Queda fuera un residuo conocido (CONTINUAR.md): marcar, que la petición llegue pero se pierda su respuesta,
 * y quitarlo antes de volver a sincronizar. Aquí consta como nunca subido y se olvida, y el servidor lo
 * devuelve en la siguiente descarga.
 */
@RunWith(RobolectricTestRunner::class)
class FavoriteSyncSequencesTest {

    private enum class Step {
        TOGGLE_OFFLINE, TOGGLE_ONLINE, TOGGLE_WITH_LOST_RESPONSE,
        SYNC, SYNC_WITH_LOST_RESPONSE,
        TOGGLE_OFFLINE_WHILE_SYNCING, TOGGLE_ONLINE_WHILE_SYNCING, TOGGLE_ONLINE_BEFORE_THE_PUSH_ARRIVES
    }

    private enum class Start { NEVER_MARKED, MARKED, REMOVED }

    private val api = mockk<RecetasApi>()
    private val sessionStore = mockk<SessionStore>()
    private lateinit var database: RecetasDatabase
    private lateinit var sync: SyncRepository
    private lateinit var favorites: FavoriteRepository
    private var cursor: String? = null
    private var server = Server()

    /** Se marcó, pudo llegar al servidor y aquí no se sabe; y, además, se quitó sin haberlo sabido. */
    private var markUnanswered = false
    private var knownResidue = false
    private var online = true
    private var loseResponse = false
    private var beforeServer: (suspend () -> Unit)? = null
    private var beforeResponse: (suspend () -> Unit)? = null

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), RecetasDatabase::class.java
        ).allowMainThreadQueries().build()
        every { sessionStore.familyId } returns FAMILY_ID
        every { sessionStore.familyIdFlow } returns MutableStateFlow(FAMILY_ID)
        every { sessionStore.userId } returns "user-1"
        every { sessionStore.cacheGeneration } returns 0
        every { sessionStore.lastSyncTimeFor(FAMILY_ID) } answers { cursor }
        every { sessionStore.setLastSyncTime(FAMILY_ID, any(), any()) } answers { cursor = secondArg() }
        val transactor = RoomTransactor(database)
        sync = SyncRepository(api, database, sessionStore, transactor)
        favorites = FavoriteRepository(api, database, sessionStore, transactor)
        coEvery { api.addFavorite(FAMILY_ID, any()) } coAnswers { call { server.mark() } }
        coEvery { api.removeFavorite(FAMILY_ID, any()) } coAnswers { call { server.remove(secondArg()) } }
        coEvery { api.pushSync(FAMILY_ID, any()) } coAnswers {
            val residueBefore = knownResidue
            takeBeforeServer()?.invoke()
            val acks = call { server.push(secondArg<SyncPushRequestDto>().favoriteRecipes.orEmpty()) }
            markUnanswered = false
            knownResidue = residueBefore
            takeBeforeResponse()?.invoke()
            page(acks)
        }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } coAnswers {
            val since: String? = secondArg()
            val response = call { page(server.changedSince(since)) }
            takeBeforeResponse()?.invoke()
            response
        }
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun `queda como la persona lo dejo si nunca se habia marcado`() = playAllFrom(Start.NEVER_MARKED)

    @Test
    fun `queda como la persona lo dejo si estaba marcado`() = playAllFrom(Start.MARKED)

    @Test
    fun `queda como la persona lo dejo si se habia quitado`() = playAllFrom(Start.REMOVED)

    private fun playAllFrom(start: Start) = runTest(timeout = 5.minutes) {
        val sequences = sequencesOf(SEQUENCE_LENGTH).toList()
        val failures = sequences.mapNotNull { steps ->
            runCatching { play(start, steps) }.exceptionOrNull()?.let { "$steps: ${it.message}" }
        }
        assertEquals("${failures.size} de ${sequences.size} secuencias:\n" + failures.take(12).joinToString("\n"), 0, failures.size)
    }

    private fun sequencesOf(length: Int): Sequence<List<Step>> =
        if (length == 0) sequenceOf(emptyList())
        else sequencesOf(length - 1).flatMap { head -> Step.entries.asSequence().map { head + it } }

    private suspend fun play(start: Start, steps: List<Step>) {
        reset(start)
        var wanted = start == Start.MARKED
        suspend fun toggle(withNetwork: Boolean, lost: Boolean = false) {
            wanted = !shown()
            if (!wanted && markUnanswered) knownResidue = true
            markUnanswered = wanted && lost
            online = withNetwork
            loseResponse = lost
            favorites.toggle(RECIPE_ID)
            online = true
            loseResponse = false
            assertEquals("la pantalla tras tocarlo", wanted, shown())
        }
        for (step in steps) if (!knownResidue) when (step) {
            Step.TOGGLE_OFFLINE -> toggle(withNetwork = false)
            Step.TOGGLE_ONLINE -> toggle(withNetwork = true)
            Step.TOGGLE_WITH_LOST_RESPONSE -> toggle(withNetwork = true, lost = true)
            Step.SYNC -> trySync()
            Step.SYNC_WITH_LOST_RESPONSE -> {
                val marked = database.favoriteRecipeDao().findPendingCreate(FAMILY_ID).isNotEmpty()
                loseResponse = true
                trySync()
                loseResponse = false
                if (marked) markUnanswered = true
            }
            Step.TOGGLE_OFFLINE_WHILE_SYNCING -> trySync { beforeResponse = { toggle(withNetwork = false) } }
            Step.TOGGLE_ONLINE_WHILE_SYNCING -> trySync { beforeResponse = { toggle(withNetwork = true) } }
            Step.TOGGLE_ONLINE_BEFORE_THE_PUSH_ARRIVES -> trySync { beforeServer = { toggle(withNetwork = true) } }
        }
        if (knownResidue) return
        repeat(2) { trySync() }

        assertEquals("en el servidor", wanted, server.isMarked)
        assertEquals("en el móvil", wanted, shown())
        val dao = database.favoriteRecipeDao()
        assertEquals("sin subir", emptyList<FavoriteRecipeEntity>(), dao.findPendingCreate(FAMILY_ID) + dao.findPendingDelete(FAMILY_ID))
    }

    private suspend fun reset(start: Start) {
        markUnanswered = false
        knownResidue = false
        database.favoriteRecipeDao().deleteByRecipeId(RECIPE_ID)
        cursor = null
        server = Server()
        database.recipeDao().upsertAll(listOf(
            RecipeEntity(RECIPE_ID, FAMILY_ID, "Tarta", null, null, null, null, null, START, START, 1L, false)))
        if (start != Start.NEVER_MARKED) server.mark()
        if (start == Start.REMOVED) server.remove(server.changedSince(null).single().id)
        sync.pushThenPull()
    }

    private suspend fun trySync(prepare: () -> Unit = {}) {
        prepare()
        try {
            sync.pushThenPull()
        } catch (_: IOException) {
            // Respuesta perdida: el worker lo repetirá
        } finally {
            beforeServer = null
            beforeResponse = null
        }
    }

    /** Lo mismo que FavoriteRepository.isFavorite, sin abrir un observador en cada una de las miles de lecturas. */
    private suspend fun shown() = database.favoriteRecipeDao().findAllByRecipeId(RECIPE_ID, FAMILY_ID).isNotEmpty()

    private fun takeBeforeServer() = beforeServer.also { beforeServer = null }
    private fun takeBeforeResponse() = beforeResponse.also { beforeResponse = null }

    /** Sin red no llega al servidor; con la respuesta perdida llega, pero el móvil no se entera. */
    private fun <T> call(action: () -> T): T {
        if (!online) throw IOException("sin red")
        val result = action()
        if (loseResponse) throw IOException("respuesta perdida")
        return result
    }

    private fun page(favoriteRecipes: List<FavoriteRecipeDto>) = SyncPullDto(
        serverTime = server.now(), recipes = emptyList(), ingredients = emptyList(), steps = emptyList(), stockItems = null,
        menuItems = null, shoppingLists = null, shoppingListItems = null, favoriteRecipes = favoriteRecipes,
        familyNotes = null, recipePhotos = null, hasMore = false, nextSince = null
    )

    /**
     * El favorito de la receta tal como lo trata el backend: FavoriteRecipeService por REST y
     * SyncService.upsertFavoriteRecipe en las subidas, con una sola fila por familia y receta.
     */
    private class Server {
        private data class Row(val id: String, val version: Long, val deleted: Boolean, val updatedAt: Instant)

        private var row: Row? = null
        private var clock = Instant.parse(START)

        val isMarked get() = row?.deleted == false

        fun now(): String {
            clock = clock.plusSeconds(1)
            return clock.toString()
        }

        fun mark(): FavoriteRecipeDto = write(row?.id ?: UUID.randomUUID().toString(), deleted = false)

        fun remove(id: String) {
            if (row?.id != id || row?.deleted == true) throw http(404)
            write(id, deleted = true)
        }

        fun changedSince(since: String?): List<FavoriteRecipeDto> =
            listOfNotNull(row?.takeIf { since == null || it.updatedAt > Instant.parse(since) }?.toDto())

        fun push(items: List<SyncFavoriteRecipePushItemDto>): List<FavoriteRecipeDto> {
            val before = row
            val answers = linkedMapOf<String, FavoriteRecipeDto>()
            try {
                items.sortedByDescending { it.deleted }.flatMap(::upsert).forEach { answers[it.id] = it }
            } catch (e: HttpException) {
                row = before
                throw e
            }
            return answers.values.toList()
        }

        private fun upsert(item: SyncFavoriteRecipePushItemDto): List<FavoriteRecipeDto> {
            val current = row
            if (current?.id != item.id) return when {
                item.deleted -> emptyList()
                current == null -> listOf(write(item.id, deleted = false))
                else -> listOf(
                    if (current.deleted) write(current.id, deleted = false) else current.toDto(),
                    Row(item.id, 1L, true, Instant.parse(now())).toDto()
                )
            }
            if (item.baseSyncVersion != null && item.baseSyncVersion != current.version) throw http(409)
            val unchanged = current.deleted && (item.deleted || item.baseSyncVersion == null)
            return listOf(if (unchanged) current.toDto() else write(item.id, item.deleted))
        }

        private fun write(id: String, deleted: Boolean): FavoriteRecipeDto =
            Row(id, (row?.version ?: 0L) + 1, deleted, Instant.parse(now())).also { row = it }.toDto()

        private fun Row.toDto() =
            FavoriteRecipeDto(id, FAMILY_ID, RECIPE_ID, "Tarta", START, updatedAt.toString(), version, deleted)

        private fun http(code: Int) = HttpException(Response.error<Unit>(code, "".toResponseBody()))
    }

    private companion object {
        const val FAMILY_ID = "fam-1"
        const val RECIPE_ID = "r-1"
        const val START = "2026-12-20T10:00:00Z"
        const val SEQUENCE_LENGTH = 3
    }
}
