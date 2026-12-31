package org.gipsybuho.recetasfamiliares.ui

import org.gipsybuho.recetasfamiliares.data.local.RecipeStepEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Si alguien cambia la receta mientras se cocina: a qué paso se sigue y qué pasa con su cuenta atrás. */
class CookingStepsTest {

    private val cooking = CookingSteps()
    private var saves = 0

    /** Como al sincronizar: cada vez que se guarda la receta, todos sus pasos llevan un identificador nuevo. */
    private fun receive(vararg steps: Pair<String, Int?>) {
        saves++
        cooking.update(steps.mapIndexed { i, (text, minutes) -> RecipeStepEntity("$saves-$i", "r-1", i, text, minutes, "", "", 1, false) })
    }

    /** Se empieza el paso que está a la vista y pasan diez segundos. */
    private fun start() = cooking.timer!!.apply { running = true; left -= 10 }

    private fun assertCooking(text: String, index: Int) {
        assertEquals(text, cooking.list[cooking.index].instruction)
        assertEquals(index, cooking.index)
    }

    /** El paso [text], parado y con todo su tiempo. */
    private fun assertWaiting(text: String, index: Int, minutes: Int) {
        assertCooking(text, index)
        assertFalse(cooking.timer!!.running)
        assertEquals(minutes * 60, cooking.timer!!.left)
    }

    @Test
    fun alReordenarSeSigueAlPasoEmpezadoConSuCuenta() {
        receive("Batir" to 5, "Hornear" to 5)
        val timer = start()

        receive("Hornear" to 5, "Batir" to 5)
        assertCooking("Batir", 1)
        assertSame(timer, cooking.timer)

        receive("Hornear" to 8, "Batir" to 5)
        assertCooking("Batir", 1)
        assertSame(timer, cooking.timer)
        assertEquals(290, timer.left)

        cooking.go(0) // Hornear no lo ha empezado nadie
        assertWaiting("Hornear", 0, 8)
    }

    @Test
    fun siSePoneOtroDelanteSeSigueAlMismo() {
        receive("Batir" to 5, "Hornear" to 5)
        val timer = start()

        receive("Precalentar" to 5, "Batir" to 5, "Hornear" to 5)

        assertCooking("Batir", 1)
        assertSame(timer, cooking.timer)
    }

    @Test
    fun conLosMinutosCambiadosSeCuentanLosNuevosSinPararse() {
        receive("Batir" to 5, "Hornear" to 5)
        start()

        receive("Hornear" to 5, "Batir" to 8)

        assertCooking("Batir", 1)
        assertTrue(cooking.timer!!.running)
        assertEquals(480, cooking.timer!!.left)
    }

    @Test
    fun conElTextoCorregidoEsElMismoPaso() {
        receive("Mezclar" to 5, "Batir" to 5, "Hornear" to 5)
        cooking.go(1)
        val timer = start()

        receive("Mezclar" to 5, "Batir bien" to 5, "Hornear" to 5, "Enfriar" to 5)
        assertCooking("Batir bien", 1)
        assertSame(timer, cooking.timer)

        receive("Precalentar" to 5, "Mezclar" to 5, "Batir muy bien" to 5, "Hornear" to 5) // corregido y movido a la vez
        assertCooking("Batir muy bien", 2)
        assertSame(timer, cooking.timer)

        receive("Precalentar" to 5, "Mezclar" to 5, "Batir muy bien" to 8, "Hornear" to 5)
        assertNotSame(timer, cooking.timer)
        assertTrue(cooking.timer!!.running)
        assertEquals(480, cooking.timer!!.left)
    }

    @Test
    fun siSeQuitaElPasoElQueOcupaSuSitioEspera() {
        receive("Batir" to 5, "Hornear" to 5)
        start()

        receive("Hornear" to 5)

        assertWaiting("Hornear", 0, 5)
    }

    @Test
    fun siOtroPasoSeMueveAlSitioDelQuitadoEspera() {
        receive("Mezclar" to 5, "Batir" to 5, "Hornear" to 5, "Enfriar" to 5)
        cooking.go(1)
        start()

        receive("Mezclar" to 5, "Enfriar" to 5, "Hornear" to 5)

        assertWaiting("Enfriar", 1, 5)
    }

    /** Con otro texto y otros minutos ya no se parece al que se empezó. */
    @Test
    fun conElTextoYLosMinutosCambiadosALaVezEspera() {
        receive("Batir" to 5, "Hornear" to 5)
        start()

        receive("Batir bien" to 8, "Hornear" to 5)

        assertWaiting("Batir bien", 0, 8)
    }

    /** Entre dos nuevos no se sabe cuál es el corregido: mejor parado que en un paso que nadie ha empezado. */
    @Test
    fun siNoSeSabeCualEsNoArrancaNinguno() {
        receive("Batir" to 5, "Hornear" to 5)
        start()

        receive("Precalentar" to 5, "Batir bien" to 5, "Hornear" to 5)

        assertWaiting("Precalentar", 0, 5)
    }

    @Test
    fun conDosPasosIgualesNoSeAdivinaCualEs() {
        receive("Reposar" to 5, "Hornear" to 5)
        start()

        receive("Hornear" to 5, "Reposar" to 5, "Reposar" to 5)

        assertWaiting("Hornear", 0, 5)
    }

    @Test
    fun siElTemporizadorSeQuitaYVuelveNoArrancaSolo() {
        receive("Batir" to 5)
        start()

        receive("Batir" to null)
        assertNull(cooking.timer)
        receive("Batir" to 5)

        assertWaiting("Batir", 0, 5)
    }

    /** Los pasos viejos y los nuevos pueden llegar en dos veces. */
    @Test
    fun siLaListaSeQuedaVaciaUnMomentoNoSePierdeLaCuenta() {
        receive("Batir" to 5, "Hornear" to 5)
        val timer = start()

        receive()
        receive("Hornear" to 5, "Batir" to 5)

        assertCooking("Batir", 1)
        assertSame(timer, cooking.timer)
    }

    @Test
    fun terminadaSigueTerminadaAunqueSeQuitenPasos() {
        receive("Batir" to 5, "Hornear" to 5)
        cooking.go(2)
        assertNull(cooking.timer)

        receive("Batir" to 5)

        assertEquals(1, cooking.index)
        assertNull(cooking.timer)
    }
}
