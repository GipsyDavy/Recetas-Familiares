package org.gipsybuho.recetasfamiliares.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpContentTest {

    /** Las mismas 13 secciones que Desktop: el contenido no debe divergir. */
    @Test
    fun elCentroDeAyudaTieneLasTreceSecciones() {
        assertEquals(13, HelpContent.sections().size)
    }

    @Test
    fun ningunaSeccionSeQuedaVacia() {
        HelpContent.sections().forEach { section ->
            assertFalse("seccion sin titulo", section.title.isBlank())
            assertTrue(
                "la seccion ${section.title} necesita 3 parrafos o mas",
                section.blocks.size >= 3
            )
            section.blocks.forEach { assertFalse("parrafo vacio en ${section.title}", it.isBlank()) }
        }
    }

    @Test
    fun losTitulosDeSeccionNoSeRepiten() {
        val titulos = HelpContent.sections().map { it.title }

        assertEquals(titulos.size, titulos.distinct().size)
    }

    /** Ningún cliente genera la lista desde el menú ni pasa lo comprado a la despensa. */
    @Test
    fun laAyudaDeLaListaCuentaLoQueExiste() {
        val bloques = HelpContent.sections().flatMap { it.blocks }

        assertFalse(
            "la ayuda promete generar la lista desde el menú",
            bloques.any { it.contains("menú", ignoreCase = true) && it.contains("genera", ignoreCase = true) }
        )
        assertFalse("la ayuda promete pasar lo comprado a la despensa", bloques.any { it.contains("pasar a la despensa") })
        val compra = HelpContent.sections().single { it.title == "Lista de la compra" }.blocks.joinToString(" ")
        assertTrue("debe explicar las sugerencias", compra.contains("Habituales"))
        assertTrue("debe decir que funciona sin cobertura", compra.contains("sin cobertura"))
    }

    /**
     * La ayuda vive en Perfil desde 0d7f5fe: ya no hay icono de ayuda en la barra
     * de arriba, asi que prometerlo seria mentir a la familia.
     */
    @Test
    fun laAyudaNoPrometeUnIconoDeAyudaEnLaBarra() {
        val todo = HelpContent.sections().flatMap { it.blocks }.joinToString(" ")

        assertFalse("la ayuda promete un icono que no existe", todo.contains("icono de ayuda"))
        assertTrue("la ayuda debe decir donde esta", todo.contains("Centro de ayuda"))
    }

    /**
     * Android no tiene teclado: mencionar atajos de Desktop seria mentir. Este
     * test evita que se copien literalmente desde el contenido de Desktop.
     */
    @Test
    fun elTextoNoHablaDeAtajosDeTecladoNiDeMenuLateral() {
        val todo = (HelpContent.sections().flatMap { it.blocks } +
                HelpContent.sections().map { it.title }).joinToString(" ")

        listOf("Ctrl+", "F1", "menú lateral", "menu lateral").forEach {
            assertFalse("el texto de Android menciona \"$it\"", todo.contains(it))
        }
    }
}
