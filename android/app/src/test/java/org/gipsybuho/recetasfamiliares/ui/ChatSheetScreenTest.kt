package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** La hoja que comparten el chat familiar y los privados. */
@RunWith(RobolectricTestRunner::class)
class ChatSheetScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var lines by mutableStateOf(emptyList<ChatLine>())
    private var connected by mutableStateOf(true)
    private var loading by mutableStateOf(false)
    private var more by mutableStateOf(false)
    private var answer: (() -> Unit)? = null
    private var saved: ((Boolean) -> Unit)? = null
    private val done = mutableListOf<String>()

    private fun show() = compose.setContent {
        ChatSheet(
            ChatWords("Chat", "Cerrar", null, "Escribe algo.", "Exportar", "Se vacía.", "Se borra."),
            lines, "ana", connected, loading, more, maxLength = 200, notices = emptyFlow(),
            ChatCalls(
                send = { text, onDone -> done += "send $text"; answer = onDone },
                sendPicture = { _, _, _ -> },
                edit = { id, text, onEnd -> done += "edit $id $text"; saved = onEnd; answer = { onEnd(true) } },
                delete = { done += "delete $it" },
                loadOlder = { done += "older" },
                clear = { done += "clear" },
                export = { },
                savePicture = { }
            ),
            onClose = { done += "close" }
        )
    }

    private fun line(id: String, author: String, body: String?, deleted: Boolean = false) =
        ChatLine(id, author, author.replaceFirstChar(Char::uppercase), body, emptyList(), "2026-12-24T08:0$id:00Z", deleted)

    @Test
    fun soloLoPropioYNoEliminadoSePuedeCambiar() {
        lines = listOf(line("1", "luis", "¿Quién trae el pan?"), line("2", "ana", "Yo"), line("3", "ana", null, deleted = true))
        show()
        compose.onAllNodesWithContentDescription("Opciones del mensaje").assertCountEquals(1)
        compose.onNodeWithContentDescription(": Mensaje eliminado", substring = true).assertExists()
    }

    /** El lector de pantalla dice el mensaje de una vez; la foto va aparte, porque se puede tocar. */
    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun elMensajeSeDiceUnaVezYSuFotoAparte() {
        lines = listOf(line("1", "luis", "Mira").copy(pictures = listOf(ChatPicture("https://recetas.test/1", null, 100, 100))))
        show()
        compose.onNodeWithContentDescription("Luis, ", substring = true).assert(hasContentDescription(": Mira, 1 imagen", substring = true))
        compose.onNodeWithText("Luis").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility))
        compose.onNodeWithText("Mira").assertDoesNotExist()
        compose.onNodeWithContentDescription("Imagen compartida por Luis: Mira. Toca para ampliar.").assertHasClickAction()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun elNombreSaleUnaVezPorTurnoYElPropioNunca() {
        lines = listOf(line("1", "luis", "Uno"), line("2", "luis", "Dos"), line("3", "ana", "Tres"), line("4", "luis", "Cuatro"))
        show()
        compose.onAllNodesWithText("Luis", useUnmergedTree = true).assertCountEquals(2)
        compose.onAllNodesWithText("Ana", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun loEscritoSeQuedaHastaQueSeEnvia() {
        show()
        compose.onNodeWithContentDescription("Mensaje no listo para enviar").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput(" Hola ")
        compose.onNodeWithContentDescription("Enviar mensaje").performClick()
        assertEquals(listOf("send Hola"), done)
        compose.onNodeWithText(" Hola ").assertExists()

        compose.runOnIdle { answer!!() }
        compose.onNodeWithText(" Hola ").assertDoesNotExist()
    }

    /** El mensaje llega con la pregunta puesta: ya no hay nada que perder. */
    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun siElMensajeLlegaMientrasSePreguntaLaPreguntaSeQuita() {
        show()
        compose.onNode(hasSetTextAction()).performTextInput("Hola")
        compose.onNodeWithContentDescription("Enviar mensaje").performClick()
        compose.onNodeWithContentDescription("Cerrar").performClick()
        compose.onNodeWithText("Lo que no se haya enviado se perderá.").assertExists()

        compose.runOnIdle { answer!!() }

        compose.onNodeWithText("Lo que no se haya enviado se perderá.").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("Otro") // y no vuelve sola al escribir
        compose.onNodeWithText("Lo que no se haya enviado se perderá.").assertDoesNotExist()
        assertEquals(listOf("send Hola"), done)
    }

    /** Lo escrito después de enviar no ha llegado: la pregunta sigue. */
    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun siHayOtroMensajeAMediasLaPreguntaSigue() {
        show()
        compose.onNode(hasSetTextAction()).performTextInput("Hola")
        compose.onNodeWithContentDescription("Enviar mensaje").performClick()
        compose.onNode(hasSetTextAction()).performTextInput(" a todos")
        compose.onNodeWithContentDescription("Cerrar").performClick()

        compose.runOnIdle { answer!!() }

        compose.onNodeWithText("Lo que no se haya enviado se perderá.").assertExists()
        compose.onNodeWithText("Salir del chat").performClick()
        assertEquals(listOf("send Hola", "close"), done)
    }

    @Test
    fun loQueSeEscribeMientrasSeEnviaNoSeBorra() {
        show()
        compose.onNode(hasSetTextAction()).performTextInput("Hola")
        compose.onNodeWithContentDescription("Enviar mensaje").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Otra cosa")
        compose.runOnIdle { answer!!() }
        compose.onNodeWithText("Otra cosa").assertExists()
    }

    @Test
    fun sinConexionNoSeEnvia() {
        connected = false
        show()
        compose.onNode(hasSetTextAction()).performTextInput("Hola")
        val off = compose.onAllNodesWithContentDescription("Sin conexión en tiempo real")
        off.assertCountEquals(2)
        off[0].assertIsNotEnabled()
        off[1].assertIsNotEnabled()
    }

    @Test
    fun editarSeCierraAlGuardarYSiElMensajeSeEliminaDesdeOtroSitio() {
        lines = listOf(line("1", "ana", "Hola"))
        show()
        fun openEdit() {
            compose.onNodeWithContentDescription("Opciones del mensaje").performClick()
            compose.onNodeWithText("Editar").performClick()
            compose.onNodeWithText("Editar mensaje").assertExists()
        }
        openEdit()
        compose.onNodeWithText("Guardar").assertIsNotEnabled()
        compose.onNode(hasSetTextAction() and hasText("Hola")).performTextReplacement("Buenas")
        compose.onNodeWithText("Guardar").performClick()
        assertEquals(listOf("edit 1 Buenas"), done)
        compose.onNodeWithText("Editar mensaje").assertExists() // aún no ha contestado
        compose.runOnIdle { answer!!() }
        compose.onNodeWithText("Editar mensaje").assertDoesNotExist()

        openEdit()
        lines = listOf(line("1", "ana", null, deleted = true))
        compose.onNodeWithText("Editar mensaje").assertDoesNotExist()
    }

    @Test
    fun loQueSeAnadeMientrasSeGuardaNoSePierde() {
        lines = listOf(line("1", "ana", "Pan"))
        show()
        compose.onNodeWithContentDescription("Opciones del mensaje").performClick()
        compose.onNodeWithText("Editar").performClick()
        compose.onNode(hasSetTextAction() and hasText("Pan")).performTextReplacement("Pan y leche")
        compose.onNodeWithText("Guardar").performClick()
        compose.onNode(hasSetTextAction() and hasText("Pan y leche")).performTextReplacement("Pan, leche y huevos")
        compose.onNodeWithText("Guardar").assertIsNotEnabled() // de uno en uno, para que no se crucen

        compose.runOnIdle { saved!!(true) }
        compose.onNodeWithText("Pan, leche y huevos").assertExists()
        compose.onNodeWithText("Guardar").performClick()
        compose.runOnIdle { saved!!(false) }
        compose.onNodeWithText("Pan, leche y huevos").assertExists()
        compose.onNodeWithText("Guardar").performClick()
        compose.runOnIdle { saved!!(true) }

        compose.onNodeWithText("Editar mensaje").assertDoesNotExist()
        assertEquals(listOf("edit 1 Pan y leche", "edit 1 Pan, leche y huevos", "edit 1 Pan, leche y huevos"), done)
    }

    /** Mientras se guarda se vuelve a lo de antes: ahora lo guardado es lo otro, y hay que poder guardarlo (R377). */
    @Test
    fun volverALoDeAntesMientrasSeGuardaSePuedeGuardar() {
        lines = listOf(line("1", "ana", "Pan"))
        show()
        compose.onNodeWithContentDescription("Opciones del mensaje").performClick()
        compose.onNodeWithText("Editar").performClick()
        compose.onNode(hasSetTextAction() and hasText("Pan")).performTextReplacement("Pan y leche")
        compose.onNodeWithText("Guardar").performClick()
        compose.onNode(hasSetTextAction() and hasText("Pan y leche")).performTextReplacement("Pan")
        compose.runOnIdle { saved!!(true) }

        compose.onNodeWithText("Guardar").performClick()
        compose.runOnIdle { saved!!(true) }

        compose.onNodeWithText("Editar mensaje").assertDoesNotExist()
        assertEquals(listOf("edit 1 Pan y leche", "edit 1 Pan"), done)
    }

    // Con la pantalla ancha, Robolectric no termina de colocar un diálogo con un campo de texto, ni siquiera uno de Material sin más
    @Test
    fun guardarTardeNoCierraLaEdicionSiguiente() {
        lines = listOf(line("1", "ana", "Hola"), line("2", "ana", "Pan"))
        show()
        fun edit(index: Int, from: String, to: String) {
            compose.onAllNodesWithContentDescription("Opciones del mensaje")[index].performClick()
            compose.onNodeWithText("Editar").performClick()
            compose.onNode(hasSetTextAction() and hasText(from)).performTextReplacement(to)
        }
        edit(0, "Hola", "Buenas")
        compose.onNodeWithText("Guardar").performClick()
        val late = answer!!
        compose.onNodeWithText("Cancelar").performClick()

        edit(1, "Pan", "Pan y leche")
        compose.runOnIdle { late() }
        compose.onNodeWithText("Pan y leche").assertExists()
        compose.onNodeWithText("Cancelar").performClick()

        edit(0, "Hola", "Buenos días") // el mismo mensaje, abierto otra vez
        compose.runOnIdle { late() }
        compose.onNodeWithText("Buenos días").assertExists()
    }

    @Test
    fun eliminarYVaciarPreguntanAntes() {
        lines = listOf(line("1", "ana", "Hola"))
        show()
        compose.onNodeWithContentDescription("Opciones del mensaje").performClick()
        compose.onNodeWithText("Eliminar").performClick()
        compose.onNodeWithText("Se borra.").assertExists()
        assertEquals(emptyList<String>(), done)
        compose.onNodeWithText("Eliminar").performClick()

        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Borrar chat para mí").performClick()
        compose.onNodeWithText("Se vacía.").assertExists()
        compose.onNodeWithText("Cancelar").performClick()
        assertEquals(listOf("delete 1"), done)
    }

    /** Si ese mensaje se edita desde otro móvil, ya no es el que se iba a eliminar. */
    @Test
    fun siCambiaElMensajeLaPreguntaDeEliminarSeCierra() {
        lines = listOf(line("1", "ana", "Hola"))
        show()
        compose.onNodeWithContentDescription("Opciones del mensaje").performClick()
        compose.onNodeWithText("Eliminar").performClick()
        lines = listOf(line("0", "ana", "Buenas"), line("1", "ana", "Hola")) // llega otro: la pregunta sigue
        compose.onNodeWithText("Se borra.").assertExists()
        lines = listOf(line("1", "ana", "Hola a todos"))
        compose.onNodeWithText("Se borra.").assertDoesNotExist()
        assertEquals(emptyList<String>(), done)
        lines = lines + line("2", "ana", "Otro") // que llegue otro no se lleva el aviso
        compose.onNodeWithText(CHANGED_MEANWHILE).assertExists()
    }

    @Test
    fun seCargaLoAntiguoAlLlegarArriba() {
        more = true
        lines = List(60) { ChatLine("$it", "luis", "Luis", "Mensaje $it", emptyList(), "2026-12-24T08:00:00Z", false) }
        show()
        compose.onNodeWithContentDescription(": Mensaje 59", substring = true).assertExists()
        compose.onNodeWithContentDescription(": Mensaje 0", substring = true).assertDoesNotExist()
        val before = done.size
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.waitForIdle()
        assertEquals(before + 1, done.size)
    }

    @Test
    fun mientrasCargaNoSeDiceQueEstaVacio() {
        loading = true
        show()
        compose.onNodeWithText("Aún no hay mensajes").assertDoesNotExist()
        loading = false
        compose.onNodeWithText("Aún no hay mensajes").assertExists()
    }
}
