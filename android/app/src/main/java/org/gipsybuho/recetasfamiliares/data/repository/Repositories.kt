@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package org.gipsybuho.recetasfamiliares.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.core.during
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChange
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChangeEntity
import org.gipsybuho.recetasfamiliares.data.local.DiscardedKind
import org.gipsybuho.recetasfamiliares.data.local.FamilyNoteEntity
import org.gipsybuho.recetasfamiliares.data.local.FavoriteRecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.MenuItemEntity
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.RecipeEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeIngredientEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipePhotoEntity
import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.gipsybuho.recetasfamiliares.data.local.SentChangeEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.gipsybuho.recetasfamiliares.data.local.StockItemEntity
import org.gipsybuho.recetasfamiliares.data.local.SyncRow
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.asOneSession
import org.gipsybuho.recetasfamiliares.data.remote.dto.RefreshRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyActivityDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyNoteDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.CreateShoppingListItemRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.CreateShoppingListRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.GenerateShoppingListRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.UpdateShoppingListRequestDto
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.gipsybuho.recetasfamiliares.data.remote.dto.CopyRecipeRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.CreateFamilyRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.UpdateFamilyMemberRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.UpdateMemberRoleRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.UserRecipeRankingDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PresenceResponseDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FavoriteRecipeDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyMemberDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ConfirmEmailVerificationRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ConfirmPasswordResetRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.DeleteAccountRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.EmailVerificationRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.LoginRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PasswordResetRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.MenuItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeIngredientDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipePhotoDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeStepDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ShoppingListDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.ShoppingListItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.UpdateShoppingListItemRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.StockItemDto
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.gipsybuho.recetasfamiliares.data.remote.dto.AssignMenuItemRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.CreateRatingRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.RecipeRatingDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.UpdateRatingRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncFamilyNotePushItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncFavoriteRecipePushItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncIngredientPushItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyStatsDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPullDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncPushRequestDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncRecipePushItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncShoppingListItemPushItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncShoppingListPushItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncStepPushItemDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.SyncStockItemPushItemDto
import retrofit2.HttpException
import java.io.IOException as NetworkIOException

/*
 * Convencion de sincronizacion offline (COD-3):
 *  - syncVersion > 0  -> entidad sincronizada con el servidor (version del servidor).
 *  - syncVersion = 0  -> creada offline, aun no existe en el servidor.
 *  - syncVersion < 0  -> editada/borrada offline; el valor absoluto conserva la
 *                        ultima version conocida del servidor para deteccion de conflictos.
 */

/**
 * Versión de las listas y productos que la app anterior copió del servidor con versión 0: no se
 * sabe cuál tienen allí. Cuentan como sincronizadas, y lo que se cambie sobre ellas sube sin versión
 * base (gana la última escritura; el servidor no resucita lo borrado) hasta que un pull traiga la real.
 */
internal const val LEGACY_SYNC_VERSION = Long.MAX_VALUE

/** Fila de la app anterior con versión 0, sin saber aún si es una copia o un cambio propio sin subir. */
internal const val UNRESOLVED_SYNC_VERSION = -LEGACY_SYNC_VERSION

/** Marca una entidad como pendiente de push conservando su version base del servidor. */
private fun dirtyVersion(currentSyncVersion: Long): Long =
    if (currentSyncVersion > 0) -currentSyncVersion else currentSyncVersion

/**
 * Límites del servidor para listas y productos. Validar antes de encolar evita que un dato
 * inválido guardado sin red haga fallar con 400 cada push posterior.
 */
internal fun validShoppingName(name: String): String? =
    name.trim().takeIf { it.isNotEmpty() && it.length <= 180 }

internal fun validItemFields(unit: String?, note: String?, quantity: Double?): Boolean =
    (unit?.trim()?.length ?: 0) <= 40 &&
        (note?.trim()?.length ?: 0) <= 255 &&
        (quantity == null || (quantity.isFinite() && quantity >= 0.0 && fitsServerQuantity(quantity)))

/**
 * La columna del servidor es numeric(10,3): se compara tras redondear a tres decimales, porque
 * 9.999.999,9996 redondea a 10.000.000 y no cabe; aceptarlo fallaría el push para siempre.
 */
private fun fitsServerQuantity(quantity: Double): Boolean =
    java.math.BigDecimal.valueOf(quantity).setScale(3, java.math.RoundingMode.HALF_UP) <= MAX_SHOPPING_QUANTITY

private val MAX_SHOPPING_QUANTITY = java.math.BigDecimal("9999999.999")

/** De quién será lo que se empieza a escribir ahora. */
internal fun SessionStore.formOwner(): FormOwner? {
    val generation = cacheGeneration // antes que la persona: si cambia entre medias, no coincidirá
    return FormOwner(familyId ?: return null, userId ?: return null, generation)
}

private const val NOT_SAVED_RECIPE = "No se ha podido guardar la receta. Prueba de nuevo."
private const val OTHER_FAMILY_RECIPE = "Ya no estás en la familia en la que empezaste esta receta, así que no se ha guardado. " +
    "Cancela y vuelve a crearla en la familia actual."
internal const val OTHER_FAMILY = "Ya no estás en la familia en la que empezaste a escribir, así que no se ha guardado. " +
    "Cancela y vuelve a crearlo en la familia actual."
internal const val NOT_SAVED = "No se ha podido guardar. Prueba de nuevo."
internal const val INVALID_STOCK = "No se ha guardado. Revisa que los textos no sean demasiado largos y que las cantidades no sean negativas."
internal const val INVALID_NOTE = "No se ha guardado. La nota necesita un título de hasta 180 caracteres y un texto de hasta 4.000."
internal const val DELETED_MEANWHILE = "No se ha guardado: alguien de tu familia lo ha borrado."
private const val DELETED_RECIPE = "Alguien de tu familia ha borrado esta receta, así que no se han guardado los cambios."

/** Al guardar un formulario, lo que se dejó como se mostraba conserva lo que haya ahora, que pudo cambiar mientras tanto. */
private fun <T> edited(shown: T, typed: T, current: T): T =
    if (typed == shown || shown is String && typed == cleaned(shown)) current else typed

/** El formulario quita de los extremos espacios que el servidor conserva, como el irrompible. Eso solo no es un cambio. */
private fun asShown(shown: String?, typed: String?): String? = if (shown != null && typed == cleaned(shown)) shown else typed

private fun cleaned(text: String?): String? = text?.trim()?.ifBlank { null }

/** Version base a enviar en push: permite al backend detectar conflictos reales. */
private fun pushBaseVersion(syncVersion: Long): Long? = when {
    kotlin.math.abs(syncVersion) == LEGACY_SYNC_VERSION -> null
    syncVersion < 0 -> -syncVersion
    syncVersion > 0 -> syncVersion
    else -> null
}

/**
 * Lo creado aquí va con versión base 0: si el servidor ya lo tiene, porque llegó y su respuesta se perdió, choca en vez de
 * pisar lo que otra persona cambiara después.
 */
private fun pushBaseVersionOrNew(syncVersion: Long): Long? = if (syncVersion == 0L) 0L else pushBaseVersion(syncVersion)

/**
 * Lo que trae una lista pedida aparte de la sincronización, sin lo que aquí espera para subir ni lo que ya se conoce en una
 * versión posterior: la lista pudo salir del servidor antes de un cambio que ya está confirmado aquí.
 */
private fun <E : SyncRow> List<E>.unlessNewerHere(known: List<E>): List<E> {
    val versions = known.associate { it.id to it.syncVersion }
    return filter { row -> versions[row.id].let { it == null || it == LEGACY_SYNC_VERSION || it in 1..row.syncVersion } }
}

/**
 * Resumen de lo que la persona puede cambiar en una fila, igual aquí que en lo que devuelve el servidor, que quita los
 * espacios corrientes de los extremos y guarda tres decimales. Los favoritos no se editan: se marcan o se quitan.
 */
private fun SyncRow.contentDigest(): String {
    val fields = when (this) {
        is RecipeEntity -> listOf(title, description, servings, prepMinutes, cookMinutes, difficulty)
        is RecipeIngredientEntity -> listOf(position, name, quantity, unit, note)
        is RecipeStepEntity -> listOf(position, instruction, timerMinutes)
        is StockItemEntity -> listOf(name, quantity, unit, lowStockThreshold, expiresAt, note)
        is FamilyNoteEntity -> listOf(recipeId, title, body, pinned)
        is ShoppingListEntity -> listOf(name, plannedFrom, plannedTo, note, completed)
        is ShoppingListItemEntity -> listOf(position, name, quantity, unit, checked, note)
        else -> emptyList()
    }.map { field ->
        when (field) {
            is String -> field.trim { it <= ' ' }.ifEmpty { null }
            is Double -> java.math.BigDecimal.valueOf(field).setScale(3, java.math.RoundingMode.HALF_UP).toPlainString()
            else -> field?.toString()
        }
    }
    // Con la longitud delante, dos campos distintos no pueden dar el mismo texto
    val text = fields.joinToString("") { if (it == null) "-" else "${it.length}:$it" }
    return java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}

/** Lo que se apunta al enviar un cambio sobre una fila que el servidor ya tiene, que con él pasa a la versión siguiente. */
private fun SyncRow.asSentChange(familyId: String): SentChangeEntity? =
    pushBaseVersion(syncVersion)?.let { SentChangeEntity(id, it + 1, contentDigest(), familyId) }

/** El servidor contestó que no, así que no guardó nada. Con un corte o un fallo suyo no se sabe. */
private fun HttpException.isRejection(): Boolean = code() in 400..499

/**
 * Filas que escribe un pull; [conflict] si conservó algo que el servidor también cambió, y en [discarded] las que se llevan
 * por delante un cambio de aquí.
 */
private class PulledRows<E>(val rows: List<E>, val conflict: Boolean, val discarded: List<Pair<E, DiscardedChange>>)

/** Lo que las páginas anteriores de una misma descarga dicen a las siguientes sobre los cambios de aquí que se descartan. */
private class DownloadNotices {
    /**
     * Lo que había sin subir dentro de una receta ya avisada, o de una lista que se borró aquí y sigue estando: se cuenta
     * con ella. Se guarda la fila entera porque lo que se cambie mientras llega la página siguiente es otra cosa, y sí se avisa.
     */
    val content = mutableSetOf<SyncRow>()

    /** Los avisos de esta descarga: los de otra anterior ya no dependen de lo que llegue ahora. */
    private val occurrences = mutableSetOf<String>()

    fun add(notices: Collection<DiscardedChangeEntity>) {
        occurrences += notices.map { it.occurrence }
    }

    operator fun contains(notice: DiscardedChangeEntity) = notice.occurrence in occurrences
}

/**
 * Qué se pierde de lo hecho aquí si queda lo del servidor; null si nada. Lo creado aquí que no se volvió a tocar llegó
 * entero al servidor: lo que otra persona hiciera después no pierde nada.
 */
private fun discardedBy(local: SyncRow, remote: SyncRow): DiscardedChange? = when {
    local.syncVersion == 0L && local.createdAt == local.updatedAt -> null
    local.deleted -> DiscardedChange.DELETE.takeIf { !remote.deleted }
    remote.deleted -> DiscardedChange.EDIT_OF_DELETED
    else -> DiscardedChange.EDIT.takeIf { local.contentDigest() != remote.contentDigest() }
}

/** Si con el borrado de su receta o de su lista se pierde esto de aquí. [arrived]: lo que el servidor ya tenía. */
private fun SyncRow.isLostWithParent(arrived: List<SyncRow>): Boolean =
    syncVersion <= 0 && !deleted && !(syncVersion == 0L && createdAt == updatedAt && arrived.any { it.id == id })

/**
 * Qué hace el pull con cada fila que llega, frente a lo pendiente en Room:
 *  - sin pendiente local, se aplica lo del servidor;
 *  - el servidor sigue en la versión base de lo pendiente: se conserva, no hay conflicto;
 *  - pendiente sin versión base que el servidor ya tiene (el push llegó y su respuesta se perdió, o
 *    viene de la app anterior): se conserva sobre la versión del servidor, salvo que este lo haya
 *    borrado, tenga ya lo mismo o [serverWins]. Si se creó aquí, solo cuando el servidor sigue en la versión 1, que es
 *    esa alta: las siguientes son cambios de otra persona;
 *  - lo que trae el servidor es lo que se envió desde aquí ([sentFromHere]) y su respuesta se perdió: no es un cambio
 *    de otro, así que lo editado o borrado después se conserva sobre esa versión;
 *  - el servidor cambió desde la versión base: conflicto. Un pull protegido lo conserva y lo avisa
 *    (el cursor espera a que el 409 lo resuelva); tras un 409 gana el servidor.
 * De lo que se descarta, [alreadyCounted] ya se avisó con su receta o su lista: ver [DownloadNotices].
 */
private fun <E : SyncRow> mergePulled(
    pulled: List<E>,
    pending: List<E>,
    recovering: Boolean,
    withVersion: (E, Long) -> E,
    sentFromHere: (remote: E) -> Boolean = { false },
    serverWins: (local: E, remote: E) -> Boolean = { _, _ -> false },
    alreadyCounted: Set<SyncRow> = emptySet()
): PulledRows<E> {
    val pendingById = pending.associateBy { it.id }
    var conflict = false
    val discarded = mutableListOf<Pair<E, DiscardedChange>>()
    fun replaced(local: E, remote: E): E = remote.also {
        if (local !in alreadyCounted) discardedBy(local, remote)?.let { change -> discarded += remote to change }
    }
    val rows = pulled.mapNotNull { remote ->
        val local = pendingById[remote.id] ?: return@mapNotNull remote
        val base = pushBaseVersion(local.syncVersion)
        when {
            base == null && remote.deleted && local.syncVersion == 0L -> replaced(local, remote)
            base == null && (remote.deleted || serverWins(local, remote) ||
                !local.deleted && local.contentDigest() == remote.contentDigest()) -> remote
            base == null && (local.syncVersion != 0L || remote.syncVersion == 1L) ->
                withVersion(local, dirtyVersion(remote.syncVersion))
            base == remote.syncVersion -> null
            !remote.deleted && sentFromHere(remote) && (local.deleted || local.contentDigest() != remote.contentDigest()) ->
                withVersion(local, dirtyVersion(remote.syncVersion))
            recovering -> replaced(local, remote)
            else -> {
                conflict = true
                null
            }
        }
    }
    return PulledRows(rows, conflict, discarded)
}

/**
 * Sin versión base, el servidor gana si aquí nadie tocó la fila desde que se creó (editar sin red
 * siempre cambia updatedAt) y, en lo que viene de la app anterior, salvo que el cambio de aquí sea posterior.
 */
private fun serverWinsWithoutBase(local: SyncRow, remote: SyncRow): Boolean =
    (!local.deleted && local.createdAt == local.updatedAt) ||
        (local.syncVersion == UNRESOLVED_SYNC_VERSION && Instant.parse(remote.updatedAt) >= Instant.parse(local.updatedAt))

/**
 * La respuesta de un push refleja lo que se subió, no lo que la persona hizo mientras estaba en vuelo:
 *  - la fila parte de una versión posterior a la del ACK: se guardó con red entretanto y el ACK es viejo,
 *    aunque después haya vuelto a cambiar sin red;
 *  - un ACK borrado gana: es el reenvío de un alta que otro borró, y el servidor no la resucita;
 *  - la fila no cambió desde que se envió, o no tiene nada pendiente: queda como dice el servidor;
 *  - cambió: conserva sus cambios (o su borrado) sobre la nueva versión base y sigue pendiente.
 */
private fun <E : SyncRow> reconcileAcks(
    acks: List<E>,
    sent: List<E>,
    current: List<E>,
    withVersion: (E, Long) -> E
): List<E> {
    val sentById = sent.associateBy { it.id }
    val currentById = current.associateBy { it.id }
    return acks.mapNotNull { ack ->
        val now = currentById[ack.id]
        val base = now?.let { pushBaseVersion(it.syncVersion) }
        when {
            base != null && base > ack.syncVersion -> null
            ack.deleted -> ack
            now == null || now == sentById[ack.id] || now.syncVersion > 0 -> ack
            else -> withVersion(now, dirtyVersion(ack.syncVersion))
        }
    }
}

/**
 * Filas de ingredientes o pasos que hay que escribir al guardar el formulario. [typed] es lo escrito, en orden, con el id
 * de la fila de la que salió cada uno (null si es nuevo). La sincronización pudo cambiar [live] mientras el formulario
 * mostraba [shown], así que solo se toca lo que la persona cambió:
 *  - lo que dejó igual, también dentro de una fila, conserva lo que haya ahora, y sigue borrado si otra persona lo quitó;
 *  - lo que quitó queda como borrado pendiente, también si nunca se confirmó: pudo llegar al servidor;
 *  - lo que cambió sobre algo que ya no está se guarda como nuevo;
 *  - lo que llegó entretanto se queda.
 * El orden es el que haya ahora, salvo que la persona lo cambiara: entonces manda el suyo, con lo que llegó entretanto al
 * final. Si no añadió, quitó ni movió nada, las posiciones tampoco se tocan.
 */
private fun <E : SyncRow> editedContent(
    live: List<E>,
    shown: List<E>,
    typed: List<Pair<String?, E>>,
    write: (row: E, shown: E, content: E) -> E,
    move: (row: E, position: Int) -> E,
    mark: (row: E, syncVersion: Long, deleted: Boolean) -> E
): List<E> {
    val liveById = live.associateBy { it.id }
    val shownById = shown.associateBy { it.id }
    val typedById = typed.mapNotNull { (fromId, content) -> fromId?.let { it to content } }.toMap()
    fun untouched(fromId: String?, content: E) = shownById[fromId]?.let { write(it, it, content) == it } == true

    val moved = typedById.keys.toList() != shown.map { it.id }.filter { it in typedById }
    val arrived = live.filter { it.id !in shownById }
    val kept = if (moved) typedById.keys.mapNotNull { liveById[it] } + arrived else live.filter { it.id in typedById || it in arrived }
    val rows = kept.map { row ->
        val content = typedById[row.id]
        if (content == null) row else write(row, shownById.getValue(row.id), content)
    }.toMutableList()
    // Lo nuevo va delante de lo que tenía detrás en el formulario, o al final
    typed.forEachIndexed { index, (fromId, content) ->
        if (fromId in liveById || untouched(fromId, content)) return@forEachIndexed
        val next = typed.drop(index + 1).firstOrNull { it.first in liveById }?.first
        rows.add(if (next == null) rows.size else rows.indexOfFirst { it.id == next }, content)
    }

    val sameRows = !moved && typedById.size == shown.size && rows.size == kept.size
    val written = rows.mapIndexedNotNull { index, row ->
        val current = liveById[row.id]
        val placed = if (sameRows) row else move(row, index + 1)
        if (placed == current) null else mark(placed, dirtyVersion(placed.syncVersion), false)
    }
    val removed = live.filter { it.id in shownById && it.id !in typedById }.map { mark(it, dirtyVersion(it.syncVersion), true) }
    return written + removed
}

/** Versiones base enviadas en un push, por id: las que el servidor comparó para dar el 409. */
private fun SyncPushRequestDto.baseVersions(): Map<String, Long> = (
    recipes.map { it.id to it.baseSyncVersion } +
        ingredients.map { it.id to it.baseSyncVersion } +
        steps.map { it.id to it.baseSyncVersion } +
        stockItems.orEmpty().map { it.id to it.baseSyncVersion } +
        shoppingLists.orEmpty().map { it.id to it.baseSyncVersion } +
        shoppingListItems.orEmpty().map { it.id to it.baseSyncVersion } +
        favoriteRecipes.orEmpty().map { it.id to it.baseSyncVersion } +
        familyNotes.orEmpty().map { it.id to it.baseSyncVersion }
    ).mapNotNull { (id, base) -> base?.let { id to it } }.toMap()

/** Si la página trae alguna fila subida cuya versión no era la que se envió: la causa de un 409. */
private fun SyncPullDto.explainsConflict(sent: Map<String, Long>): Boolean = (
    recipes.orEmpty().map { it.id to it.syncVersion } +
        ingredients.orEmpty().map { it.id to it.syncVersion } +
        steps.orEmpty().map { it.id to it.syncVersion } +
        stockItems.orEmpty().map { it.id to it.syncVersion } +
        shoppingLists.orEmpty().map { it.id to it.syncVersion } +
        shoppingListItems.orEmpty().map { it.id to it.syncVersion } +
        favoriteRecipes.orEmpty().map { it.id to it.syncVersion } +
        familyNotes.orEmpty().map { it.id to it.syncVersion }
    ).any { (id, version) -> sent[id]?.let { it != version } == true }

private fun <T> SessionStore.familyScopedListFlow(
    query: (String) -> Flow<List<T>>
): Flow<List<T>> = familyIdFlow.flatMapLatest { familyId ->
    if (familyId.isNullOrBlank()) flowOf(emptyList()) else query(familyId)
}

private fun <T> SessionStore.familyScopedValueFlow(
    query: (String) -> Flow<T?>
): Flow<T?> = familyIdFlow.flatMapLatest { familyId ->
    if (familyId.isNullOrBlank()) flowOf(null) else query(familyId)
}

/** Entrar vaciaría Room con cambios de la sesión anterior que no han llegado al servidor. */
class UnsentChangesException : Exception()

class AuthRepository(
    private val api: RecetasApi,
    private val sessionStore: SessionStore,
    /** Si en Room queda algo sin subir, de cualquier familia. */
    private val hasUnsentChanges: suspend () -> Boolean,
    /** Vacía Room. Si falla, Room tiene que seguir como estaba. */
    private val clearLocalData: suspend () -> Unit
) {
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val isLoggedIn: Boolean
        get() = !sessionStore.accessToken.isNullOrBlank() && !sessionStore.familyId.isNullOrBlank()

    /**
     * [server]: el que atiende este acceso. Si Room es de otro, se vacía aunque la persona coincida. Si con eso se
     * perdieran cambios sin subir, lanza [UnsentChangesException] sin tocar nada, salvo con [discardUnsent].
     */
    suspend fun login(email: String, password: String, server: String, discardUnsent: Boolean = false) {
        val response = api.login(LoginRequestDto(email.trim(), password))
        val session = sessionStore.cacheReplacement.withLock {
            val previousUser = sessionStore.lastKnownUserId
            val previousServer = sessionStore.cacheServer
            if (sessionStore.pendingWipe || (previousUser != null && previousUser != response.user.id) ||
                (previousServer != null && previousServer != server)
            ) {
                // Con un vaciado a medias no hay nada que preguntar: ya se avisó al cerrar la sesión
                if (!discardUnsent && !sessionStore.pendingWipe && hasUnsentChanges()) {
                    revoke(response.refreshToken)
                    throw UnsentChangesException()
                }
                // Vaciar y anotarlo van juntos aunque se cancele el acceso. Se anota después: si no se pudo vaciar, lo que
                // responda a lo anterior todavía vale.
                withContext(NonCancellable) {
                    clearLocalData()
                    sessionStore.invalidateCache()
                    sessionStore.pendingWipe = false
                }
            }
            currentCoroutineContext().ensureActive()
            sessionStore.open(
                server, response.accessToken, response.refreshToken, response.user.id, response.user.displayName, response.user.email
            )
        }
        val role = try {
            api.families().firstOrNull { it.id == response.family.id }?.role
        } catch (e: CancellationException) {
            sessionStore.clear(session)
            throw e
        } catch (_: Exception) {
            null
        }
        if (!sessionStore.during(session) { sessionStore.setActiveFamily(response.family.id, role) }) {
            throw java.io.IOException("No se ha podido iniciar sesión. Prueba de nuevo.")
        }
    }

    /** Aquí termina ya; el servidor se entera en segundo plano, si hay red, y el token de renovación deja de valer. */
    fun logout() {
        val refreshToken = sessionStore.refreshToken
        sessionStore.clear()
        if (!refreshToken.isNullOrBlank()) revoke(refreshToken)
    }

    private fun revoke(refreshToken: String) {
        background.launch { runCatching { api.logout(RefreshRequestDto(refreshToken)) } }
    }

    // ── Ciclo de vida de cuenta (CRIT-2) ────────────────────────────────────

    /** 202 exista o no la cuenta (anti-enumeracion): exito = "aceptado". */
    suspend fun requestPasswordReset(email: String) =
        api.requestPasswordReset(PasswordResetRequestDto(email.trim()))

    suspend fun confirmPasswordReset(token: String, newPassword: String) =
        api.confirmPasswordReset(ConfirmPasswordResetRequestDto(token.trim(), newPassword))

    suspend fun requestEmailVerification(email: String) =
        api.requestEmailVerification(EmailVerificationRequestDto(email.trim()))

    suspend fun confirmEmailVerification(token: String) =
        api.confirmEmailVerification(ConfirmEmailVerificationRequestDto(token.trim()))

    /** Borra (anonimiza) la cuenta autenticada; exige password actual. Limpia la sesion local. */
    suspend fun deleteAccount(password: String) {
        val session = sessionStore.session
        api.deleteAccount(DeleteAccountRequestDto(password))
        if (session != null) sessionStore.clear(session)
    }
}

class FamilyMemberRepository(
    private val api: RecetasApi,
    private val sessionStore: SessionStore
) {
    suspend fun families(): List<FamilyDto> = api.families()

    suspend fun createFamily(name: String): FamilyDto =
        api.createFamily(CreateFamilyRequestDto(name.trim()))

    fun setActiveFamily(family: FamilyDto) {
        sessionStore.setActiveFamily(family.id, family.role)
    }

    // La familia la da quien llama: es la que veía la persona, aunque la activa haya cambiado mientras tanto.

    suspend fun invite(familyId: String, email: String, role: String) =
        api.inviteMember(
            familyId,
            org.gipsybuho.recetasfamiliares.data.remote.dto.InviteMemberRequestDto(email.trim(), role)
        )

    suspend fun stats(): FamilyStatsDto? {
        val familyId = sessionStore.familyId ?: return null
        return api.familyStats(familyId)
    }

    suspend fun members(): List<FamilyMemberDto> {
        val familyId = sessionStore.familyId ?: return emptyList()
        return api.familyMembers(familyId)
    }

    suspend fun userRecipeRankings(): List<UserRecipeRankingDto> {
        val familyId = sessionStore.familyId ?: return emptyList()
        return api.userRecipeRankings(familyId)
    }

    suspend fun presence(): PresenceResponseDto {
        val familyId = sessionStore.familyId ?: return PresenceResponseDto(emptyList())
        return api.presence(familyId)
    }

    // ── Avisos de actividad familiar ─────────────────────────────────────────

    suspend fun familyActivity(): FamilyActivityDto {
        val familyId = sessionStore.familyId ?: error("No family session")
        return api.familyActivity(familyId)
    }

    suspend fun markSectionSeen(section: String) {
        val familyId = sessionStore.familyId ?: error("No family session")
        api.markSectionSeen(familyId, section)
    }

    suspend fun updateRole(familyId: String, userId: String, role: String): FamilyMemberDto =
        api.updateMemberRole(familyId, userId, UpdateMemberRoleRequestDto(role))

    suspend fun updateMember(
        familyId: String,
        userId: String,
        displayName: String,
        email: String,
        passwordAction: String?,
        temporaryPassword: String?
    ): FamilyMemberDto {
        return api.updateMember(
            familyId,
            userId,
            UpdateFamilyMemberRequestDto(
                displayName = displayName.trim(),
                email = email.trim(),
                passwordAction = passwordAction,
                temporaryPassword = temporaryPassword?.takeIf { it.isNotBlank() }
            )
        )
    }

    suspend fun remove(familyId: String, userId: String) {
        api.removeMember(familyId, userId)
    }

    /** Datos de la familia activa (nombre + imagen de grupo). */
    suspend fun currentFamily(): FamilyDto? {
        val familyId = sessionStore.familyId ?: return null
        return api.families().firstOrNull { it.id == familyId }
    }

    /** Sube la imagen del grupo (backend exige OWNER/ADMIN). */
    suspend fun uploadFamilyAvatar(
        familyId: String,
        context: android.content.Context,
        uri: android.net.Uri
    ): FamilyDto = sessionStore.asOneSession {
        val bytes = compressAvatarImage(context, uri)
        val body = bytes.toRequestBody("image/jpeg".toMediaType())
        val part = okhttp3.MultipartBody.Part.createFormData("file", "family-avatar.jpg", body)
        api.uploadFamilyAvatar(familyId, part)
    }
}

class RecipeRepository(
    private val api: RecetasApi,
    private val database: RecetasDatabase,
    private val sessionStore: SessionStore,
    private val transactor: Transactor
) {
    val recipes: Flow<List<RecipeEntity>> =
        sessionStore.familyScopedListFlow { familyId -> database.recipeDao().observeRecipes(familyId) }

    fun recipe(id: String): Flow<RecipeEntity?> =
        sessionStore.familyScopedValueFlow { familyId -> database.recipeDao().observeRecipe(id, familyId) }

    private var _totalPages = 1
    val totalPages: Int get() = _totalPages

    suspend fun refresh() {
        val owner = sessionStore.cacheOwner() ?: return
        val familyId = sessionStore.familyId ?: return
        val page = api.recipes(familyId, page = 0, size = 30)
        // Respuesta tardia de otra familia no debe pisar la paginacion activa.
        if (sessionStore.familyId == familyId) _totalPages = page.totalPages.coerceAtLeast(1)
        saveUnlessNewer(page.items, owner)
    }

    /** En una transacción: lo que se cambie entre leer lo que hay y guardar no se pisa. */
    private suspend fun saveUnlessNewer(recipes: List<RecipeDto>, owner: CacheOwner) = transactor.runFor(owner, sessionStore) {
        val rows = recipes.map { it.toEntity() }
        database.recipeDao().upsertAll(rows.unlessNewerHere(database.recipeDao().findByIds(rows.map { it.id })))
    }

    suspend fun loadPage(pageNum: Int) {
        val owner = sessionStore.cacheOwner() ?: return
        val familyId = sessionStore.familyId ?: return
        val page = api.recipes(familyId, page = pageNum, size = 30)
        if (sessionStore.familyId == familyId) _totalPages = page.totalPages.coerceAtLeast(1)
        saveUnlessNewer(page.items, owner)
    }

    /**
     * La receta y su contenido van primero a Room, con identificadores generados aquí, y los sube SyncRepository:
     * sin red no se pierde nada y un corte a medias no la duplica, porque el reintento lleva los mismos.
     */
    suspend fun create(input: RecipeInput, owner: FormOwner?) {
        if (owner == null) throw RecipeNotSavedException(NOT_SAVED_RECIPE)
        input.problem()?.let { throw RecipeNotSavedException(it) }
        val now = Instant.now().toString()
        val recipe = RecipeEntity(UUID.randomUUID().toString(), owner.familyId, input.title, input.description, input.servings,
            input.prepMinutes, input.cookMinutes, input.difficulty, now, now, 0L, false)
        transactor.run {
            // Dentro: la familia activa o la sesión pueden cambiar mientras se espera para escribir
            if (sessionStore.formOwner() != owner) throw RecipeNotSavedException(OTHER_FAMILY_RECIPE)
            database.recipeDao().upsertAll(listOf(recipe))
            saveContent(recipe.id, emptyList(), emptyList(), input, now)
        }
    }

    /**
     * [recipe], [shownIngredients] y [shownSteps]: lo que mostraba el formulario al abrirse. Lo que la persona no tocó
     * se queda como esté ahora, por si llegó un cambio de otra entretanto. Ver [editedContent].
     */
    suspend fun update(
        recipe: RecipeEntity, shownIngredients: List<RecipeIngredientEntity>, shownSteps: List<RecipeStepEntity>, input: RecipeInput
    ) {
        val familyId = sessionStore.familyId
        if (recipe.familyId != familyId) throw RecipeNotSavedException(NOT_SAVED_RECIPE)
        input.problem()?.let { throw RecipeNotSavedException(it) }
        transactor.run {
            val current = database.recipeDao().findByIdForFamily(recipe.id, familyId) ?: throw RecipeNotSavedException(DELETED_RECIPE)
            val now = Instant.now().toString()
            val changed = current.copy(
                title = edited(recipe.title, input.title, current.title),
                description = edited(recipe.description, input.description, current.description),
                servings = edited(recipe.servings, input.servings, current.servings),
                prepMinutes = edited(recipe.prepMinutes, input.prepMinutes, current.prepMinutes),
                cookMinutes = edited(recipe.cookMinutes, input.cookMinutes, current.cookMinutes),
                difficulty = edited(recipe.difficulty, input.difficulty, current.difficulty)
            )
            // Si solo cambia su contenido no se sube: haría perder el título que otra persona cambiara sin red
            if (changed != current) {
                database.recipeDao().upsertAll(listOf(changed.copy(updatedAt = now, syncVersion = dirtyVersion(current.syncVersion))))
            }
            saveContent(recipe.id, shownIngredients, shownSteps, input, now)
        }
    }

    private suspend fun saveContent(
        recipeId: String, shownIngredients: List<RecipeIngredientEntity>, shownSteps: List<RecipeStepEntity>, input: RecipeInput, now: String
    ) {
        val ingredientDao = database.recipeIngredientDao()
        ingredientDao.upsertAll(editedContent(
            live = ingredientDao.findByRecipeIds(listOf(recipeId)),
            shown = shownIngredients,
            typed = input.ingredients.map {
                it.from?.id to RecipeIngredientEntity(
                    UUID.randomUUID().toString(), recipeId, 0, asShown(it.from?.name, it.name).orEmpty(), it.quantity,
                    asShown(it.from?.unit, it.unit), it.note, now, now, 0L, false
                )
            },
            write = { row, shown, content ->
                // La cantidad y su unidad van juntas: 300 de una persona con los kilos de otra no es lo que puso ninguna
                val amount = if (content.quantity == shown.quantity && content.unit == shown.unit) row else content
                row.copy(
                    name = edited(shown.name, content.name, row.name), quantity = amount.quantity, unit = amount.unit,
                    note = edited(shown.note, content.note, row.note)
                )
            },
            move = { row, position -> row.copy(position = position) },
            mark = { row, version, deleted -> row.copy(updatedAt = now, syncVersion = version, deleted = deleted) }
        ))
        val stepDao = database.recipeStepDao()
        stepDao.upsertAll(editedContent(
            live = stepDao.findByRecipeIds(listOf(recipeId)),
            shown = shownSteps,
            typed = input.steps.map {
                it.from?.id to RecipeStepEntity(
                    UUID.randomUUID().toString(), recipeId, 0, asShown(it.from?.instruction, it.instruction).orEmpty(), it.timerMinutes,
                    now, now, 0L, false
                )
            },
            write = { row, shown, content ->
                row.copy(
                    instruction = edited(shown.instruction, content.instruction, row.instruction),
                    timerMinutes = edited(shown.timerMinutes, content.timerMinutes, row.timerMinutes)
                )
            },
            move = { row, position -> row.copy(position = position) },
            mark = { row, version, deleted -> row.copy(updatedAt = now, syncVersion = version, deleted = deleted) }
        ))
    }

    /**
     * Queda como borrado pendiente y lo sube SyncRepository. También la que nunca se confirmó: pudo llegar al servidor
     * con la respuesta perdida. Su contenido espera a que el servidor lo confirme: ver settleContentOfDeletedRecipe.
     */
    suspend fun delete(recipe: RecipeEntity) {
        val familyId = sessionStore.familyId ?: return
        if (recipe.familyId != familyId) return
        transactor.run {
            val current = database.recipeDao().findByIdForFamily(recipe.id, familyId) ?: return@run
            database.recipeDao().upsertAll(listOf(current.copy(
                deleted = true, updatedAt = Instant.now().toString(), syncVersion = dirtyVersion(current.syncVersion)
            )))
        }
    }

    /** Copia una receta de la familia activa a otra familia (backend valida roles y copia fotos). */
    suspend fun copyToFamily(recipeId: String, targetFamilyId: String): RecipeDto {
        val familyId = sessionStore.familyId ?: error("No family session")
        return api.copyRecipe(familyId, recipeId, CopyRecipeRequestDto(targetFamilyId))
    }
}

class StockRepository(
    private val api: RecetasApi,
    private val database: RecetasDatabase,
    private val sessionStore: SessionStore,
    private val transactor: Transactor
) {
    private val stockDao = database.stockDao()

    val stockItems: Flow<List<StockItemEntity>> =
        sessionStore.familyScopedListFlow { familyId -> stockDao.observeStock(familyId) }

    suspend fun refresh() {
        val owner = sessionStore.cacheOwner() ?: return
        val familyId = sessionStore.familyId ?: return
        val rows = api.stockItems(familyId).items.map { it.toEntity() }
        transactor.runFor(owner, sessionStore) { stockDao.upsertAll(rows.unlessNewerHere(stockDao.findByIds(rows.map { it.id }))) }
    }

    private suspend fun liveItem(id: String, familyId: String): StockItemEntity? =
        stockDao.findByIds(listOf(id)).firstOrNull { it.familyId == familyId && !it.deleted }

    /** Se guarda aquí y la sincronización lo sube con la versión de la que parte. Devuelve por qué no se ha guardado, o null. */
    suspend fun create(
        name: String, quantity: Double?, unit: String?,
        lowStockThreshold: Double?, expiresAt: String?, note: String?, owner: FormOwner?
    ): String? {
        if (owner == null) return NOT_SAVED
        if (!isValid(name, quantity, unit, lowStockThreshold, note)) return INVALID_STOCK
        val now = Instant.now().toString()
        return transactor.run {
            // Dentro, como en RecipeRepository.create
            if (sessionStore.formOwner() != owner) return@run OTHER_FAMILY
            stockDao.upsertAll(listOf(
                StockItemEntity(UUID.randomUUID().toString(), owner.familyId, name.trim(), quantity, cleaned(unit),
                    lowStockThreshold, expiresAt, cleaned(note), now, now, 0L, false)
            ))
            null
        }
    }

    /** Ver [create]. [item] es lo que mostraba el formulario: lo que no se tocó conserva lo que haya ahora. */
    suspend fun update(
        item: StockItemEntity, name: String, quantity: Double?, unit: String?,
        lowStockThreshold: Double?, expiresAt: String?, note: String?
    ): String? {
        val familyId = sessionStore.familyId ?: return NOT_SAVED
        if (item.familyId != familyId) return NOT_SAVED
        if (!isValid(name, quantity, unit, lowStockThreshold, note)) return INVALID_STOCK
        return transactor.run {
            val current = liveItem(item.id, familyId) ?: return@run DELETED_MEANWHILE
            val changed = current.copy(
                name = edited(item.name, name.trim(), current.name),
                quantity = edited(item.quantity, quantity, current.quantity),
                unit = edited(item.unit, cleaned(unit), current.unit),
                lowStockThreshold = edited(item.lowStockThreshold, lowStockThreshold, current.lowStockThreshold),
                expiresAt = edited(item.expiresAt, expiresAt, current.expiresAt),
                note = edited(item.note, cleaned(note), current.note)
            )
            if (changed != current) {
                stockDao.upsertAll(listOf(changed.copy(updatedAt = Instant.now().toString(), syncVersion = dirtyVersion(current.syncVersion))))
            }
            null
        }
    }

    /** Los límites son los de un producto de la compra. */
    private fun isValid(name: String, quantity: Double?, unit: String?, lowStockThreshold: Double?, note: String?): Boolean =
        validShoppingName(name) != null && validItemFields(unit, note, quantity) && validItemFields(null, null, lowStockThreshold)

    /** Queda como borrado pendiente, también lo que nunca se confirmó: ver RecipeRepository.delete. */
    suspend fun delete(item: StockItemEntity) {
        val familyId = sessionStore.familyId ?: return
        if (item.familyId != familyId) return
        transactor.run {
            val current = liveItem(item.id, familyId) ?: return@run
            stockDao.upsertAll(listOf(current.copy(
                deleted = true, updatedAt = Instant.now().toString(), syncVersion = dirtyVersion(current.syncVersion)
            )))
        }
    }
}

/** Agrupa lecturas y escrituras de Room que deben ver el mismo estado. Las llamadas HTTP van fuera. */
interface Transactor {
    suspend fun <R> run(block: suspend () -> R): R
}

class RoomTransactor(private val database: RoomDatabase) : Transactor {
    override suspend fun <R> run(block: suspend () -> R): R = database.withTransaction(block)
}

/**
 * De quién es lo que hay en Room, y qué contenido. No basta con la persona: cerrar la sesión vacía Room, y si vuelve a entrar
 * con la misma cuenta, una respuesta anterior tomaría por borrado todo lo que ya no está.
 */
private data class CacheOwner(val userId: String, val cacheGeneration: Int)

private fun SessionStore.cacheOwner(): CacheOwner? {
    val generation = cacheGeneration // antes que la persona: si cambia entre medias, no coincidirá
    return userId?.let { CacheOwner(it, generation) }
}

/** Para guardar en Room una respuesta del servidor: no se guarda si entretanto terminó la sesión de [owner]. */
private suspend fun Transactor.runFor(owner: CacheOwner, sessionStore: SessionStore, block: suspend () -> Unit) =
    run { if (sessionStore.cacheOwner() == owner) block() }

/** El pull se cortó en el tope de páginas: el worker reintenta y sigue desde el avance guardado. */
class IncompletePullException : java.io.IOException("Sincronización incompleta")

class SyncRepository(
    private val api: RecetasApi,
    private val database: RecetasDatabase,
    private val sessionStore: SessionStore,
    private val transactor: Transactor
) {
    /** El worker y «Actualizar» comparten instancia: dos push con la misma cola se pisarían los ACK. */
    private val syncMutex = Mutex()

    /** Una sincronización a la vez, y toda con la sesión con la que empieza. */
    private suspend fun syncing(block: suspend (familyId: String, session: CacheOwner) -> Unit) = syncMutex.withLock {
        sessionStore.asOneSession {
            val session = sessionStore.cacheOwner() ?: return@asOneSession
            val familyId = sessionStore.familyId ?: return@asOneSession
            block(familyId, session)
        }
    }

    /** Avisos de la familia activa. */
    val discardedChanges: Flow<List<DiscardedChangeEntity>>
        get() = sessionStore.familyScopedListFlow { familyId -> database.discardedChangeDao().observe(familyId) }

    suspend fun forgetDiscarded(seen: List<DiscardedChangeEntity>) = database.discardedChangeDao().forget(seen.map { it.occurrence })

    private fun isCurrent(session: CacheOwner): Boolean = sessionStore.cacheOwner() == session

    /** Con la sesión caducada los ACK aún valen: Room es la misma y dicen sobre qué versión va lo que se editó después. */
    private fun acceptsAcks(session: CacheOwner): Boolean =
        sessionStore.cacheGeneration == session.cacheGeneration && sessionStore.userId.let { it == null || it == session.userId }

    suspend fun pullOnce() = syncing { familyId, session -> pullOnce(familyId, session, protectPending = true) }

    /** Opera SIEMPRE sobre la familia capturada por el llamador: si el usuario
     *  cambia de familia con un sync en vuelo, ni el cursor ni el pull sin
     *  proteccion pueden tocar la familia nueva. Devuelve false si la sesion
     *  cambio y se dejo a medias. */
    private suspend fun pullOnce(
        familyId: String, session: CacheOwner, protectPending: Boolean,
        from: String? = sessionStore.lastSyncTimeFor(familyId), maxPages: Int = MAX_PULL_PAGES,
        onPage: (SyncPullDto) -> Unit = {}
    ): Boolean {
        var since = from
        var pages = 0
        var skippedPending = false
        val noticed = DownloadNotices()
        // La descarga puede durar más que el margen que el servidor resta a serverTime: la hora de una
        // página posterior dejaría atrás lo que se confirmó después de leer las primeras.
        var firstServerTime: String? = null
        while (true) {
            val response = api.pullSync(familyId, since, PULL_PAGE_SIZE)
            // Guard de sesion: cambiar de familia con un sync en vuelo es
            // legitimo (cursor por familia), pero tras logout o cambio de
            // usuario este pull no debe repoblar Room ni tocar el cursor.
            if (applyPullPage(familyId, session, response, protectPending, noticed) ?: return false) skippedPending = true
            onPage(response)
            val serverTime = firstServerTime ?: response.serverTime.also { firstServerTime = it }
            val nextSince = response.nextSince
            if (response.hasMore != true || nextSince == null) {
                // lastSyncTime solo avanza al completar el pull: si se interrumpe,
                // la proxima sincronizacion repite paginas (upsert idempotente).
                // Tampoco avanza si se conservaron pendientes en conflicto: el pull tras su 409
                // debe volver a traerlos desde este cursor.
                if (!skippedPending) sessionStore.setLastSyncTime(familyId, serverTime, session.cacheGeneration)
                return true
            }
            if (++pages >= maxPages) {
                // Corte defensivo: se guarda el avance (salvo conflictos que el 409 debe volver a
                // traer) y se avisa para que el worker reintente y siga desde aquí.
                if (!skippedPending) sessionStore.setLastSyncTime(
                    familyId, if (Instant.parse(nextSince) < Instant.parse(serverTime)) nextSince else serverTime,
                    session.cacheGeneration
                )
                throw IncompletePullException()
            }
            since = nextSince
        }
    }

    /**
     * Tras un 409: trae sin proteger lo cambiado desde el cursor y gana el servidor en las filas que
     * otro tocó. Si la fila que chocó no llega, quedó detrás del cursor y cada push repetiría el mismo
     * 409: se busca desde el principio. Lo pendiente que el servidor no cambió se conserva siempre.
     */
    private suspend fun recoverFromConflict(familyId: String, session: CacheOwner, sent: Map<String, Long>) {
        val cursor = sessionStore.lastSyncTimeFor(familyId)
        var explained = false
        pullOnce(familyId, session, protectPending = false, from = cursor) {
            if (it.explainsConflict(sent)) explained = true
        }
        if (!explained && cursor != null && isCurrent(session)) {
            pullOnce(familyId, session, protectPending = false, from = null)
        }
    }

    /** Devuelve si conservó alguna fila pendiente que el servidor también cambió, o null si la sesión ya no es la misma. */
    private suspend fun applyPullPage(
        familyId: String, session: CacheOwner, response: SyncPullDto, protectPending: Boolean, noticed: DownloadNotices
    ): Boolean? =
        // Los pendientes se leen en la misma transacción que se escribe: una edición de la
        // pantalla entre medias no puede quedar pisada por la versión del servidor.
        transactor.run {
            // Aquí dentro: comprobado antes, el vaciado de Room al cerrar la sesión podría colarse en medio.
            if (!isCurrent(session)) return@run null
            var skipped = false
            val sent = database.sentChangeDao().findAll(familyId)
            val sentFromHere = sentFromHere(sent)
            val notices = linkedMapOf<String, DiscardedChangeEntity>()
            fun notice(id: String, kind: DiscardedKind, name: String, change: DiscardedChange) {
                notices.putIfAbsent(id, DiscardedChangeEntity(id, familyId, kind, name, change, occurrence = UUID.randomUUID().toString()))
            }
            fun <E : SyncRow> merged(
                pulled: List<E>, pending: List<E>, withVersion: (E, Long) -> E, onDiscarded: (E, DiscardedChange) -> Unit = { _, _ -> }
            ): List<E> {
                val merge = mergePulled(pulled, pending, recovering = !protectPending, withVersion, sentFromHere, ::serverWinsWithoutBase, noticed.content)
                if (merge.conflict) skipped = true
                merge.discarded.forEach { (row, change) -> onDiscarded(row, change) }
                return merge.rows
            }
            // Todo lo pendiente se lee antes de escribir: el contenido deja de estarlo si llega el borrado de su receta.
            val pendingRecipes = with(database.recipeDao()) { findPendingCreate(familyId) + findPendingDelete(familyId) }
            val pendingIngredients = database.recipeIngredientDao().findUnconfirmed(familyId)
            val pendingSteps = database.recipeStepDao().findUnconfirmed(familyId)
            val pendingStock = with(database.stockDao()) { findPendingCreate(familyId) + findPendingDelete(familyId) }
            val pendingFavorites = with(database.favoriteRecipeDao()) { findPendingCreate(familyId) + findPendingDelete(familyId) }

            val recipes = merged(response.recipes.orEmpty().map { it.toEntity() }, pendingRecipes, { row, version -> row.copy(syncVersion = version) }) { row, change ->
                notice(row.id, DiscardedKind.RECIPE, row.title, change)
            }
            database.recipeDao().upsertAll(recipes)
            // Un ingrediente o un paso se cuenta como un cambio de su receta, que puede llegar en otra página
            val pulledIngredients = response.ingredients.orEmpty().map { it.toEntity() }
            val pulledSteps = response.steps.orEmpty().map { it.toEntity() }
            val changedInside = mutableSetOf<String>()
            database.recipeIngredientDao().upsertAll(
                merged(pulledIngredients, pendingIngredients, { row, version -> row.copy(syncVersion = version) }) { row, _ -> changedInside += row.recipeId })
            database.recipeStepDao().upsertAll(
                merged(pulledSteps, pendingSteps, { row, version -> row.copy(syncVersion = version) }) { row, _ -> changedInside += row.recipeId })
            recipes.filter { it.deleted && it.syncVersion > 0 }.forEach { recipe ->
                // Quien también la borró aquí no pierde nada
                val deletedHere = pendingRecipes.any { it.id == recipe.id && it.deleted }
                val lostInside = pendingIngredients.any { it.recipeId == recipe.id && it.isLostWithParent(pulledIngredients) } ||
                    pendingSteps.any { it.recipeId == recipe.id && it.isLostWithParent(pulledSteps) } ||
                    database.discardedChangeDao().findById(recipe.id)?.let { it.change == DiscardedChange.EDIT && it in noticed } == true
                if (!deletedHere && lostInside) {
                    notice(recipe.id, DiscardedKind.RECIPE, recipe.title, DiscardedChange.EDIT_OF_DELETED)
                }
                settleContentOfDeletedRecipe(recipe.id)
            }
            if (changedInside.isNotEmpty()) database.recipeDao().findByIds(changedInside.toList()).filter { !it.deleted }
                .forEach { notice(it.id, DiscardedKind.RECIPE, it.title, DiscardedChange.EDIT) }
            database.stockDao().upsertAll(
                merged(response.stockItems.orEmpty().map { it.toEntity() }, pendingStock, { row, version -> row.copy(syncVersion = version) }) { row, change ->
                    notice(row.id, DiscardedKind.STOCK, row.name, change)
                })
            database.menuItemDao().upsertAll(response.menuItems.orEmpty().map { it.toEntity() })
            if (applyPulledShopping(familyId, response, recovering = !protectPending, sentFromHere, noticed, ::notice)) skipped = true
            val pulledFavorites = response.favoriteRecipes.orEmpty().map { it.toEntity() }
            // Un favorito quitado aquí sin confirmar no cuenta como marcado, aunque el servidor lo traiga: la retirada puede
            // haber salido y estar aún procesándose allí.
            val favorites = merged(pulledFavorites, pendingFavorites, { row, version -> row.copy(syncVersion = version) })
                .map { unmarkedAfterwards(it, pendingFavorites, sent) }
            val settledMarks = pulledFavorites.flatMap { settledMarks(it, pendingFavorites, sent) } +
                favorites.flatMap { marksSatisfiedBy(it, pendingFavorites) }
            database.favoriteRecipeDao().upsertAll(favorites + settledMarks.map(::discarded))
            // Separadas antes de comparar: el servidor ya les quitó la receta al borrarla
            database.familyNoteDao().detachFromDeletedRecipes(familyId)
            val pendingNotes = with(database.familyNoteDao()) { findPendingCreate(familyId) + findPendingDelete(familyId) }.associateBy { it.id }
            val deletedRecipes = pendingRecipes.filter { it.deleted }.map { it.id }.toSet()
            val pulledNotes = response.familyNotes.orEmpty().map { it.toEntity() }
            // Se comparan como se enviaron: con su receta si fue antes de borrarla y sin ella si fue después. La que siga
            // pendiente la conserva aquí.
            val notesAsSent = pulledNotes.mapNotNull { remote ->
                pendingNotes[remote.id]?.let { if (it.contentDigest() == remote.contentDigest()) it else it.toSend(deletedRecipes) }
            }
            database.familyNoteDao().upsertAll(
                merged(pulledNotes, notesAsSent, { row, version -> pendingNotes.getValue(row.id).copy(syncVersion = version) }) { row, change ->
                    notice(row.id, DiscardedKind.NOTE, row.title, change)
                })
            database.recipePhotoDao().upsertAll(response.recipePhotos.orEmpty().map { it.toEntity() })
            if (sent.isNotEmpty()) database.sentChangeDao().forgetSettled(familyId)
            if (notices.isNotEmpty()) database.discardedChangeDao().upsertAll(notices.values.toList())
            noticed.add(notices.values)
            noticed.content += pendingIngredients.filter { it.recipeId in notices } + pendingSteps.filter { it.recipeId in notices }
            skipped
        }

    /**
     * Al marcar una receta, el servidor puede guardar el favorito con otro identificador, y aquí no se sabe si la respuesta
     * se perdió. Si ya no está marcada, lo que hay que quitar es el del servidor: el que dejó esa subida, que se reconoce por la
     * versión aunque llegara después de quitarlo aquí. Solo si no se sabe qué versión daría ninguna de las veces que se
     * marcó se compara la hora. Con el mismo identificador ya ha decidido [mergePulled].
     */
    private suspend fun unmarkedAfterwards(
        remote: FavoriteRecipeEntity, pending: List<FavoriteRecipeEntity>, sent: List<SentChangeEntity>
    ): FavoriteRecipeEntity {
        val removed = pending.filter { it.deleted && it.syncVersion == 0L && it.recipeId == remote.recipeId && it.id != remote.id }
        val expected = sent.filter { change -> removed.any { it.id == change.id } }
        val removedAfterwards =
            if (expected.isNotEmpty()) expected.any { it.resultVersion == remote.syncVersion }
            else removed.any { Instant.parse(it.updatedAt) > Instant.parse(remote.updatedAt) }
        val unmarked = !remote.deleted && remote.syncVersion > 0 && removedAfterwards &&
            database.favoriteRecipeDao().findAllByRecipeId(remote.recipeId, remote.familyId).isEmpty()
        return if (unmarked) remote.copy(deleted = true, syncVersion = dirtyVersion(remote.syncVersion)) else remote
    }

    /**
     * Marcas de aquí que no hay que repetir: se enviaron sin saber si llegaron, y el favorito del servidor ya tiene la versión
     * que dejaban o una posterior, pero está quitado: lo quitó otra persona después. Si está marcado decide [marksSatisfiedBy],
     * cuando ese favorito llega a Room: antes, la receta se quedaría aquí sin ninguna marca.
     */
    private fun settledMarks(
        remote: FavoriteRecipeEntity, pending: List<FavoriteRecipeEntity>, sent: List<SentChangeEntity>
    ): List<FavoriteRecipeEntity> = pending.filter { mark ->
        val expected = sent.filter { it.id == mark.id }.maxOfOrNull { it.resultVersion }
        remote.deleted && !mark.deleted && mark.recipeId == remote.recipeId && mark.id != remote.id &&
            expected != null && remote.syncVersion >= expected
    }

    /**
     * Marcas de aquí sin nada que subir: la receta ya está marcada en el servidor. Manda ese favorito, y repetirlas desharía
     * que otra persona lo quite después.
     */
    private fun marksSatisfiedBy(remote: FavoriteRecipeEntity, pending: List<FavoriteRecipeEntity>): List<FavoriteRecipeEntity> =
        if (remote.deleted) emptyList()
        else pending.filter { !it.deleted && it.recipeId == remote.recipeId && it.id != remote.id }

    /** Como da por descartada el servidor una marca cuando recupera otro favorito de la misma receta. */
    private fun discarded(mark: FavoriteRecipeEntity) = mark.copy(deleted = true, syncVersion = 1L)

    /** Si el contenido de una fila del servidor es el de un cambio enviado desde aquí cuya respuesta no llegó. */
    private fun sentFromHere(sent: List<SentChangeEntity>): (SyncRow) -> Boolean = { row ->
        val possible = sent.filter { it.id == row.id && it.resultVersion == row.syncVersion }
        possible.isNotEmpty() && row.contentDigest().let { content -> possible.any { it.content == content } }
    }

    /**
     * Antes de subir, se apunta lo que va a cambiar en filas que el servidor ya tiene. En Room, porque la aplicación puede
     * cerrarse antes de saber si llegó. Devuelve lo que no estaba ya apuntado, o null si la sesión ya no es la misma.
     */
    private suspend fun rememberSent(
        familyId: String, session: CacheOwner, batch: PendingBatch
    ): List<SentChangeEntity>? = transactor.run {
        // Dentro: mientras se leía Room pudo entrar otra persona, y el lote saldría con su sesión
        if (!isCurrent(session)) return@run null
        val edited = batch.recipes.first + batch.ingredients + batch.steps + batch.stock.first + batch.notes.first +
            batch.shoppingLists.first + batch.shoppingItems.first
        val changes = edited.filter { !it.deleted }.mapNotNull { it.asSentChange(familyId) } + remarkedFavorites(familyId, batch)
        changes.zip(database.sentChangeDao().insertAll(changes)).filter { (_, inserted) -> inserted != -1L }.map { it.first }
    }

    /**
     * Marcar de nuevo una receta recupera en el servidor el favorito que se quitó, con el identificador y la versión que
     * siguen a los que se conocen aquí. Si su borrado va en el mismo lote, se aplica antes y son dos versiones más.
     */
    private suspend fun remarkedFavorites(familyId: String, batch: PendingBatch): List<SentChangeEntity> =
        batch.favorites.first.filter { it.syncVersion == 0L }.flatMap { marked ->
            database.favoriteRecipeDao().findRemoved(marked.recipeId, familyId).mapNotNull { removed ->
                val version = pushBaseVersion(removed.syncVersion) ?: return@mapNotNull null
                SentChangeEntity(marked.id, version + if (removed.syncVersion < 0) 2 else 1, marked.contentDigest(), familyId)
            }
        }

    /** El servidor confirmó el borrado de la receta y borró con ella su contenido, también el que aquí esperaba para subir. */
    private suspend fun settleContentOfDeletedRecipe(recipeId: String) {
        with(database.recipeIngredientDao()) { forgetUnsentOfRecipe(recipeId); markDeletedWithRecipe(recipeId) }
        with(database.recipeStepDao()) { forgetUnsentOfRecipe(recipeId); markDeletedWithRecipe(recipeId) }
    }

    /** Devuelve si conservó algún pendiente en conflicto. Corre dentro de la transacción del pull. */
    private suspend fun applyPulledShopping(
        familyId: String, response: SyncPullDto, recovering: Boolean, sentFromHere: (SyncRow) -> Boolean, noticed: DownloadNotices,
        notice: (id: String, kind: DiscardedKind, name: String, change: DiscardedChange) -> Unit
    ): Boolean {
        val listDao = database.shoppingListDao()
        val itemDao = database.shoppingListItemDao()
        val noticeDao = database.discardedChangeDao()
        val pulledItems = response.shoppingListItems.orEmpty().map { it.toEntity() }
        // Lo que se borró aquí con su lista no se avisa aparte, llegue la lista en esta página o en otra
        val listsOfItems = pulledItems.map { it.shoppingListId }.distinct()
        val deletedHere = if (listsOfItems.isEmpty()) emptySet() else
            listDao.findByIds(listsOfItems).filter { it.deleted }.map { it.id }
        val pulledLists = response.shoppingLists.orEmpty()
        val knownLists = if (pulledLists.isEmpty()) emptyList() else listDao.findByIds(pulledLists.map { it.id }).filter { it.familyId == familyId }
        val pendingLists = knownLists.filter { it.syncVersion <= 0 }
        val lists = mergePulled(
            pulledLists.map { it.toEntity() }, pendingLists, recovering, { row, version -> row.copy(syncVersion = version) }, sentFromHere
        )
        listDao.upsertAll(lists.rows)
        lists.discarded.forEach { (list, change) ->
            notice(list.id, DiscardedKind.SHOPPING_LIST, list.name, change)
            if (change == DiscardedChange.DELETE) noticed.content += itemDao.findByList(list.id).filter { it.syncVersion <= 0 }
        }
        // Otro dispositivo borró la lista y el servidor borró en cascada sus productos.
        lists.rows.filter { it.deleted && it.syncVersion > 0 }.forEach { list ->
            // Sus productos pudieron llegar antes, borrados con ella: cuentan como la lista
            val itemNotices = noticeDao.findByItemsOf(list.id).filter { it.change == DiscardedChange.EDIT_OF_DELETED && it in noticed }
            if (knownLists.any { it.id == list.id && !it.deleted } &&
                (itemNotices.isNotEmpty() || itemDao.findByList(list.id).any { it.isLostWithParent(pulledItems) })) {
                noticeDao.forget(itemNotices.map { it.occurrence })
                notice(list.id, DiscardedKind.SHOPPING_LIST, list.name, DiscardedChange.EDIT_OF_DELETED)
            }
            settleItemsOfDeletedList(list.id)
        }

        val pendingItems = if (pulledItems.isEmpty()) emptyList() else itemDao.findByIds(pulledItems.map { it.id })
            .filter { it.syncVersion <= 0 }
        val items = mergePulled(
            pulledItems, pendingItems, recovering, { row, version -> row.copy(syncVersion = version) }, sentFromHere,
            alreadyCounted = noticed.content
        )
        itemDao.upsertAll(items.rows)
        items.discarded.filter { (item, _) -> item.shoppingListId !in deletedHere }
            .forEach { (item, change) -> notice(item.id, DiscardedKind.SHOPPING_ITEM, item.name, change) }
        return lists.conflict || items.conflict
    }

    suspend fun pushThenPull() = syncing { familyId, session -> pushThenPullLocked(familyId, session) }

    /** Si la familia activa tiene algo guardado aquí que aún no está en el servidor. */
    suspend fun hasPending(): Boolean {
        val familyId = sessionStore.familyId ?: return false
        return database.pendingSyncDao().observePending(familyId).first().isNotEmpty()
    }

    /**
     * Para «Actualizar»: tras un corte por el tope de páginas sigue desde el avance guardado. Devuelve
     * false si aún falta tras [MAX_SYNC_ROUNDS] rondas; lo que queda lo completa el worker.
     */
    suspend fun syncUntilComplete(): Boolean {
        repeat(MAX_SYNC_ROUNDS) {
            try {
                pushThenPull()
                return true
            } catch (e: IncompletePullException) {
                // Sigue la siguiente ronda desde el avance guardado
            }
        }
        return false
    }

    /**
     * Tras actualizar desde la app anterior, antes de subir nada: una descarga completa dice qué filas
     * con versión 0 eran copias y cuáles cambios propios. Si falla, se repite entera la próxima vez.
     */
    private suspend fun resolveLegacyCopies(familyId: String, session: CacheOwner): Boolean {
        val dao = database.legacyCopyDao()
        if (!dao.exist(familyId, UNRESOLVED_SYNC_VERSION)) return true
        if (!pullOnce(familyId, session, protectPending = true, from = null, maxPages = MAX_FULL_PULL_PAGES)) return false
        dao.settleUnknownToServer(familyId, UNRESOLVED_SYNC_VERSION)
        return true
    }

    /** Lo pendiente de subir; en cada pareja, primero altas y ediciones y después borrados. */
    private class PendingBatch(
        val recipes: Pair<List<RecipeEntity>, List<RecipeEntity>>,
        val ingredients: List<RecipeIngredientEntity>,
        val steps: List<RecipeStepEntity>,
        val stock: Pair<List<StockItemEntity>, List<StockItemEntity>>,
        val shoppingLists: Pair<List<ShoppingListEntity>, List<ShoppingListEntity>>,
        val shoppingItems: Pair<List<ShoppingListItemEntity>, List<ShoppingListItemEntity>>,
        val favorites: Pair<List<FavoriteRecipeEntity>, List<FavoriteRecipeEntity>>,
        val notes: Pair<List<FamilyNoteEntity>, List<FamilyNoteEntity>>
    ) {
        fun isEmpty() = ingredients.isEmpty() && steps.isEmpty() && listOf(recipes, stock, shoppingLists, shoppingItems, favorites, notes)
            .all { (edited, deleted) -> edited.isEmpty() && deleted.isEmpty() }
    }

    /**
     * Todas las colas salen de una misma foto de Room: un borrado entre ellas mezclaría contenido
     * activo con su receta o su lista ya borrada.
     */
    private suspend fun readPendingBatch(familyId: String): PendingBatch = transactor.run {
        // El servidor rechaza el lote entero si una nota es de una receta borrada. Mientras no confirme el borrado, la nota
        // solo se separa en lo que se envía: si lo rechaza, la receta sigue ahí.
        database.familyNoteDao().detachFromDeletedRecipes(familyId)
        val deletedRecipes = database.recipeDao().findPendingDelete(familyId)
        val deletedIds = deletedRecipes.map { it.id }.toSet()
        PendingBatch(
            recipes = database.recipeDao().findPendingCreate(familyId) to deletedRecipes,
            ingredients = database.recipeIngredientDao().findPending(familyId),
            steps = database.recipeStepDao().findPending(familyId),
            stock = with(database.stockDao()) { findPendingCreate(familyId) to findPendingDelete(familyId) },
            shoppingLists = with(database.shoppingListDao()) { findPendingUpsert(familyId) to findPendingDelete(familyId) },
            shoppingItems = with(database.shoppingListItemDao()) { findPendingUpsert(familyId) to findPendingDelete(familyId) },
            favorites = with(database.favoriteRecipeDao()) { findPendingCreate(familyId) to findPendingDelete(familyId) },
            notes = database.familyNoteDao().findPendingCreate(familyId)
                .map { it.toSend(deletedIds) } to
                database.familyNoteDao().findPendingDelete(familyId)
        )
    }

    /** Una nota de una receta que se está borrando se envía sin ella. */
    private fun FamilyNoteEntity.toSend(deletedRecipes: Set<String>): FamilyNoteEntity =
        if (recipeId in deletedRecipes) copy(recipeId = null, recipeTitle = null) else this

    private fun pushRequestFor(batch: PendingBatch): SyncPushRequestDto {
        val (pendingRecipes, pendingRecipeDel) = batch.recipes
        val pendingIngredients = batch.ingredients
        val pendingSteps = batch.steps
        val (pendingStock, pendingStockDelete) = batch.stock
        val (pendingShoppingLists, pendingShoppingListDel) = batch.shoppingLists
        val (pendingShoppingItems, pendingShoppingItemDel) = batch.shoppingItems
        val (pendingFavorites, pendingFavoriteDel) = batch.favorites
        val (pendingNotes, pendingNoteDelete) = batch.notes

        val recipePushItems = pendingRecipes.map {
            SyncRecipePushItemDto(id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion),
                title = it.title, description = it.description, servings = it.servings,
                prepMinutes = it.prepMinutes, cookMinutes = it.cookMinutes,
                difficulty = it.difficulty, deleted = false)
        } + pendingRecipeDel.map {
            SyncRecipePushItemDto(id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion), deleted = true)
        }

        // Los borrados van sin contenido: un dato no válido de una versión anterior haría rechazar todo el lote
        val ingredientPushItems = pendingIngredients.map {
            val item = SyncIngredientPushItemDto(id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion), recipeId = it.recipeId,
                position = it.position, deleted = it.deleted)
            if (it.deleted) item else item.copy(name = it.name, quantity = it.quantity, unit = it.unit, note = it.note)
        }

        val stepPushItems = pendingSteps.map {
            val item = SyncStepPushItemDto(id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion), recipeId = it.recipeId,
                position = it.position, deleted = it.deleted)
            if (it.deleted) item else item.copy(instruction = it.instruction, timerMinutes = it.timerMinutes)
        }

        val stockPushItems = pendingStock.map {
            SyncStockItemPushItemDto(id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion),
                name = it.name, quantity = it.quantity, unit = it.unit,
                lowStockThreshold = it.lowStockThreshold, expiresAt = it.expiresAt,
                note = it.note, deleted = false)
        } + pendingStockDelete.map {
            SyncStockItemPushItemDto(id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion), deleted = true)
        }

        val notePushItems = pendingNotes.map {
            SyncFamilyNotePushItemDto(id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion),
                recipeId = it.recipeId, title = it.title, body = it.body,
                pinned = it.pinned, deleted = false)
        } + pendingNoteDelete.map {
            SyncFamilyNotePushItemDto(id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion), deleted = true)
        }

        val shoppingItemPushItems = pendingShoppingItems.map {
            SyncShoppingListItemPushItemDto(
                id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion), shoppingListId = it.shoppingListId,
                position = it.position, name = it.name, quantity = it.quantity,
                unit = it.unit, checked = it.checked, note = it.note, deleted = false
            )
        } + pendingShoppingItemDel.map {
            SyncShoppingListItemPushItemDto(
                id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion), shoppingListId = it.shoppingListId,
                position = it.position, deleted = true
            )
        }

        // El servidor procesa las listas antes que los productos del mismo lote, así que una
        // lista creada sin red y sus productos pueden subir juntos.
        val shoppingListPushItems = pendingShoppingLists.map {
            // Con versión base también al renombrar: así el servidor detecta que otro miembro la
            // cambió o borró entretanto, y el 409 trae su estado. Las copias antiguas sin versión
            // fiable suben sin base y siguen la regla del servidor para ese caso.
            SyncShoppingListPushItemDto(
                id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion), name = it.name,
                plannedFrom = it.plannedFrom, plannedTo = it.plannedTo, note = it.note,
                completed = it.completed, deleted = false
            )
        } + pendingShoppingListDel.map {
            SyncShoppingListPushItemDto(id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion), deleted = true)
        }

        val favoritePushItems = pendingFavorites.map {
            SyncFavoriteRecipePushItemDto(id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion), recipeId = it.recipeId, deleted = false)
        } + pendingFavoriteDel.map {
            SyncFavoriteRecipePushItemDto(id = it.id, baseSyncVersion = pushBaseVersionOrNew(it.syncVersion), deleted = true)
        }

        return SyncPushRequestDto(
            recipes = recipePushItems,
            ingredients = ingredientPushItems,
            steps = stepPushItems,
            stockItems = stockPushItems.ifEmpty { null },
            shoppingLists = shoppingListPushItems.ifEmpty { null },
            shoppingListItems = shoppingItemPushItems.ifEmpty { null },
            favoriteRecipes = favoritePushItems.ifEmpty { null },
            familyNotes = notePushItems.ifEmpty { null }
        )
    }

    /**
     * Como [pullOnce], opera siempre sobre la familia y la persona capturadas por el llamador.
     * [retry]: segunda y última subida de esta sincronización, con lo que sigue siendo válido tras un 409 o un 400.
     */
    private suspend fun pushThenPullLocked(familyId: String, session: CacheOwner, retry: PendingBatch? = null) {
        if (retry == null && !resolveLegacyCopies(familyId, session)) return

        var batch = retry ?: readPendingBatch(familyId)
        // En la segunda subida la descarga acaba de hacerse
        var pulled = retry != null
        if (!pulled && batch.favorites.first.isNotEmpty()) {
            // Antes de marcar una receta hay que saber en qué versión está su favorito: es lo que dice después si la marca
            // llegó. Se mira en el lote que se va a subir, o se colaría una marca hecha entretanto. Sin el tope de páginas,
            // que cortaría siempre antes de subir.
            if (!pullOnce(familyId, session, protectPending = true, maxPages = MAX_FULL_PULL_PAGES)) return
            pulled = true
            batch = readPendingBatch(familyId)
        }
        if (batch.isEmpty()) {
            // Sin cambios propios no hay push: a un MEMBER le daría 403 y nunca llegaría al pull.
            if (!pulled) pullOnce(familyId, session, protectPending = true)
            return
        }

        val pushRequest = pushRequestFor(batch)

        currentCoroutineContext().ensureActive()
        try {
            // Desde que se apunta lo que se envía hasta guardar la respuesta no se corta, aunque WorkManager cancele: el
            // servidor ya tendría una versión nueva y lo que se editara después perdería contra ella, o quedaría
            // apuntado algo que no llegó a enviarse o que el servidor rechazó.
            val sent = withContext(NonCancellable) {
                val remembered = rememberSent(familyId, session, batch) ?: return@withContext false
                val response = try {
                    api.pushSync(familyId, pushRequest)
                } catch (e: HttpException) {
                    // De este envío ya se sabe que no llegó a guardarse; de los anteriores sin respuesta, no
                    if (e.isRejection()) transactor.run { if (acceptsAcks(session)) database.sentChangeDao().forget(remembered) }
                    throw e
                }
                applyAcks(familyId, session, batch, response)
                true
            }
            if (!sent) return
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // NonCancellable no avisa al terminar de que cancelaron el trabajo entretanto
            currentCoroutineContext().ensureActive()
            if (e !is HttpException) throw e
            if (e.code() == 409) {
                // Conflicto de lote completo: lo pendiente que nadie más tocó se vuelve a subir ya, o
                // esperaría a la siguiente sincronización. Una sola vez: si vuelve a chocar, espera.
                if (retry != null) return
                recoverFromConflict(familyId, session, pushRequest.baseVersions())
                val remaining = readPendingBatch(familyId)
                if (sessionStore.familyId == familyId && isCurrent(session)) pushThenPullLocked(familyId, session, remaining)
                return
            }
            if (e.code() == 400 || e.code() == 403) {
                // Lote rechazado (p. ej., productos para una lista que otro miembro borró). Sin
                // este pull el worker reintentaría el mismo lote para siempre: se trae el estado
                // del servidor conservando lo pendiente, y el siguiente push ya no incluye los
                // productos de listas borradas. Con 403 no hay permiso para subir: en lo que otro
                // cambió gana el servidor, o el cursor esperaría para siempre.
                val updated = try {
                    pullOnce(familyId, session, protectPending = e.code() == 400)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (incomplete: IncompletePullException) {
                    throw incomplete // la siguiente ronda sigue desde el avance guardado
                } catch (pullError: Exception) {
                    e.addSuppressed(pullError) // cuenta el rechazo, no el corte al traer cambios
                    false
                }
                // Si la descarga quitó del lote lo que sobraba, lo demás se sube ya. La misma petición
                // volvería a rechazarse.
                if (e.code() == 400 && retry == null && updated) {
                    val remaining = readPendingBatch(familyId)
                    if (pushRequestFor(remaining) != pushRequest && sessionStore.familyId == familyId && isCurrent(session)) {
                        pushThenPullLocked(familyId, session, remaining)
                        return
                    }
                }
            }
            throw e
        }

        currentCoroutineContext().ensureActive()
        if (!isCurrent(session)) return
        // La respuesta de push solo contiene ACKs de lo empujado, no los cambios de otros
        // miembros: se aplican SIN avanzar lastSyncTime y el resto se trae con pullOnce().
        if (!pullOnce(familyId, session, protectPending = true)) return
        // Un favorito quitado que el servidor no conocía ya se ha comparado con el que tuviera de esa receta
        val unmarked = batch.favorites.second.filter { it.syncVersion == 0L }.map { it.id }
        if (unmarked.isNotEmpty()) transactor.run { if (isCurrent(session)) database.favoriteRecipeDao().forgetUnsentDeletes(unmarked) }
    }

    private suspend fun applyAcks(familyId: String, session: CacheOwner, batch: PendingBatch, response: SyncPullDto) {
        val (pendingRecipes, pendingRecipeDel) = batch.recipes
        val pendingIngredients = batch.ingredients
        val pendingSteps = batch.steps
        val (pendingStock, pendingStockDelete) = batch.stock
        val (pendingShoppingLists, pendingShoppingListDel) = batch.shoppingLists
        val (pendingShoppingItems, pendingShoppingItemDel) = batch.shoppingItems
        val (pendingFavorites, pendingFavoriteDel) = batch.favorites
        val (pendingNotes, pendingNoteDelete) = batch.notes
        // Lectura del estado actual y escritura de los ACK en una transacción: una escritura de la
        // pantalla entre ambas quedaría pisada por un ACK calculado sobre la lectura anterior.
        sessionStore.cacheReplacement.withLock { transactor.run {
            // Dentro, como en el pull: tras vaciar Room, cada fila que falta parecería borrada a propósito.
            if (!acceptsAcks(session)) return@run
            val recipeAcks = response.recipes.orEmpty().map { it.toEntity() }
            val recipes = reconcileAcks(
                recipeAcks, pendingRecipes + pendingRecipeDel, database.recipeDao().findByIds(recipeAcks.map { it.id }),
                withVersion = { row, version -> row.copy(syncVersion = version) }
            )
            database.recipeDao().upsertAll(recipes)
            val unknownRecipes = pendingRecipeDel.filter { it.syncVersion == 0L }.map { it.id } - recipeAcks.map { it.id }.toSet()
            unknownRecipes.forEach { settleContentOfDeletedRecipe(it) }
            database.recipeDao().forgetUnsentDeletes(unknownRecipes)
            val ingredientAcks = response.ingredients.orEmpty().map { it.toEntity() }
            database.recipeIngredientDao().upsertAll(reconcileAcks(
                ingredientAcks, pendingIngredients, database.recipeIngredientDao().findByIds(ingredientAcks.map { it.id }),
                withVersion = { row, version -> row.copy(syncVersion = version) }
            ))
            database.recipeIngredientDao().forgetUnsentDeletes(pendingIngredients.filter { it.deleted }.map { it.id } - ingredientAcks.map { it.id }.toSet())
            val stepAcks = response.steps.orEmpty().map { it.toEntity() }
            database.recipeStepDao().upsertAll(reconcileAcks(
                stepAcks, pendingSteps, database.recipeStepDao().findByIds(stepAcks.map { it.id }),
                withVersion = { row, version -> row.copy(syncVersion = version) }
            ))
            database.recipeStepDao().forgetUnsentDeletes(pendingSteps.filter { it.deleted }.map { it.id } - stepAcks.map { it.id }.toSet())
            recipes.filter { it.deleted && it.syncVersion > 0 }.forEach { settleContentOfDeletedRecipe(it.id) }
            val stockAcks = response.stockItems.orEmpty().map { it.toEntity() }
            database.stockDao().upsertAll(reconcileAcks(
                stockAcks, pendingStock + pendingStockDelete, database.stockDao().findByIds(stockAcks.map { it.id }),
                withVersion = { row, version -> row.copy(syncVersion = version) }
            ))
            database.stockDao().forgetUnsentDeletes(pendingStockDelete.map { it.id } - stockAcks.map { it.id }.toSet())
            database.menuItemDao().upsertAll(response.menuItems.orEmpty().map { it.toEntity() })
            val serverLists = response.shoppingLists.orEmpty().map { it.toEntity() }
            val listAcks = reconcileAcks(
                serverLists, pendingShoppingLists + pendingShoppingListDel,
                database.shoppingListDao().findByIds(serverLists.map { it.id }),
                withVersion = { row, version -> row.copy(syncVersion = version) }
            )
            database.shoppingListDao().upsertAll(listAcks)
            val itemAcks = response.shoppingListItems.orEmpty().map { it.toEntity() }
            database.shoppingListItemDao().upsertAll(reconcileAcks(
                itemAcks, pendingShoppingItems + pendingShoppingItemDel,
                database.shoppingListItemDao().findByIds(itemAcks.map { it.id }),
                withVersion = { row, version -> row.copy(syncVersion = version) }
            ))
            listAcks.filter { it.deleted && it.syncVersion > 0 }.forEach { settleItemsOfDeletedList(it.id) }
            forgetDeletesUnknownToServer(
                pendingShoppingListDel, pendingShoppingItemDel,
                response.shoppingLists.orEmpty().map { it.id }.toSet(),
                response.shoppingListItems.orEmpty().map { it.id }.toSet()
            )
            val favoriteAcks = response.favoriteRecipes.orEmpty().map { it.toEntity() }
            val sentFavorites = pendingFavorites + pendingFavoriteDel
            val createdFavoriteIds = pendingFavorites.map { it.id }.toSet()
            // Si el servidor ya tenía el favorito con otro identificador, responde con el suyo. Quien lo
            // quitó durante la subida quitó el de aquí: lo que queda por borrar es el del servidor.
            val unmarkedRecipes = pendingFavorites.map { it.recipeId }.toSet()
                .filter { database.favoriteRecipeDao().findAllByRecipeId(it, familyId).isEmpty() }
            // Si se quitó y se volvió a marcar durante la subida, no se espera a la descarga siguiente, que puede fallar. Aquí
            // el servidor ya ha acabado con lo enviado: si la da por marcada, lo está aunque aquí se quitara entre medias.
            val pendingMarks = database.favoriteRecipeDao().findPendingCreate(familyId)
            val (alreadyMarked, otherAcks) = favoriteAcks.partition { marksSatisfiedBy(it, pendingMarks).isNotEmpty() }
            val favorites = reconcileAcks(
                otherAcks, sentFavorites,
                database.favoriteRecipeDao().findByIds(otherAcks.map { it.id }),
                withVersion = { row, version -> row.copy(syncVersion = version) }
            ).map {
                if (it.id in createdFavoriteIds || it.deleted || it.recipeId !in unmarkedRecipes) it
                else it.copy(deleted = true, syncVersion = dirtyVersion(it.syncVersion))
            }
            database.favoriteRecipeDao().upsertAll(
                alreadyMarked + favorites + alreadyMarked.flatMap { marksSatisfiedBy(it, pendingMarks) }.map(::discarded))
            database.familyNoteDao().detachFromDeletedRecipes(familyId)
            val noteAcks = response.familyNotes.orEmpty().map { it.toEntity() }
            database.familyNoteDao().upsertAll(reconcileAcks(
                noteAcks, pendingNotes + pendingNoteDelete, database.familyNoteDao().findByIds(noteAcks.map { it.id }),
                withVersion = { row, version -> row.copy(syncVersion = version) }
            ))
            database.familyNoteDao().forgetUnsentDeletes(pendingNoteDelete.map { it.id } - noteAcks.map { it.id }.toSet())
            database.recipePhotoDao().upsertAll(response.recipePhotos.orEmpty().map { it.toEntity() })
        } }
    }

    /**
     * Borrados sin versión base (filas nunca confirmadas) que no tienen ACK: el servidor no las tenía,
     * así que nunca llegaron y se borran del todo, salvo que hayan cambiado mientras subía el lote.
     */
    private suspend fun forgetDeletesUnknownToServer(
        sentLists: List<ShoppingListEntity>, sentItems: List<ShoppingListItemEntity>,
        ackedListIds: Set<String>, ackedItemIds: Set<String>
    ) {
        val listDao = database.shoppingListDao()
        val itemDao = database.shoppingListItemDao()
        val lists = sentLists.filter { it.syncVersion == 0L && it.id !in ackedListIds }
        if (lists.isNotEmpty()) {
            val current = listDao.findByIds(lists.map { it.id }).associateBy { it.id }
            lists.filter { current[it.id] == it }.forEach {
                itemDao.deleteByListId(it.id)
                listDao.deleteById(it.id)
            }
        }
        val items = sentItems.filter { it.syncVersion == 0L && it.id !in ackedItemIds }
        if (items.isNotEmpty()) {
            val current = itemDao.findByIds(items.map { it.id }).associateBy { it.id }
            items.filter { current[it.id] == it }.forEach { itemDao.deleteById(it.id) }
        }
    }

    /**
     * El servidor confirmó el borrado de la lista y borró en cascada sus productos: ninguno queda
     * pendiente. Los que nunca subieron se eliminan; el resto queda borrado con su versión base,
     * y el siguiente pull trae la versión definitiva.
     */
    private suspend fun settleItemsOfDeletedList(listId: String) {
        val itemDao = database.shoppingListItemDao()
        val items = itemDao.findByList(listId)
        items.filter { it.syncVersion == 0L }.forEach { itemDao.deleteById(it.id) }
        val settled = items.filter { it.syncVersion != 0L && (!it.deleted || it.syncVersion < 0) }
            .map { it.copy(deleted = true, syncVersion = kotlin.math.abs(it.syncVersion)) }
        if (settled.isNotEmpty()) itemDao.upsertAll(settled)
    }

    private companion object {
        const val PULL_PAGE_SIZE = 200

        /** Corta el bucle ante un servidor que nunca deja de responder hasMore. */
        const val MAX_PULL_PAGES = 50

        /** La descarga completa tras actualizar no se reanuda: el tope solo evita un bucle sin fin. */
        const val MAX_FULL_PULL_PAGES = 1000

        /** Rondas de pull que encadena «Actualizar» antes de dejar el resto al worker. */
        const val MAX_SYNC_ROUNDS = 3
    }
}

/**
 * Listas de la compra escritas a mano. Toda escritura va primero a Room, con un id generado aquí,
 * y la sube SyncRepository: así funciona sin red y un corte tras guardar en el servidor no
 * duplica nada (el reintento lleva el mismo id). Cada escritura relee la fila actual dentro de una
 * transacción: la copia de la pantalla puede ser vieja si la sincronización la subió entretanto.
 */
class ShoppingListRepository(
    private val database: RecetasDatabase,
    private val sessionStore: SessionStore,
    private val transactor: Transactor,
    private val api: RecetasApi
) {
    val shoppingLists: Flow<List<ShoppingListEntity>> =
        sessionStore.familyScopedListFlow { familyId -> database.shoppingListDao().observeShoppingLists(familyId) }

    fun itemsFor(listId: String): Flow<List<ShoppingListItemEntity>> =
        sessionStore.familyScopedListFlow { familyId -> database.shoppingListItemDao().observeItems(listId, familyId) }

    /** Productos de listas no borradas de la familia activa, para las sugerencias. */
    val history: Flow<List<ShoppingListItemEntity>> =
        sessionStore.familyScopedListFlow { familyId -> database.shoppingListItemDao().observeHistory(familyId) }

    private val listDao get() = database.shoppingListDao()
    private val itemDao get() = database.shoppingListItemDao()

    /** Devuelve el id de la lista creada, o null si el nombre no es válido o no hay familia. */
    suspend fun createList(name: String): String? {
        val owner = sessionStore.formOwner() ?: return null
        val cleanName = validShoppingName(name) ?: return null
        val now = Instant.now().toString()
        val id = UUID.randomUUID().toString()
        return transactor.run {
            if (sessionStore.formOwner() != owner) return@run null
            listDao.upsertAll(listOf(ShoppingListEntity(id, owner.familyId, cleanName, null, null, null, false, now, now, 0L, false)))
            id
        }
    }

    /** La lista que ya se hizo con el menú de esa semana, si está en el teléfono. */
    suspend fun listOfWeek(familyId: String, monday: LocalDate): ShoppingListEntity? =
        listDao.observeShoppingLists(familyId).first()
            .firstOrNull { it.plannedFrom == monday.toString() && it.plannedTo == monday.plusDays(6).toString() }

    /** La hace el servidor con las recetas del menú de esa semana. Llega al teléfono al sincronizar. */
    suspend fun generateFromMenu(familyId: String, monday: LocalDate, name: String): String =
        api.generateShoppingList(
            familyId, GenerateShoppingListRequestDto(name, monday.toString(), monday.plusDays(6).toString())
        ).id

    suspend fun renameList(list: ShoppingListEntity, name: String): Boolean {
        val familyId = sessionStore.familyId ?: return false
        val cleanName = validShoppingName(name) ?: return false
        return transactor.run {
            val current = liveList(list.id, familyId) ?: return@run false
            val newName = edited(list.name, cleanName, current.name)
            if (newName != current.name) {
                listDao.upsertAll(listOf(current.copy(
                    name = newName, updatedAt = Instant.now().toString(), syncVersion = dirtyVersion(current.syncVersion)
                )))
            }
            true
        }
    }

    /**
     * La lista queda como borrado pendiente y sus productos esperan a que el servidor lo confirme:
     * si lo rechaza, la lista vuelve entera. También la que nunca se confirmó: pudo llegar al
     * servidor con la respuesta perdida; si el servidor no la tenía, se borra del todo tras subir.
     * Las colas no suben productos de listas borradas.
     */
    suspend fun deleteList(list: ShoppingListEntity): Boolean {
        val familyId = sessionStore.familyId ?: return false
        return transactor.run {
            val current = liveList(list.id, familyId) ?: return@run false
            listDao.upsertAll(listOf(current.copy(
                deleted = true, updatedAt = Instant.now().toString(), syncVersion = dirtyVersion(current.syncVersion)
            )))
            true
        }
    }

    suspend fun addItem(listId: String, name: String, quantity: Double?, unit: String?, note: String?): Boolean {
        val familyId = sessionStore.familyId ?: return false
        val cleanName = validShoppingName(name) ?: return false
        if (!validItemFields(unit, note, quantity)) return false
        return transactor.run {
            liveList(listId, familyId) ?: return@run false
            val now = Instant.now().toString()
            val position = (itemDao.maxPosition(listId) ?: 0) + 1
            itemDao.upsertAll(listOf(ShoppingListItemEntity(
                UUID.randomUUID().toString(), listId, position, cleanName, quantity,
                cleaned(unit), false, cleaned(note), now, now, 0L, false
            )))
            true
        }
    }

    /**
     * «Deshacer» tras quitar un producto: lo devuelve con sus datos, su marca y su posición, pero con
     * un id nuevo, para no chocar con el borrado si ya se subió.
     */
    suspend fun restoreItem(item: ShoppingListItemEntity): Boolean {
        val familyId = sessionStore.familyId ?: return false
        val cleanName = validShoppingName(item.name) ?: return false
        if (!validItemFields(item.unit, item.note, item.quantity)) return false
        return transactor.run {
            liveList(item.shoppingListId, familyId) ?: return@run false
            val now = Instant.now().toString()
            itemDao.upsertAll(listOf(ShoppingListItemEntity(
                UUID.randomUUID().toString(), item.shoppingListId, item.position, cleanName, item.quantity,
                item.unit, item.checked, item.note, now, now, 0L, false
            )))
            true
        }
    }

    suspend fun updateItem(
        item: ShoppingListItemEntity, name: String, quantity: Double?, unit: String?, note: String?
    ): Boolean {
        val familyId = sessionStore.familyId ?: return false
        val cleanName = validShoppingName(name) ?: return false
        if (!validItemFields(unit, note, quantity)) return false
        return transactor.run {
            val current = liveItem(item.id, familyId) ?: return@run false
            val changed = current.copy(
                name = edited(item.name, cleanName, current.name), quantity = edited(item.quantity, quantity, current.quantity),
                unit = edited(item.unit, cleaned(unit), current.unit), note = edited(item.note, cleaned(note), current.note)
            )
            if (changed != current) {
                itemDao.upsertAll(listOf(changed.copy(updatedAt = Instant.now().toString(), syncVersion = dirtyVersion(current.syncVersion))))
            }
            true
        }
    }

    suspend fun checkItem(item: ShoppingListItemEntity, checked: Boolean): Boolean {
        val familyId = sessionStore.familyId ?: return false
        return transactor.run {
            val current = liveItem(item.id, familyId) ?: return@run false
            itemDao.upsertAll(listOf(current.copy(
                checked = checked, updatedAt = Instant.now().toString(), syncVersion = dirtyVersion(current.syncVersion)
            )))
            true
        }
    }

    suspend fun deleteItem(item: ShoppingListItemEntity): Boolean {
        val familyId = sessionStore.familyId ?: return false
        return transactor.run {
            // También sin confirmar: pudo llegar al servidor con la respuesta perdida (ver deleteList)
            val current = liveItem(item.id, familyId) ?: return@run false
            itemDao.upsertAll(listOf(current.copy(
                deleted = true, updatedAt = Instant.now().toString(), syncVersion = dirtyVersion(current.syncVersion)
            )))
            true
        }
    }

    private suspend fun liveList(listId: String, familyId: String): ShoppingListEntity? =
        listDao.findByIds(listOf(listId)).firstOrNull { it.familyId == familyId && !it.deleted }

    /** belongsToFamily exige que su lista sea de la familia y no esté borrada. */
    private suspend fun liveItem(itemId: String, familyId: String): ShoppingListItemEntity? {
        if (!itemDao.belongsToFamily(itemId, familyId)) return null
        return itemDao.findByIds(listOf(itemId)).firstOrNull { !it.deleted }
    }
}

class FavoriteRepository(
    private val database: RecetasDatabase,
    private val sessionStore: SessionStore,
    private val transactor: Transactor
) {
    fun isFavorite(recipeId: String): Flow<Boolean> =
        sessionStore.familyScopedListFlow { familyId -> database.favoriteRecipeDao().observeFavorites(familyId) }
            .map { list -> list.any { it.recipeId == recipeId } }

    /**
     * Marca o quita en Room, y lo sube SyncRepository. Todo en una transacción: si la sincronización cambiara entre leer
     * y escribir el identificador del favorito por el del servidor, quitarlo no alcanzaría al nuevo.
     */
    suspend fun toggle(recipeId: String) {
        val familyId = sessionStore.familyId ?: return
        val favoriteDao = database.favoriteRecipeDao()
        transactor.run {
            val now = Instant.now().toString()
            val marked = favoriteDao.findAllByRecipeId(recipeId, familyId)
            if (marked.isNotEmpty()) {
                favoriteDao.upsertAll(marked.map { it.copy(deleted = true, updatedAt = now, syncVersion = dirtyVersion(it.syncVersion)) })
            } else if (database.recipeDao().findByIdForFamily(recipeId, familyId) != null) {
                // Siempre un favorito nuevo, que el servidor une al que ya tenga de esa receta. Uno quitado antes no
                // sirve: su versión aquí puede ser vieja o estar subiéndose su borrado.
                favoriteDao.upsertAll(listOf(
                    FavoriteRecipeEntity(UUID.randomUUID().toString(), familyId, recipeId, null, now, now, 0L, false)
                ))
            }
        }
    }
}

class FamilyNoteRepository(
    private val database: RecetasDatabase,
    private val sessionStore: SessionStore,
    private val transactor: Transactor
) {
    val notes: Flow<List<FamilyNoteEntity>> =
        sessionStore.familyScopedListFlow { familyId -> database.familyNoteDao().observeNotes(familyId) }

    /** Ver StockRepository.create. */
    suspend fun create(title: String, body: String, pinned: Boolean, owner: FormOwner?): String? {
        if (owner == null) return NOT_SAVED
        if (!isValid(title, body)) return INVALID_NOTE
        val now = Instant.now().toString()
        return transactor.run {
            if (sessionStore.formOwner() != owner) return@run OTHER_FAMILY
            database.familyNoteDao().upsertAll(listOf(
                FamilyNoteEntity(UUID.randomUUID().toString(), owner.familyId, null, null,
                    title.trim(), body.trim(), pinned, now, now, 0L, false)
            ))
            null
        }
    }

    /** Ver StockRepository.update. */
    suspend fun update(note: FamilyNoteEntity, title: String, body: String, pinned: Boolean): String? {
        val familyId = sessionStore.familyId ?: return NOT_SAVED
        if (note.familyId != familyId) return NOT_SAVED
        if (!isValid(title, body)) return INVALID_NOTE
        return transactor.run {
            val current = liveNote(note.id, familyId) ?: return@run DELETED_MEANWHILE
            val changed = current.copy(
                title = edited(note.title, title.trim(), current.title),
                body = edited(note.body, body.trim(), current.body),
                pinned = edited(note.pinned, pinned, current.pinned)
            )
            if (changed != current) {
                database.familyNoteDao().upsertAll(listOf(changed.copy(
                    updatedAt = Instant.now().toString(), syncVersion = dirtyVersion(current.syncVersion)
                )))
            }
            null
        }
    }

    /** Límites del servidor. */
    private fun isValid(title: String, body: String): Boolean =
        validShoppingName(title) != null && body.trim().length in 1..4000

    private suspend fun liveNote(id: String, familyId: String): FamilyNoteEntity? =
        database.familyNoteDao().findByIds(listOf(id)).firstOrNull { it.familyId == familyId && !it.deleted }

    /** Queda como borrado pendiente, también la que nunca se confirmó: ver RecipeRepository.delete. */
    suspend fun delete(note: FamilyNoteEntity) {
        val familyId = sessionStore.familyId ?: return
        if (note.familyId != familyId) return
        transactor.run {
            val current = liveNote(note.id, familyId) ?: return@run
            database.familyNoteDao().upsertAll(listOf(current.copy(
                deleted = true, updatedAt = Instant.now().toString(), syncVersion = dirtyVersion(current.syncVersion)
            )))
        }
    }
}

class MenuItemRepository(
    private val api: RecetasApi,
    private val database: RecetasDatabase,
    private val sessionStore: SessionStore,
    private val transactor: Transactor
) {
    suspend fun assign(recipeId: String, plannedDate: String, mealType: String) {
        val owner = sessionStore.cacheOwner() ?: return
        val familyId = sessionStore.familyId ?: return
        if (database.recipeDao().findByIdForFamily(recipeId, familyId) == null) return
        val dto = api.assignMenuItem(familyId, AssignMenuItemRequestDto(recipeId, plannedDate, mealType))
        transactor.runFor(owner, sessionStore) { database.menuItemDao().upsertAll(listOf(dto.toEntity())) }
    }

    suspend fun remove(item: MenuItemEntity) {
        val owner = sessionStore.cacheOwner() ?: return
        val familyId = sessionStore.familyId ?: return
        if (item.familyId != familyId) return
        api.removeMenuItem(familyId, item.id)
        transactor.runFor(owner, sessionStore) { database.menuItemDao().upsertAll(listOf(item.copy(deleted = true))) }
    }
}

class RecipeRatingRepository(
    private val api: RecetasApi,
    private val sessionStore: SessionStore
) {
    suspend fun loadRatings(recipeId: String): List<RecipeRatingDto> {
        val familyId = sessionStore.familyId ?: return emptyList()
        return api.ratings(familyId, recipeId)
    }

    suspend fun create(recipeId: String, stars: Int, comment: String?): RecipeRatingDto {
        val familyId = sessionStore.familyId ?: error("Not logged in")
        return api.createRating(familyId, recipeId, CreateRatingRequestDto(stars, comment))
    }

    suspend fun update(recipeId: String, ratingId: String, stars: Int, comment: String?): RecipeRatingDto {
        val familyId = sessionStore.familyId ?: error("Not logged in")
        return api.updateRating(familyId, recipeId, ratingId, UpdateRatingRequestDto(stars, comment))
    }

    suspend fun delete(recipeId: String, ratingId: String) {
        val familyId = sessionStore.familyId ?: return
        api.deleteRating(familyId, recipeId, ratingId)
    }
}

class RecipePhotoRepository(
    private val api: RecetasApi,
    private val database: RecetasDatabase,
    private val sessionStore: SessionStore,
    private val transactor: Transactor
) {
    fun photosFor(recipeId: String): Flow<List<RecipePhotoEntity>> =
        sessionStore.familyScopedListFlow { familyId -> database.recipePhotoDao().observePhotos(recipeId, familyId) }

    suspend fun loadPhotos(recipeId: String) {
        val owner = sessionStore.cacheOwner() ?: return
        val familyId = sessionStore.familyId ?: return
        if (database.recipeDao().findByIdForFamily(recipeId, familyId) == null) return
        val dtos = api.photos(familyId, recipeId)
        transactor.runFor(owner, sessionStore) { database.recipePhotoDao().upsertAll(dtos.filter { !it.deleted }.map { it.toEntity() }) }
    }

    suspend fun upload(recipeId: String, bytes: ByteArray, contentType: String, caption: String?) {
        val owner = sessionStore.cacheOwner() ?: return
        val familyId = sessionStore.familyId ?: return
        if (database.recipeDao().findByIdForFamily(recipeId, familyId) == null) return
        val requestFile = bytes.toRequestBody(contentType.toMediaType())
        val filePart = MultipartBody.Part.createFormData("file", "photo.jpg", requestFile)
        val captionPart = caption?.toRequestBody("text/plain".toMediaType())
        val dto = api.uploadPhoto(familyId, recipeId, filePart, captionPart)
        transactor.runFor(owner, sessionStore) { database.recipePhotoDao().upsertAll(listOf(dto.toEntity())) }
    }

    suspend fun delete(photo: RecipePhotoEntity) {
        val owner = sessionStore.cacheOwner() ?: return
        val familyId = sessionStore.familyId ?: return
        if (database.recipeDao().findByIdForFamily(photo.recipeId, familyId) == null) return
        api.deletePhoto(familyId, photo.recipeId, photo.id)
        transactor.runFor(owner, sessionStore) { database.recipePhotoDao().upsertAll(listOf(photo.copy(deleted = true))) }
    }
}

// ── Entity mappers ─────────────────────────────────────────────────────────────

private fun RecipeDto.toEntity() = RecipeEntity(
    id = id, familyId = familyId, title = title, description = description,
    servings = servings, prepMinutes = prepMinutes, cookMinutes = cookMinutes,
    difficulty = difficulty, createdAt = createdAt, updatedAt = updatedAt,
    syncVersion = syncVersion, deleted = deleted,
    createdByUserId = createdByUserId, createdByDisplayName = createdByDisplayName
)

private fun RecipeIngredientDto.toEntity() = RecipeIngredientEntity(
    id = id, recipeId = recipeId, position = position, name = name,
    quantity = quantity, unit = unit, note = note, createdAt = createdAt,
    updatedAt = updatedAt, syncVersion = syncVersion, deleted = deleted
)

private fun RecipeStepDto.toEntity() = RecipeStepEntity(
    id = id, recipeId = recipeId, position = position, instruction = instruction,
    timerMinutes = timerMinutes, createdAt = createdAt, updatedAt = updatedAt,
    syncVersion = syncVersion, deleted = deleted
)

private fun StockItemDto.toEntity() = StockItemEntity(
    id = id, familyId = familyId, name = name, quantity = quantity, unit = unit,
    lowStockThreshold = lowStockThreshold, expiresAt = expiresAt, note = note,
    createdAt = createdAt, updatedAt = updatedAt, syncVersion = syncVersion, deleted = deleted
)

private fun MenuItemDto.toEntity() = MenuItemEntity(
    id = id, familyId = familyId, recipeId = recipeId, recipeTitle = recipeTitle,
    plannedDate = plannedDate, mealType = mealType, note = note,
    createdAt = createdAt, updatedAt = updatedAt, syncVersion = syncVersion, deleted = deleted
)

private fun ShoppingListDto.toEntity() = ShoppingListEntity(
    id = id, familyId = familyId, name = name, plannedFrom = plannedFrom,
    plannedTo = plannedTo, note = note, completed = completed,
    createdAt = createdAt, updatedAt = updatedAt, syncVersion = syncVersion, deleted = deleted
)

private fun ShoppingListItemDto.toEntity() = ShoppingListItemEntity(
    id = id, shoppingListId = shoppingListId, position = position, name = name,
    quantity = quantity, unit = unit, checked = checked, note = note,
    createdAt = createdAt, updatedAt = updatedAt, syncVersion = syncVersion, deleted = deleted
)

private fun FavoriteRecipeDto.toEntity() = FavoriteRecipeEntity(
    id = id, familyId = familyId, recipeId = recipeId, recipeTitle = recipeTitle,
    createdAt = createdAt, updatedAt = updatedAt, syncVersion = syncVersion, deleted = deleted
)

private fun FamilyNoteDto.toEntity() = FamilyNoteEntity(
    id = id, familyId = familyId, recipeId = recipeId, recipeTitle = recipeTitle,
    title = title, body = body, pinned = pinned,
    createdAt = createdAt, updatedAt = updatedAt, syncVersion = syncVersion, deleted = deleted
)

private fun RecipePhotoDto.toEntity() = RecipePhotoEntity(
    id = id, recipeId = recipeId, position = position, url = url,
    thumbnailUrl = thumbnailUrl, caption = caption, contentType = contentType,
    sizeBytes = sizeBytes, createdAt = createdAt, updatedAt = updatedAt,
    syncVersion = syncVersion, deleted = deleted
)
