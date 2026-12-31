package org.gipsybuho.recetasfamiliares.data.repository

import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.AuthFamilyDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.AuthResponseDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.AuthUserDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * Privacidad en dispositivos compartidos: si inicia sesion un usuario
 * distinto al ultimo conocido, la cache local (Room) debe vaciarse antes
 * de cargar la sesion nueva.
 */
class AuthRepositoryUserChangeTest {

    private val api = mockk<RecetasApi>()
    private val sessionStore = mockk<SessionStore>(relaxed = true)
    private var wipes = 0

    private val repository = AuthRepository(api, sessionStore) { wipes++ }

    private fun stubLogin(userId: String) {
        every { sessionStore.cacheServer } returns SERVER
        every { sessionStore.open(any(), any(), any(), any(), any(), any()) } returns "sesión"
        every { sessionStore.session } returns "sesión"
        coEvery { api.login(any()) } returns AuthResponseDto(
            accessToken = "access",
            refreshToken = "refresh",
            user = AuthUserDto(id = userId, email = "u@example.com", displayName = "U"),
            family = AuthFamilyDto(id = "fam-1", name = "Familia")
        )
        coEvery { api.families() } returns emptyList()
    }

    @Test
    fun `login de usuario distinto vacia la cache local`() = runTest {
        every { sessionStore.lastKnownUserId } returns "user-anterior"
        stubLogin("user-nuevo")

        repository.login("u@example.com", "password", SERVER)

        assertEquals(1, wipes)
    }

    @Test
    fun `login del mismo usuario conserva la cache local`() = runTest {
        every { sessionStore.lastKnownUserId } returns "user-igual"
        stubLogin("user-igual")

        repository.login("u@example.com", "password", SERVER)

        assertEquals(0, wipes)
    }

    @Test
    fun `primer login sin usuario previo no vacia nada`() = runTest {
        every { sessionStore.lastKnownUserId } returns null
        stubLogin("user-nuevo")

        repository.login("u@example.com", "password", SERVER)

        assertEquals(0, wipes)
    }

    @Test
    fun `el wipe corre antes de escribir la sesion nueva`() = runTest {
        val events = mutableListOf<String>()
        every { sessionStore.lastKnownUserId } returns "user-anterior"
        every { sessionStore.invalidateCache() } answers { events += "invalidate" }
        stubLogin("user-nuevo")
        every { sessionStore.open(any(), any(), any(), any(), any(), any()) } answers { events += "session"; "sesión" }
        val repo = AuthRepository(api, sessionStore) { events += "wipe" }

        repo.login("u@example.com", "password", SERVER)

        assertEquals(listOf("invalidate", "wipe", "session"), events)
    }

    @Test
    fun `si el wipe falla el login falla sin escribir la sesion`() = runTest {
        every { sessionStore.lastKnownUserId } returns "user-anterior"
        stubLogin("user-nuevo")
        val repo = AuthRepository(api, sessionStore) { error("wipe fallido") }

        val result = runCatching { repo.login("u@example.com", "password", SERVER) }

        assertTrue(result.isFailure)
        verify(exactly = 0) { sessionStore.open(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `pendingWipe fuerza el vaciado aunque el usuario coincida`() = runTest {
        every { sessionStore.lastKnownUserId } returns "user-igual"
        every { sessionStore.pendingWipe } returns true
        stubLogin("user-igual")

        repository.login("u@example.com", "password", SERVER)

        assertEquals(1, wipes)
        verify { sessionStore.pendingWipe = false }
    }

    /** Elegir otro servidor cierra la sesión también mientras se está entrando. */
    @Test
    fun `si la sesion termina mientras se pregunta por la familia no se ha entrado`() = runTest {
        for (families in listOf<() -> List<FamilyDto>>({ emptyList() }, { throw IOException("sin red") })) {
            stubLogin("user-nuevo")
            coEvery { api.families() } answers { every { sessionStore.session } returns null; families() }

            val result = runCatching { repository.login("u@example.com", "password", SERVER) }

            assertTrue(result.isFailure)
            verify(exactly = 0) { sessionStore.setActiveFamily(any(), any()) }
        }
    }

    @Test
    fun `si se anula el acceso no quedan sus tokens`() = runTest {
        stubLogin("user-nuevo")
        coEvery { api.families() } throws CancellationException("otro toque en Entrar")

        assertTrue(runCatching { repository.login("u@example.com", "password", SERVER) }.exceptionOrNull() is CancellationException)

        verify { sessionStore.clear("sesión") }
        verify(exactly = 0) { sessionStore.setActiveFamily(any(), any()) }
    }

    private companion object {
        const val SERVER = "https://casa.example.test/"
    }
}
