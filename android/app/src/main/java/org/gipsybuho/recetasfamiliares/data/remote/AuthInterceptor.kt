package org.gipsybuho.recetasfamiliares.data.remote

import org.gipsybuho.recetasfamiliares.core.SessionStore
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class AuthInterceptor(
    private val sessionStore: SessionStore,
    private val baseUrlProvider: () -> String
) : Interceptor {

    // El token solo se envia al origen del API: este cliente tambien lo usa Coil
    // para imagenes y no debe filtrar el Bearer a otros hosts.
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!isApiOrigin(request.url)) return chain.proceed(request)
        // Las imágenes y el chat no pasan por SessionCallFactory: van con la sesión de ahora
        val prepared = request.tag(RequestSession::class.java) ?: RequestSession(sessionStore.session)
        if (prepared.session == null) return chain.proceed(request)
        val token = sessionStore.tokensOf(prepared.session)?.first ?: throw IOException("La sesión ya ha terminado")
        return chain.proceed(
            request.newBuilder().tag(RequestSession::class.java, prepared).header("Authorization", "Bearer $token").build()
        )
    }

    private fun isApiOrigin(url: okhttp3.HttpUrl): Boolean {
        val api = baseUrlProvider().toHttpUrl()
        return url.scheme == api.scheme && url.host == api.host && url.port == api.port
    }
}
