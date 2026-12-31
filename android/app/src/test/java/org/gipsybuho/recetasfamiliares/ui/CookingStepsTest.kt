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

    /** Como al editar la receta en Android: cada paso conserva su identificador. */
    private fun receiveSame(vararg steps: Triple<String, String, Int?>) =
        cooking.update(steps.mapIndexed { i, (id, text, minutes) -> RecipeStepEntity(id, "r-1", i, text, minutes, "", "", 1, false) })

    /** Como al guardar la receta en el escritorio: todos sus pasos llevan un identificador nuevo. */
    private fun receive(vararg steps: Pair<String, Int?>) = cooking.update(rows(steps.toList()))

    private fun rows(steps: List<Pair<String, Int?>>): List<RecipeStepEntity> {
        saves++
        return steps.mapIndexed { i, (text, minutes) -> RecipeStepEntity("$saves-$i", "r-1", i, text, minutes, "", "", 1, false) }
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

    /** Dos pasos que dicen lo mismo se cambian de sitio: se sigue al que se empezó, no al que ocupa su lugar. */
    @Test
    fun conTextosRepetidosSeSigueAlEmpezado() {
        receiveSame(Triple("a", "Reposar", 5), Triple("c", "Amasar", null), Triple("b", "Reposar", 30))
        val timer = start()

        receiveSame(Triple("b", "Reposar", 30), Triple("c", "Amasar", null), Triple("a", "Reposar", 5))
        assertCooking("Reposar", 2)
        assertSame(timer, cooking.timer)

        receive("Amasar" to null, "Reposar" to 5, "Reposar" to 30) // y ahora se guarda en el escritorio
        assertCooking("Reposar", 1)
        assertSame(timer, cooking.timer)
    }

    @Test
    fun siSeQuitaElEmpezadoSuIgualNoArranca() {
        receiveSame(Triple("a", "Reposar", 5), Triple("b", "Reposar", 30))
        start()
        receiveSame(Triple("b", "Reposar", 30))
        assertWaiting("Reposar", 0, 30)

        receive("Reposar" to 5, "Reposar" to 30)
        cooking.go(0)
        start()
        receive("Reposar" to 30)
        assertWaiting("Reposar", 0, 30)
    }

    @Test
    fun enPausaTampocoSePierdeLaCuenta() {
        receiveSame(Triple("a", "Reposar", 5), Triple("b", "Hornear", 30))
        val timer = start().apply { running = false }

        receiveSame(Triple("n", "Reposar", 8), Triple("a", "Reposar", 5), Triple("b", "Hornear", 30))
        assertCooking("Reposar", 1)
        assertSame(timer, cooking.timer)

        receive("Reposar" to 8, "Hornear" to 30, "Reposar" to 5)
        assertCooking("Reposar", 2)
        assertSame(timer, cooking.timer)
        assertEquals(290, timer.left)
        assertFalse(timer.running)
    }

    /** Cambian las dos duraciones sin mover nada: que el otro tenga ahora los minutos del empezado no lo convierte en él. */
    @Test
    fun conLasDuracionesDeLosRepetidosCambiadasEspera() {
        for (running in listOf(true, false)) {
            receive("Reposar" to 5, "Amasar" to null, "Reposar" to 30)
            cooking.go(0)
            start().running = running

            receiveSame(Triple("a$running", "Reposar", 8), Triple("b$running", "Amasar", null), Triple("c$running", "Reposar", 5))
            assertWaiting("Reposar", 0, 8)
            receiveSame(Triple("a$running", "Reposar", 8), Triple("b$running", "Amasar", null), Triple("c$running", "Reposar", 12))
            assertWaiting("Reposar", 0, 8)
        }
    }

    /** La descarga puede llegar partida: lo primero que llega no es el paso empezado si no se reconoce a sus vecinos. */
    @Test
    fun conUnaListaPartidaNoSeApropiaDeLaCuentaElPrimeroQueLlega() {
        for (running in listOf(true, false)) for (empty in listOf(true, false)) {
            val save = "$running-$empty"
            receive("Pelar" to null, "Batir" to 5)
            cooking.go(1)
            start().running = running

            if (empty) receive()
            receiveSame(Triple("a$save", "Lavar", 5))
            assertWaiting("Lavar", 0, 5)
            receiveSame(Triple("a$save", "Lavar", 5), Triple("b$save", "Pelar", null), Triple("c$save", "Batir", 5)) // lo ya bajado se queda
            assertWaiting("Lavar", 0, 5)
        }

        receive("Pelar" to null, "Batir" to 5)
        cooking.go(1)
        val timer = start()
        receive("Lavar" to 5, "Pelar" to null, "Batir" to 5) // entera, se le sigue
        assertCooking("Batir", 2)
        assertSame(timer, cooking.timer)
    }

    /** Sin minutos y con cero no hay temporizador: pasar de uno a otro no cambia nada, tampoco en el paso de al lado. */
    @Test
    fun sinMinutosYConCeroEsLoMismo() {
        for ((from, to) in listOf(null to 0, 0 to null)) {
            receive("Reposar" to from, "Reposar" to 5)
            cooking.go(0)
            receive("Reposar" to to, "Reposar" to 5)
            assertCooking("Reposar", 0)
            assertNull(cooking.timer)

            cooking.go(1)
            val timer = start()
            receive("Reposar" to from, "Reposar" to 5)
            assertCooking("Reposar", 1)
            assertSame(timer, cooking.timer)
        }
    }

    /**
     * De recetas de uno a tres pasos con dos textos a otras con esos y uno nuevo, siempre con identificadores nuevos y la cuenta en marcha: nunca falla, y no sigue
     * donde no debe, que es fuera del mismo texto o de los mismos vecinos. Que siga donde sí debe lo miran las demás pruebas. El tercer paso no lleva nunca 8 minutos.
     */
    @Test
    fun conCualquierCambioLaCuentaSoloSigueEnElMismoPaso() {
        fun recipes(texts: List<String>): List<List<Pair<String, Int?>>> {
            val step = texts.flatMap { text -> listOf(null, 0, 5, 8).map { text to it } }
            val two = step.flatMap { a -> step.map { listOf(a, it) } }
            return step.map { listOf(it) } + two + two.flatMap { pair -> step.filter { it.second != 8 }.map { pair + it } }
        }
        var cases = 0
        val after = recipes(listOf("A", "B", "N"))
        for (before in recipes(listOf("A", "B"))) for (place in before.indices) for (now in after) {
            cases++
            cooking.update(rows(before))
            if (cooking.index != place) cooking.go(place)
            val timer = cooking.timer
            val counting = timer != null
            timer?.running = true

            cooking.update(rows(now))

            fun near(steps: List<Pair<String, Int?>>, at: Int) = steps.getOrNull(at - 1)?.first to steps.getOrNull(at + 1)?.first
            val at = cooking.index
            val same = now[at].first == before[place].first || near(now, at) == near(before, place)
            if (cooking.timer?.running == true && !(counting && same)) throw AssertionError("$before en $place -> $now: cuenta en $at")
        }
        assertEquals(1_870_176, cases)
    }

    @Test
    fun enUnaRecetaDeUnPasoElTextoCorregidoSigue() {
        receive("Batir" to 5)
        val timer = start()

        receive("Batir bien" to 5)

        assertCooking("Batir bien", 0)
        assertSame(timer, cooking.timer)
    }

    /** Una pulsación que llega tarde, cuando el paso ya se ha movido, no lo reinicia. */
    @Test
    fun irAlPasoEnElQueSeEstaNoLoReinicia() {
        receive("Batir" to 5, "Hornear" to 8)
        val timer = start()
        receive("Hornear" to 8, "Batir" to 5)

        assertFalse(cooking.go(1))
        assertFalse(cooking.go(-1))
        assertFalse(cooking.go(3))

        assertCooking("Batir", 1)
        assertSame(timer, cooking.timer)
    }

    /** Dos pasos idénticos siguen siendo los mismos si no han cambiado cuántos hay. */
    @Test
    fun entreIdenticosValeSuOrden() {
        receive("Reposar" to 5, "Amasar" to null, "Reposar" to 5)
        cooking.go(2)
        val timer = start()

        receive("Precalentar" to null, "Reposar" to 5, "Amasar" to null, "Reposar" to 5)

        assertCooking("Reposar", 3)
        assertSame(timer, cooking.timer)
    }

    /** Con su identificador se sabe cuál es aunque le corrijan el texto y lo muevan entre otros nuevos. */
    @Test
    fun corregidoYMovidoSigueSiendoElMismo() {
        receiveSame(Triple("a", "Batir", 5), Triple("b", "Hornear", 5))
        val timer = start()

        receiveSame(Triple("n", "Precalentar", 5), Triple("b", "Hornear", 5), Triple("a", "Batir bien", 5))
        assertCooking("Batir bien", 2)
        assertSame(timer, cooking.timer)

        receiveSame(Triple("n", "Precalentar", 5), Triple("b", "Hornear", 5), Triple("m", "Lavar", 5)) // lo quitan y ponen otro: no es él
        assertWaiting("Lavar", 2, 5)
    }

    /** Un vecino repetido no sirve para saber entre qué pasos estaba. */
    @Test
    fun conElVecinoRepetidoNoSeAdivinaElCorregido() {
        receive("Reposar" to 5, "Batir" to 5, "Hornear" to 5)
        cooking.go(1)
        start()

        receive("Reposar" to 5, "Lavar" to 5, "Reposar" to 5, "Cortar" to 5, "Hornear" to 5)

        assertWaiting("Lavar", 1, 5)
    }

    /** Quitar el último paso mientras se cocina no da la receta por terminada. */
    @Test
    fun siSeQuitaElUltimoSeQuedaEnElAnterior() {
        receiveSame(Triple("a", "Batir", 5), Triple("b", "Hornear", 30))
        cooking.go(1)
        start()

        receiveSame(Triple("a", "Batir", 5))

        assertWaiting("Batir", 0, 5)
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
        assertCooking("Batir", 0)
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

        receive("Batir" to 5, "Hornear" to 5, "Enfriar" to 5) // y tampoco se reabre si vuelve a haber más

        assertEquals(3, cooking.index)
        assertNull(cooking.timer)
    }
}
