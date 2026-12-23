package org.gipsybuho.recetasfamiliares.ui

import org.gipsybuho.recetasfamiliares.data.local.DiscardedChange
import org.gipsybuho.recetasfamiliares.data.local.DiscardedChangeEntity
import org.gipsybuho.recetasfamiliares.data.local.DiscardedKind
import org.junit.Assert.assertEquals
import org.junit.Test

class DiscardedChangesDialogTest {

    @Test
    fun `cada aviso dice que era y que ha pasado`() {
        assertEquals("Receta «Tarta»: tu cambio no se ha guardado", describe(DiscardedKind.RECIPE, "Tarta", DiscardedChange.EDIT))
        assertEquals(
            "Nota «Lunes»: no se ha guardado tu cambio porque se borró en otro dispositivo",
            describe(DiscardedKind.NOTE, "Lunes", DiscardedChange.EDIT_OF_DELETED)
        )
        assertEquals("Despensa «Sal»: no se ha borrado", describe(DiscardedKind.STOCK, "Sal", DiscardedChange.DELETE))
        assertEquals("Lista «Mercado»: no se ha borrado", describe(DiscardedKind.SHOPPING_LIST, "Mercado", DiscardedChange.DELETE))
        assertEquals("Compra «Pan»: tu cambio no se ha guardado", describe(DiscardedKind.SHOPPING_ITEM, "Pan", DiscardedChange.EDIT))
    }

    private fun describe(kind: DiscardedKind, name: String, change: DiscardedChange) =
        DiscardedChangeEntity("1", "familia", kind, name, change).description()
}
