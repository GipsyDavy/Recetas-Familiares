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
 * Una persona marca y quita el favorito de una receta con red, sin ella, perdiendo la petición o la respuesta y
 * mientras se sincroniza, en todos los órdenes posibles, sepa o no lo que otra había hecho antes. Lo último que se hizo
 * tiene que quedar igual en el móvil y en el servidor, y sin nada pendiente de subir. Si después otra persona
 * la marca o la quita, tiene que quedar como la dejó ella.
 * Son 2197 secuencias de tres pasos y 6561 de cuatro por punto de partida, y una clase para cada uno, para que corran a la
 * vez. Las de cuatro dejan fuera los momentos exactos en que se toca mientras se sincroniza. Las que empiezan igual
 * comparten esos pasos: se guarda cómo estaba todo y se vuelve ahí. Si dos llegan al mismo estado, salvo identificadores
 * y horas exactas, lo que sigue es igual y se prueba una vez.
 */
@RunWith(RobolectricTestRunner::class)
abstract class FavoriteSyncSequences internal constructor(private val start: Start) {

    private enum class Step {
        TOGGLE, SYNC, SYNC_WITH_LOST_RESPONSE, TOGGLE_WHILE_SYNCING, TOGGLE_BEFORE_THE_PUSH_ARRIVES,
        TOGGLE_BEFORE_A_PUSH_WITH_LOST_RESPONSE, SYNC_WHILE_TOGGLING, TOGGLE_WHILE_PULLING, PUSH_NEVER_ARRIVES,
        SYNC_WITHOUT_THE_LAST_PULL, TOGGLE_TWICE_WITHOUT_THE_LAST_PULL, PUSH_ARRIVES_LATE, TOGGLE_TWICE
    }

    private enum class Afterwards { NOTHING, MARKED_BY_ANOTHER, REMOVED_BY_ANOTHER }

    /** Las dos últimas, quitada aquí y cambiada después por otra persona sin que se sepa. */
    internal enum class Start { NEVER_MARKED, MARKED, REMOVED, MARKED_UNSEEN, REMOVED_UNSEEN }

    private val api = mockk<RecetasApi>()
    private val sessionStore = mockk<SessionStore> { every { session } returns "sesión" }
    private lateinit var database: RecetasDatabase
    private lateinit var sync: SyncRepository
    private lateinit var favorites: FavoriteRepository
    private var cursor: String? = null
    private var server = Server()

    private var loseResponse = false
    private var neverArrives = false
    private var losePull = false
    private var arrivesLate = false

    /** Subida que el servidor sigue procesando cuando aquí ya se ha dado por fallida, y lo que se había tocado al enviarla. */
    private var late: Pair<List<SyncFavoriteRecipePushItemDto>, Int>? = null
    private var beforeWriting: (suspend () -> Unit)? = null
    private var beforeServer: (suspend () -> Unit)? = null
    private var beforeResponse: (suspend () -> Unit)? = null
    private var beforePage: (suspend () -> Unit)? = null
    private var pushed = false

    /** Veces que se tocó, y cuántas de ellas ya había recibido el servidor en la última subida. */
    private var toggles = 0
    private var received = 0
    private var wanted = false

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
            if (neverArrives) throw IOException("no llegó")
            val items = secondArg<SyncPushRequestDto>().favoriteRecipes.orEmpty()
            finishLatePush()
            if (arrivesLate) {
                late = items to included
                throw IOException("conexión cortada")
            }
            val acks = call { server.push(items).also { received = included } }
            takeBeforeResponse()?.invoke()
            page(acks)
        }
        coEvery { api.pullSync(FAMILY_ID, any(), any()) } coAnswers {
            val since: String? = secondArg()
            if (pushed && losePull) throw IOException("sin red")
            // Si se descarga para subir después, lo que se pierde o se retrasa es la respuesta de la subida
            if (!pushed && database.favoriteRecipeDao().findPendingCreate(FAMILY_ID).isNotEmpty()) {
                pageSince(since).also { takeBeforePage()?.invoke() }
            } else {
                val response = call { pageSince(since) }
                takeBeforeResponse()?.invoke()
                takeBeforePage()?.invoke()
                response
            }
        }
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun `queda como lo dejo la ultima persona que lo toco`() = playAll(Step.entries, length = 3, sequences = 2197)

    @Test
    fun `tampoco se pierde al repetirlo tras varios envios fallidos`() = playAll(
        listOf(Step.TOGGLE, Step.TOGGLE_TWICE, Step.SYNC, Step.SYNC_WITH_LOST_RESPONSE, Step.PUSH_NEVER_ARRIVES, Step.PUSH_ARRIVES_LATE,
            Step.TOGGLE_BEFORE_THE_PUSH_ARRIVES, Step.TOGGLE_BEFORE_A_PUSH_WITH_LOST_RESPONSE, Step.SYNC_WITHOUT_THE_LAST_PULL),
        length = 4, sequences = 6561)

    /** Queda apuntado un envío de una marca y hay otra, con distinto identificador, quitada sin subir: no son la misma. */
    @Test
    fun `el envio de una marca no hace dudar de otra`() = runTest {
        reset(Start.REMOVED)
        listOf(Step.TOGGLE, Step.PUSH_NEVER_ARRIVES, Step.TOGGLE, Step.SYNC, Step.TOGGLE_TWICE).forEach { play(it) }

        assertEquals(false, looksLikeOurLostMark())

        finish(Afterwards.MARKED_BY_ANOTHER)
    }

    private fun playAll(choices: List<Step>, length: Int, sequences: Int) = runTest(timeout = 10.minutes) {
        reset(start)
        val failures = mutableListOf<String>()
        playFrom(emptyList(), choices, length, failures)
        assertEquals("${failures.size} fallos:\n" + failures.take(12).joinToString("\n"), 0, failures.size)
        assertEquals("secuencias completas", sequences, played)
    }

    private var played = 0
    private val seen = mutableSetOf<Pair<Int, String>>()

    private suspend fun playFrom(steps: List<Step>, choices: List<Step>, length: Int, failures: MutableList<String>) {
        val depth = steps.size
        if (!seen.add(depth to state())) {
            played += (depth until length).fold(1) { sequences, _ -> sequences * choices.size }
            return
        }
        val before = save(depth)
        if (depth == length) {
            played++
            for (afterwards in Afterwards.entries) {
                if (afterwards.ordinal > 0) restore(depth, before)
                runCatching { finish(afterwards) }.onFailure { failures += "$steps, $afterwards: ${it.message}" }
            }
        } else for ((index, step) in choices.withIndex()) {
            if (index > 0) restore(depth, before)
            runCatching { play(step) }
                .onSuccess { playFrom(steps + step, choices, length, failures) }
                .onFailure { failures += "${steps + step}: ${it.message}" }
        }
    }

    private suspend fun toggle() {
        wanted = !shown()
        favorites.toggle(RECIPE_ID)
        toggles++
        beforeWriting = null
        assertEquals("la pantalla tras tocarlo", wanted, shown())
    }

    private suspend fun play(step: Step) {
        when (step) {
            Step.TOGGLE -> toggle()
            Step.TOGGLE_TWICE -> repeat(2) { toggle() }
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
                // Si esa sincronización trae lo que hizo otra persona, se toca sobre lo que trajo
                beforeWriting = {
                    trySync()
                    wanted = !shown()
                }
                toggle()
            }
            Step.PUSH_NEVER_ARRIVES -> {
                neverArrives = true
                trySync()
                neverArrives = false
            }
            Step.SYNC_WITHOUT_THE_LAST_PULL -> {
                losePull = true
                trySync()
                losePull = false
            }
            Step.TOGGLE_TWICE_WITHOUT_THE_LAST_PULL -> {
                losePull = true
                trySync { beforeServer = { repeat(2) { toggle() } } }
                losePull = false
            }
            Step.PUSH_ARRIVES_LATE -> {
                arrivesLate = true
                trySync()
                arrivesLate = false
            }
        }
        // Si aún no se ha tocado, puede cambiar con lo que hiciera la otra persona
        if (toggles > 0) assertEquals("la pantalla tras cada paso", wanted, shown())
    }

    private suspend fun finish(afterwards: Afterwards) {
        if (afterwards != Afterwards.NOTHING) finishLatePush()
        var ambiguous = false
        when (afterwards) {
            Afterwards.NOTHING -> Unit
            Afterwards.MARKED_BY_ANOTHER -> {
                ambiguous = looksLikeOurLostMark()
                server.markAgain()
                wanted = true
            }
            Afterwards.REMOVED_BY_ANOTHER -> {
                // Si lo último que se tocó aquí aún no ha llegado, es posterior a lo que ve la otra persona, salvo que
                // aquí ya conste que está marcada
                if (!server.isMarked || received != toggles && pending().isNotEmpty() && !(wanted && knownAsMarked())) return
                server.removeMark()
                wanted = false
            }
        }
        repeat(2) { trySync() }

        // Con una marca que no se sabe de quién es vale cualquiera de los dos finales, pero el mismo en los dos lados
        val expected = if (ambiguous) server.isMarked else wanted
        assertEquals("en el servidor", expected, server.isMarked)
        assertEquals("en el móvil", expected, shown())
        assertEquals("sin subir", emptyList<FavoriteRecipeEntity>(), pending())
    }

    /**
     * Se marcó aquí sin que llegara y se quitó. Si otra persona la marca ahora, deja la misma fila y la misma versión que habría
     * dejado aquella marca con su respuesta perdida: el móvil no puede distinguirlas. Si ya estaba marcada son dos versiones,
     * la de quitarla y la de volver a marcarla.
     */
    private suspend fun looksLikeOurLostMark(): Boolean {
        val pending = pending()
        if (pending.any { !it.deleted }) return false
        val unsent = pending.filter { it.syncVersion == 0L }.map { it.id }
        val theirs = server.version + if (server.isMarked) 2 else 1
        return database.sentChangeDao().findAll(FAMILY_ID).any { it.id in unsent && it.resultVersion == theirs }
    }

    private suspend fun knownAsMarked() =
        database.favoriteRecipeDao().findAllByRecipeId(RECIPE_ID, FAMILY_ID).any { it.syncVersion == server.version }

    private suspend fun pending() = with(database.favoriteRecipeDao()) { findPendingCreate(FAMILY_ID) + findPendingDelete(FAMILY_ID) }

    /** Todo de lo que depende lo que pase después; de las horas solo importa el orden, y de los identificadores, cuáles coinciden. */
    private fun state(): String {
        val rows = TABLES.map { table ->
            database.openHelper.writableDatabase.query("SELECT * FROM $table ORDER BY rowid").use { row ->
                buildList { while (row.moveToNext()) add((0 until row.columnCount).map { row.getString(it) }) }
            }
        }
        val text = "$server $rows $cursor $wanted ${received == toggles} ${late?.first} ${late?.second == toggles}"
        val ids = UUIDS.findAll(text).map { it.value }.distinct().toList()
        val times = TIMES.findAll(text).map { Instant.parse(it.value) }.distinct().sorted().toList()
        return text.replace(UUIDS) { "id${ids.indexOf(it.value)}" }.replace(TIMES) { "t${times.indexOf(Instant.parse(it.value))}" }
    }

    private class Saved(val server: Server, val cursor: String?, val toggles: Int, val received: Int, val wanted: Boolean,
        val late: Pair<List<SyncFavoriteRecipePushItemDto>, Int>?)

    private fun save(depth: Int): Saved {
        for (table in TABLES) {
            // Crearla cada vez obligaría a SQLite a preparar de nuevo todas las consultas
            execSql("CREATE TABLE IF NOT EXISTS saved_${depth}_$table AS SELECT * FROM $table")
            execSql("DELETE FROM saved_${depth}_$table")
            execSql("INSERT INTO saved_${depth}_$table SELECT * FROM $table")
        }
        return Saved(server.copy(), cursor, toggles, received, wanted, late)
    }

    private fun restore(depth: Int, saved: Saved) {
        // MockK guarda cada llamada: con tantas secuencias agota la memoria
        clearMocks(api, sessionStore, answers = false)
        for (table in TABLES) {
            execSql("DELETE FROM $table")
            execSql("INSERT INTO $table SELECT * FROM saved_${depth}_$table")
        }
        server = saved.server.copy()
        cursor = saved.cursor
        toggles = saved.toggles
        received = saved.received
        wanted = saved.wanted
        late = saved.late
        loseResponse = false
        neverArrives = false
        losePull = false
        arrivesLate = false
        beforeWriting = null
    }

    private fun execSql(sql: String) = database.openHelper.writableDatabase.execSQL(sql)

    private suspend fun reset(start: Start) {
        cursor = null
        server = Server()
        database.recipeDao().upsertAll(listOf(
            RecipeEntity(RECIPE_ID, FAMILY_ID, "Tarta", null, null, null, null, null, START, START, 1L, false)))
        if (start != Start.NEVER_MARKED) server.mark()
        if (start != Start.NEVER_MARKED && start != Start.MARKED) server.removeMark()
        sync.pushThenPull()
        if (start == Start.MARKED_UNSEEN || start == Start.REMOVED_UNSEEN) server.mark()
        if (start == Start.REMOVED_UNSEEN) server.removeMark()
        wanted = server.isMarked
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

    /**
     * Una descarga no espera a la subida que el servidor esté procesando; otra subida, sí. El servidor repite lo de los últimos
     * 30 segundos, así que trae el favorito aunque aquí ya se conociera.
     */
    private fun pageSince(since: String?) = page(server.changedSince(since.takeIf { late == null })).also { finishLatePush() }

    private fun finishLatePush() {
        val (items, included) = late ?: return
        late = null
        try {
            server.push(items)
            received = included
        } catch (_: HttpException) {
            // La rechaza, y aquí nadie espera ya la respuesta
        }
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

        override fun toString() = row.toString()

        fun copy() = Server().also { it.row = row; it.clock = clock }

        val isMarked get() = row?.deleted == false
        val version get() = row?.version ?: 0L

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
        val UUIDS = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
        val TIMES = Regex("\\d{4}-\\d\\d-\\d\\dT[\\d:.]+Z")
        val TABLES = listOf("favorite_recipes", "sent_changes")
    }
}

class NeverMarkedFavoriteSyncSequencesTest : FavoriteSyncSequences(FavoriteSyncSequences.Start.NEVER_MARKED)

class MarkedFavoriteSyncSequencesTest : FavoriteSyncSequences(FavoriteSyncSequences.Start.MARKED)

class RemovedFavoriteSyncSequencesTest : FavoriteSyncSequences(FavoriteSyncSequences.Start.REMOVED)

class MarkedUnseenFavoriteSyncSequencesTest : FavoriteSyncSequences(FavoriteSyncSequences.Start.MARKED_UNSEEN)

class RemovedUnseenFavoriteSyncSequencesTest : FavoriteSyncSequences(FavoriteSyncSequences.Start.REMOVED_UNSEEN)
