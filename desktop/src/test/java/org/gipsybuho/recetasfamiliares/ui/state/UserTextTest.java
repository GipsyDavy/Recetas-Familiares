package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class UserTextTest {

    @Test
    void difficultyIsShownInSpanish() {
        assertEquals("Fácil", UserText.difficulty("EASY"));
        assertEquals("Media", UserText.difficulty("MEDIUM"));
        assertEquals("Difícil", UserText.difficulty("HARD"));
    }

    @Test
    void anUnknownDifficultyIsShownAsItCame() {
        assertEquals("Muy fácil", UserText.difficulty("Muy fácil"));
        assertEquals("", UserText.difficulty(null));
    }

    @Test
    void mealsHaveOneNameEverywhere() {
        assertEquals("Desayuno", UserText.meal("BREAKFAST"));
        assertEquals("Comida", UserText.meal("LUNCH"));
        assertEquals("Merienda", UserText.meal("SNACK"));
        assertEquals("Cena", UserText.meal("DINNER"));
    }

    @Test
    void errorsSayWhatToDoWithoutTechnicalDetails() {
        assertEquals("No hay conexión. Comprueba la red y prueba de nuevo.",
                UserText.error(new ApiException(0, "Network error: Failed to connect to /10.0.0.1:8080")));
        assertEquals("No tienes permiso para hacerlo.", UserText.error(new ApiException(403, "HTTP 403: {}")));
        assertEquals("Ya no existe. Actualiza para ver los últimos cambios.",
                UserText.error(new ApiException(404, "HTTP 404: {}")));
        assertEquals("Alguien lo ha cambiado antes. Actualiza y prueba de nuevo.",
                UserText.error(new ApiException(409, "HTTP 409: {}")));
        assertEquals("El archivo pesa demasiado.", UserText.error(new ApiException(413, "HTTP 413: {}")));
        assertEquals("La sesión ha caducado. Vuelve a entrar.", UserText.error(new ApiException(401, "HTTP 401")));
    }

    @Test
    void anyOtherFailureHidesItsOriginalText() {
        for (Exception ex : new Exception[]{
                new ApiException(500, "HTTP 500: {\"trace\":\"org.postgresql\"}"),
                new ApiException(400, "HTTP 400: {\"message\":\"must not be blank\"}"),
                new IOException("C:\\Users\\alguien\\receta.pdf (Access is denied)"),
                new NumberFormatException("For input string: \"dos\""),
                new NullPointerException()}) {
            String text = UserText.error(ex);
            assertEquals("Prueba de nuevo.", text);
            assertFalse(text.contains("HTTP"));
        }
    }

    @Test
    void countsUseTheSingularForOne() {
        assertEquals("1 lista", UserText.count(1, "lista", "listas"));
        assertEquals("0 listas", UserText.count(0, "lista", "listas"));
        assertEquals("2 listas", UserText.count(2, "lista", "listas"));
    }

    /** Las validaciones propias ya explican qué dato hay que corregir. */
    @Test
    void ourOwnValidationMessagesAreKept() {
        assertEquals("La cantidad no es válida", UserText.error(new IllegalArgumentException("La cantidad no es válida")));
        assertEquals("Prueba de nuevo.", UserText.error(new IllegalArgumentException()));
    }
}
