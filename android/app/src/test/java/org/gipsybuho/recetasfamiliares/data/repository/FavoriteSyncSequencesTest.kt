package org.gipsybuho.recetasfamiliares.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.mockk.clearMocks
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
 * mientras se sincroniza, en todos los órdenes posibles. Si nadie más interviene, lo último que hizo tiene
 * que quedar igual en el móvil y en el servidor, y sin nada pendiente de subir. Si después otra persona
 * la marca o la quita, tiene que quedar como la dejó ella.
 * Son 512 secuencias por punto de partida, y una clase para cada uno, para que corran a la vez.
 */
@RunWith(RobolectricTestRunner::class)
abstract class FavoriteSyncSequences internal constructor(private val start: Start) {

    private enum class Step {
        TOGGLE, SYNC, SYNC_WITH_LOST_RESPONSE, TOGGLE_WHILE_SYNCING, TOGGLE_BEFORE_THE_PUSH_ARRIVES,
        TOGGLE_BEFORE_A_PUSH_WITH_LOST_RESPONSE, SYNC_WHILE_TOGGLING, TOGGLE_WHILE_PULLING
    }

    private enum class Afterwards { NOTHING, MARKED_BY_ANOTHER, REMOVED_BY_ANOTHER }

    internal enum class Start { NEVER_MARKED, MARKED, REMOVED }

    private val api = mockk<RecetasApi>()
    private val sessionStore = mockk<SessionStore>()
    private lateinit var database: RecetasDatabase
    private lateinit var sync: SyncRepository
    private lateinit var favorites: FavoriteRepository
    private var cursor: String? = null
    private var server = Server()

    private var loseResponse = false
    private var beforeWriting: (suspend () -> Unit)? = null
    private var beforeServer: (suspend () -> Unit)? = null
    private var beforeResponse: (suspend () -> Unit)? = null
    private var beforePage: (suspend () -> Unit)? = null
    private var pushed = false

    /** Veces que se tocó, y cuántas de ellas ya había recibido el servidor en la última subida. */
    private var toggles = 0
    private var received = 0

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
        favorites = FavoriteRepository(database, sessionStore, object : Transactor {
            override suspend fun <R> run(block: suspend () -> R): R {
                beforeWriting.also { beforeWriting = null }?.invoke()
                return transactor.run(block)
            }
        })
        coEvery { api.pushSync(FAMILY_ID, any()) } coAnswers {
            pushed = true
            val included = toggles
            takeBeforeServer()?.invoke()
            val acks = call { server.push(secondArg<SyncPushRequestDto>().favoriteRecipes.orEmpty()).also { received = included } }
            takeBeforeResponse()?.invoke()
            page(acks)
        }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } coAnswers {
            val since: String? = secondArg()
            // Si se descarga para subir después, lo que se pierde o se retrasa es la respuesta de la subida
            if (!pushed && database.favoriteRecipeDao().findPendingCreate(FAMILY_ID).isNotEmpty()) {
                page(server.changedSince(since)).also { takeBeforePage()?.invoke() }
            } else {
                val response = call { page(server.changedSince(since)) }
                takeBeforeResponse()?.invoke()
                takeBeforePage()?.invoke()
                response
            }
        }
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun `queda como la persona lo dejo`() = checkAll(Afterwards.NOTHING)

    @Test
    fun `queda marcada si otra persona la marca despues`() = checkAll(Afterwards.MARKED_BY_ANOTHER)

    @Test
    fun `queda sin marcar si otra persona la quita despues`() = checkAll(Afterwards.REMOVED_BY_ANOTHER)

    private fun checkAll(afterwards: Afterwards) = runTest(timeout = 5.minutes) {
        val sequences = sequencesOf(SEQUENCE_LENGTH).toList()
        val failures = sequences.mapNotNull { steps ->
            runCatching { play(start, steps, afterwards) }.exceptionOrNull()?.let { "$steps: ${it.message}" }
        }
        assertEquals("${failures.size} de ${sequences.size} secuencias:\n" + failures.take(12).joinToString("\n"), 0, failures.size)
    }

    private fun sequencesOf(length: Int): Sequence<List<Step>> =
        if (length == 0) sequenceOf(emptyList())
        else sequencesOf(length - 1).flatMap { head -> Step.entries.asSequence().map { head + it } }

    private suspend fun play(start: Start, steps: List<Step>, afterwards: Afterwards) {
        reset(start)
        var wanted = start == Start.MARKED
        suspend fun toggle() {
            wanted = !shown()
            favorites.toggle(RECIPE_ID)
            toggles++
            beforeWriting = null
            assertEquals("la pantalla tras tocarlo", wanted, shown())
        }
        for (step in steps) when (step) {
            Step.TOGGLE -> toggle()
            Step.SYNC -> trySync()
            Step.SYNC_WITH_LOST_RESPONSE -> {
                loseResponse = true
                trySync()
                loseResponse = false
            }
            Step.TOGGLE_WHILE_SYNCING -> trySync { beforeResponse = { toggle() } }
            Step.TOGGLE_BEFORE_THE_PUSH_ARRIVES -> trySync { beforeServer = { toggle() } }
            Step.TOGGLE_BEFORE_A_PUSH_WITH_LOST_RESPONSE -> {
                loseResponse = true
                trySync { beforeServer = { toggle() } }
                loseResponse = false
            }
            Step.TOGGLE_WHILE_PULLING -> trySync { beforePage = { toggle() } }
            Step.SYNC_WHILE_TOGGLING -> {
                beforeWriting = { trySync() }
                toggle()
            }
        }
        when (afterwards) {
            Afterwards.NOTHING -> Unit
            Afterwards.MARKED_BY_ANOTHER -> {
                server.markAgain()
                wanted = true
            }
            Afterwards.REMOVED_BY_ANOTHER -> {
                // Si lo último que se tocó aquí aún no ha llegado, es posterior a lo que ve la otra persona
                if (!server.isMarked || received != toggles) return
                server.removeMark()
                wanted = false
            }
        }
        repeat(2) { trySync() }

        assertEquals("en el servidor", wanted, server.isMarked)
        assertEquals("en el móvil", wanted, shown())
        val dao = database.favoriteRecipeDao()
        assertEquals("sin subir", emptyList<FavoriteRecipeEntity>(), dao.findPendingCreate(FAMILY_ID) + dao.findPendingDelete(FAMILY_ID))
    }

    private suspend fun reset(start: Start) {
        // MockK guarda cada llamada: con tantas secuencias agota la memoria
        clearMocks(api, sessionStore, answers = false)
        database.openHelper.writableDatabase.execSQL("DELETE FROM favorite_recipes")
        database.openHelper.writableDatabase.execSQL("DELETE FROM sent_changes")
        cursor = null
        server = Server()
        toggles = 0
        received = 0
        database.recipeDao().upsertAll(listOf(
            RecipeEntity(RECIPE_ID, FAMILY_ID, "Tarta", null, null, null, null, null, START, START, 1L, false)))
        if (start != Start.NEVER_MARKED) server.mark()
        if (start == Start.REMOVED) server.remove(server.changedSince(null).single().id)
        sync.pushThenPull()
    }

    private suspend fun trySync(prepare: () -> Unit = {}) {
        prepare()
        pushed = false
        try {
            sync.pushThenPull()
        } catch (_: IOException) {
            // Respuesta perdida: el worker lo repetirá
        } finally {
            beforeServer = null
            beforeResponse = null
            beforePage = null
        }
    }

    /** Lo mismo que FavoriteRepository.isFavorite, sin abrir un observador en cada una de las miles de lecturas. */
    private suspend fun shown() = database.favoriteRecipeDao().findAllByRecipeId(RECIPE_ID, FAMILY_ID).isNotEmpty()

    private fun takeBeforeServer() = beforeServer.also { beforeServer = null }
    private fun takeBeforeResponse() = beforeResponse.also { beforeResponse = null }
    private fun takeBeforePage() = beforePage.also { beforePage = null }

    /** Con la respuesta perdida la petición llega al servidor, pero el móvil no se entera. */
    private fun <T> call(action: () -> T): T {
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
            // La hora real, como el móvil: así también se prueba qué fue antes, si quitarlo aquí o escribirlo allí
            clock = maxOf(clock.plusNanos(1000), Instant.now())
            return clock.toString()
        }

        fun mark(): FavoriteRecipeDto = write(row?.id ?: UUID.randomUUID().toString(), deleted = false)

        /** Si ya estaba marcado, lo quita antes: así es otra marca y no la que hubiera. */
        fun markAgain() {
            if (isMarked) removeMark()
            mark()
        }

        fun removeMark() = remove(row!!.id)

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

class NeverMarkedFavoriteSyncSequencesTest : FavoriteSyncSequences(FavoriteSyncSequences.Start.NEVER_MARKED)

class MarkedFavoriteSyncSequencesTest : FavoriteSyncSequences(FavoriteSyncSequences.Start.MARKED)

class RemovedFavoriteSyncSequencesTest : FavoriteSyncSequences(FavoriteSyncSequences.Start.REMOVED)
