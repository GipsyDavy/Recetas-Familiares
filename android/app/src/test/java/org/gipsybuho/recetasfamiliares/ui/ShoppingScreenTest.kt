package org.gipsybuho.recetasfamiliares.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListEntity
import org.gipsybuho.recetasfamiliares.data.local.ShoppingListItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Uso de la lista de la compra en pantalla: volver atrás, avisos y errores del editor. */
@RunWith(RobolectricTestRunner::class)
class ShoppingScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun atrasDentroDeUnaListaVuelveALasListas() {
        val list = mockk<ShoppingListEntity>(relaxed = true) {
            every { id } returns "lista"
            every { name } returns "Compra del sábado"
            every { note } returns null
        }
        val item = mockk<ShoppingListItemEntity>(relaxed = true) {
            every { id } returns "producto"
            every { name } returns "Leche"
            every { quantity } returns null
            every { unit } returns null
            every { note } returns null
        }
        val viewModel = mockk<RecetasViewModel>(relaxed = true) {
            every { activeFamilyId } returns MutableStateFlow("fam-1")
            every { isRefreshing } returns MutableStateFlow(false)
            every { hapticsEnabled } returns MutableStateFlow(false)
            every { isAdmin } returns MutableStateFlow(true)
            every { itemsFor("lista") } returns flowOf(listOf(item))
            every { suggestionsFor(any(), any()) } returns flowOf(emptyList())
        }
        compose.setContent {
            ShoppingListScreen(listOf(list), Modifier, viewModel, SnackbarHostState())
        }
        compose.onNodeWithText("Compra del sábado").performClick()
        compose.onNodeWithText("Leche").assertIsDisplayed()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        compose.onNodeWithContentDescription("Nueva lista").assertIsDisplayed()
        assertTrue("«Atrás» no debe cerrar la aplicación", !compose.activity.isFinishing)
    }

    @Test
    fun unaCantidadNoValidaSeExplicaEnElPropioEditor() {
        var saved = 0
        compose.setContent {
            ShoppingItemDialog("Huevos", 2.0, null, null, onDismiss = {}) { _, _, _, _ -> saved++ }
        }

        compose.onNodeWithText("Cantidad").performTextReplacement("1,5,2")
        compose.onNodeWithText("Guardar").performClick()

        compose.onNodeWithText(INVALID_SHOPPING_QUANTITY).assertExists()
        assertEquals("No se guarda una cantidad que no es un número", 0, saved)

        compose.onNodeWithText("Cantidad").performTextReplacement("1,5")
        compose.onNodeWithText(INVALID_SHOPPING_QUANTITY).assertDoesNotExist()
        compose.onNodeWithText("Guardar").performClick()
        assertEquals(1, saved)
    }

    @Test
    fun elAvisoDeDeshacerQuedaPorEncimaDelTeclado() {
        val state = SnackbarHostState()
        // Como en Android 15 y posteriores: la ventana no se encoge y el teclado llega como margen
        compose.runOnUiThread { WindowCompat.setDecorFitsSystemWindows(compose.activity.window, false) }
        compose.setContent {
            Scaffold(Modifier.fillMaxSize(), snackbarHost = { AppSnackbarHost(state) }) { Text("contenido", Modifier) }
        }
        CoroutineScope(Dispatchers.Main).launch { state.showSnackbar("«Leche» quitado", "Deshacer") }
        compose.onNodeWithText("Deshacer").assertIsDisplayed()
        val before = compose.onNodeWithText("Deshacer").getUnclippedBoundsInRoot().bottom

        val density = compose.activity.resources.displayMetrics.density
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, (300 * density).toInt()))
                .setVisible(WindowInsetsCompat.Type.ime(), true)
                .build()
            ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, insets)
        }

        val after = compose.onNodeWithText("Deshacer").getUnclippedBoundsInRoot().bottom
        // La barra de pestañas (80 dp) ya queda bajo el teclado: solo sube lo que sobresale de ella
        assertEquals((before - 220.dp).value, after.value, 1f)
    }
}
