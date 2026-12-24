package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.work.Configuration
import androidx.work.WorkManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.gipsybuho.recetasfamiliares.core.AppContainer
import org.gipsybuho.recetasfamiliares.core.SessionStore
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.FamilyMemberDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PlatformReleaseDto
import org.gipsybuho.recetasfamiliares.data.remote.dto.PrivateConversationDto
import org.gipsybuho.recetasfamiliares.data.repository.FamilyMemberRepository
import org.gipsybuho.recetasfamiliares.data.repository.UnsentChangesException
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Lo que se tenía abierto sobre una familia se cierra si la activa pasa a ser otra. */
@RunWith(RobolectricTestRunner::class)
class FamilyChangeScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val ana = FamilyMemberDto("ana", "Ana", "ana@example.test", null, "MEMBER")
    private val api = mockk<RecetasApi>(relaxed = true) {
        coEvery { families() } returns listOf(FamilyDto("fam-a", "Los de A", role = "OWNER"), FamilyDto("fam-b", "Los de B", role = "OWNER"))
        coEvery { familyMembers(any()) } returns listOf(ana)
    }
    private val activeFamily = MutableStateFlow<String?>("fam-a")
    private val session = mockk<SessionStore>(relaxed = true) {
        every { familyId } answers { activeFamily.value }
        every { familyIdFlow } returns activeFamily
        every { familyRole } returns "OWNER"
        every { familyRoleFlow } returns MutableStateFlow("OWNER")
        every { userId } returns "yo"
        every { displayName } returns "Yo"
        every { email } returns "yo@example.test"
        every { avatarUrl } returns null
        every { setActiveFamily(any(), any()) } answers { activeFamily.value = firstArg() }
    }
    private val container = mockk<AppContainer>(relaxed = true) {
        every { sessionStore } returns session
        every { recipeRepository.recipes } returns emptyFlow()
        every { stockRepository.stockItems } returns emptyFlow()
        every { authRepository.isLoggedIn } returns true
        every { onboardingPreference.onboardingDone } returns true
        every { serverUrlStore.baseUrl } returns "https://recetas.test/"
        every { familyMemberRepository } returns FamilyMemberRepository(api, session)
        coEvery { privateChatRepository.listConversations("fam-b") } returns listOf(PrivateConversationDto("c-1", "ana", "Ana", null, null, null))
    }

    @Test
    fun alCambiarLaFamiliaSeCierraLoAbiertoSobreUnaPersona() {
        val viewModel = RecetasViewModel(container)
        compose.setContent { ProfileScreen(viewModel) }

        for ((option, title) in listOf("Editar" to "Editar miembro", "Hacer administrador" to "Cambiar rol", "Expulsar" to "Expulsar miembro")) {
            activeFamily.value = "fam-a"
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Gestionar Ana").performScrollTo().performClick()
            compose.onNodeWithText(option).performClick()
            compose.onNodeWithText(title).assertExists()

            activeFamily.value = "fam-b"
            compose.waitForIdle()

            compose.onAllNodesWithText(title).assertCountEquals(0)
        }
    }

    @Test
    fun alCambiarLaFamiliaSeCierraLaInvitacion() {
        val viewModel = RecetasViewModel(container)
        compose.setContent { ProfileScreen(viewModel) }
        compose.onNodeWithText("Invitar miembro a la familia").performScrollTo().performClick()
        compose.onNodeWithText("Email del miembro").assertExists()

        activeFamily.value = "fam-b"
        compose.waitForIdle()

        compose.onNodeWithText("Email del miembro").assertDoesNotExist()
    }

    @Test
    fun expulsarVaALaFamiliaQueSeVe() {
        val viewModel = RecetasViewModel(container)
        compose.setContent { ProfileScreen(viewModel) }
        compose.onNodeWithContentDescription("Gestionar Ana").performScrollTo().performClick()
        compose.onNodeWithText("Expulsar").performClick()
        compose.onNodeWithText("Expulsar").performClick()
        compose.waitForIdle()

        coVerify(exactly = 1) { api.removeMember("fam-a", "ana") }
    }

    @Test
    fun alCambiarLaFamiliaSeCierranLosChats() {
        // RecetasApp programa la sincronización al entrar
        if (!WorkManager.isInitialized()) WorkManager.initialize(compose.activity, Configuration.Builder().build())
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithText("Chat familiar").performClick()
        compose.onNodeWithContentDescription("Cerrar chat").assertExists()

        activeFamily.value = "fam-b"
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Cerrar chat").assertDoesNotExist()
        compose.onNodeWithText("Chat familiar").assertExists()

        compose.onNodeWithText("Chat privado").performClick()
        compose.onNodeWithText("Ana").performClick()
        compose.onNodeWithContentDescription("Cerrar conversación").assertExists()
        activeFamily.value = "fam-a"
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Cerrar conversación").assertDoesNotExist()
        compose.onNodeWithText("Chat familiar").assertExists()
    }

    @Test
    fun siLaFamiliaCambiaSolaConElChatAbiertoSeExplicaAlVolver() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(compose.activity, Configuration.Builder().build())
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        compose.onNodeWithText("Chat familiar").performClick()
        compose.onNodeWithContentDescription("Cerrar chat").assertExists()
        coEvery { api.families() } returns listOf(FamilyDto("fam-b", "Los de B", role = "MEMBER"))

        viewModel.loadFamilyInfo()
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Cerrar chat").assertDoesNotExist()
        compose.onNodeWithText("Ya no estás en la familia que veías. Ahora ves Los de B").assertExists()
    }

    /** Entrar con otra cuenta vacía lo guardado: si hay algo sin subir, lo decide quien entra. */
    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun entrarConOtraCuentaPreguntaSiSePierdenCambiosSinSubir() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(compose.activity, Configuration.Builder().build())
        every { container.authRepository.isLoggedIn } returns false
        val asked = mutableListOf<Boolean>()
        coEvery { container.authRepository.login(any(), any(), any(), capture(asked)) } answers { if (!asked.last()) throw UnsentChangesException() }
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }

        compose.onNodeWithText("Entrar").performClick()
        compose.onNodeWithText("Hay cambios sin subir").assertExists()
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithText("Hay cambios sin subir").assertDoesNotExist()
        assertEquals(listOf(false), asked)

        compose.onNodeWithText("Entrar").performClick()
        compose.onNodeWithText("Entrar y perderlos").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Hay cambios sin subir").assertDoesNotExist()
        assertEquals(listOf(false, false, true), asked)
    }

    /** Antes volvía a salir cada vez que se cerraba un chat, hasta verlo diez segundos seguidos. */
    @Test
    fun elCambioDeFamiliaYaLeidoNoSeRepiteAlSalirDeUnChat() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(compose.activity, Configuration.Builder().build())
        coEvery { container.syncRepository.syncUntilComplete() } returns true
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Familia").performClick()
        coEvery { api.families() } returns listOf(FamilyDto("fam-b", "Los de B", role = "MEMBER"))
        val notice = "Ya no estás en la familia que veías. Ahora ves Los de B"
        fun pass(millis: Int) = repeat(millis / 250) { compose.mainClock.advanceTimeBy(250); compose.waitForIdle() }
        fun visitChat() {
            compose.onNodeWithText("Chat familiar").performClick()
            pass(500)
            compose.onNodeWithContentDescription("Cerrar chat").performClick()
            pass(1_000)
        }

        compose.mainClock.autoAdvance = false
        viewModel.loadFamilyInfo()
        pass(500)
        compose.onNodeWithText(notice).assertExists()
        visitChat()
        compose.onNodeWithText(notice).assertExists() // no ha dado tiempo a leerlo

        pass(4_000)
        visitChat()
        compose.onNodeWithText(notice).assertDoesNotExist()
    }

    @Test
    fun laListaDeChatsDiceSiNoSeHaPodidoCargar() {
        coEvery { container.privateChatRepository.listConversations("fam-a") } throws java.io.IOException()
        val viewModel = RecetasViewModel(container)
        compose.setContent { ConversationsScreen(viewModel) { } }
        compose.onNodeWithText("¿Con quién hablamos?").assertDoesNotExist()
        val answer = CompletableDeferred<List<PrivateConversationDto>>()
        coEvery { container.privateChatRepository.listConversations("fam-a") } coAnswers { answer.await() }

        compose.mainClock.autoAdvance = false // la rueda de carga no para de girar
        compose.onNodeWithText("Reintentar").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("¿Con quién hablamos?").assertDoesNotExist() // aún no se sabe
        answer.complete(emptyList())
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        compose.onNodeWithText("¿Con quién hablamos?").assertExists()
    }

    /** El de versión nueva no se quita solo: si no cede el sitio, no se sabe por qué ha cambiado la familia. */
    @Test
    fun elCambioDeFamiliaSeExplicaAunqueHayaAvisoDeVersionNueva() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(compose.activity, Configuration.Builder().build())
        val update = "Hay una versión nueva: 9.9.9"
        coEvery { container.updateRepository.latestAndroidRelease() } returns PlatformReleaseDto("9.9.9", "https://recetas.test/app")
        coEvery { container.syncRepository.syncUntilComplete() } returns true // sin su aviso de por medio
        val viewModel = RecetasViewModel(container)
        compose.setContent { RecetasApp(viewModel) }
        viewModel.checkForUpdate("1.0.0") // la de depuración acaba en -debug y no se compara
        compose.onNodeWithText(update).assertExists()
        coEvery { api.families() } returns listOf(FamilyDto("fam-b", "Los de B", role = "MEMBER"))

        compose.mainClock.autoAdvance = false
        viewModel.loadFamilyInfo()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Ya no estás en la familia que veías. Ahora ves Los de B").assertExists()

        compose.mainClock.advanceTimeBy(15_000)
        compose.onNodeWithText(update).assertExists()
    }

    /** Android puede cerrar la aplicación mientras se elige la foto: al volver hay que seguir en Perfil, que es quien la recibe. */
    @Test
    fun alVolverSeSigueEnLaMismaPestana() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(compose.activity, Configuration.Builder().build())
        val viewModel = RecetasViewModel(container)
        val restoration = StateRestorationTester(compose)
        restoration.setContent { RecetasApp(viewModel) }
        compose.onNodeWithText("Perfil").performClick()
        compose.onNodeWithText("Invitar miembro a la familia").assertExists()

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Invitar miembro a la familia").assertExists()
    }
}
