package org.gipsybuho.recetasfamiliares.data.remote

import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.gipsybuho.recetasfamiliares.core.SessionStore

/** Con qué sesión se preparó una petición ([SessionStore.session]), o null si no había. */
internal class RequestSession(val session: Any?)

private val sessionOfThisWork = ThreadLocal<RequestSession?>()

/** Todo lo que [block] pida va con la sesión abierta al empezar: si termina a medias, lo que falte no sale con la de otra persona. */
internal suspend fun <T> SessionStore.asOneSession(block: suspend () -> T): T =
    withContext(sessionOfThisWork.asContextElement(sessionOfThisWork.get() ?: RequestSession(session))) { block() }

/** Apunta la sesión al preparar la petición: hasta que sale puede esperar turno, y entretanto entrar otra persona. */
internal class SessionCallFactory(private val client: OkHttpClient, private val sessionStore: SessionStore) : Call.Factory {
    override fun newCall(request: Request): Call = client.newCall(
        request.newBuilder().tag(RequestSession::class.java, sessionOfThisWork.get() ?: RequestSession(sessionStore.session)).build()
    )
}
