package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void withoutSessionOnlySigningInAgainHelps() {
        java.io.IOException offline = new java.io.IOException("offline");
        assertEquals(UserText.SESSION_OVER, UserText.error(offline, false));
        assertEquals(UserText.error(offline), UserText.error(offline, true));
    }

    @Test
    void tooManyRequestsAsksToWait() {
        assertEquals("Demasiados intentos seguidos. Espera un momento y prueba de nuevo.",
                UserText.error(new ApiException(429, "HTTP 429: {}")));
    }

    /** El servidor usa los mismos códigos para cosas distintas según lo que se estuviera haciendo. */
    @Test
    void membersHaveTheirOwnReasons() {
        assertEquals("Ese correo ya está en uso.", UserText.memberError(new ApiException(409, "HTTP 409: {}")));
        assertEquals("Esa persona ya no está en la familia. Actualiza la lista.",
                UserText.memberError(new ApiException(404, "HTTP 404: {}")));
        assertEquals("Prueba de nuevo.", UserText.memberError(new ApiException(503, "HTTP 503: {}")));
        assertEquals("Revisa los datos.", UserText.memberError(new ApiException(400, "HTTP 400: {}")));
        assertEquals("No tienes permiso para hacerlo.", UserText.memberError(new ApiException(403, "HTTP 403: {}")));
    }

    /** Solo al pedir ese correo significa el 503 que el servidor no tiene con qué enviarlo. */
    @Test
    void theResetEmailHasItsOwnReason() {
        assertEquals("El servidor no puede enviar correos. Pon una contraseña temporal.",
                UserText.resetEmailError(new ApiException(503, "HTTP 503: {}"), true));
        assertEquals("Ese correo ya está en uso.", UserText.resetEmailError(new ApiException(409, "HTTP 409: {}"), true));
        assertEquals("Prueba de nuevo.", UserText.resetEmailError(new IOException("x"), false));
    }

    /** Al enviar, el 409 es un identificador repetido: nadie ha cambiado nada. */
    @Test
    void sendingHasItsOwnReasons() {
        assertEquals("Prueba de nuevo.", UserText.sendError(new ApiException(409, "HTTP 409: {}")));
        assertEquals("Prueba de nuevo.", UserText.imageError(new ApiException(409, "HTTP 409: {}")));
        assertEquals("No tienes permiso para hacerlo.", UserText.sendError(new ApiException(403, "HTTP 403: {}")));
    }

    @Test
    void messagesHaveTheirOwnReasons() {
        assertEquals("Ya ha pasado el tiempo para cambiarlo.", UserText.messageError(new ApiException(409, "HTTP 409: {}")));
        assertEquals("Ese mensaje ya no existe.", UserText.messageError(new ApiException(404, "HTTP 404: {}")));
        assertEquals("No hay conexión. Comprueba la red y prueba de nuevo.", UserText.messageError(new ApiException(0, "x")));
    }

    @Test
    void imagesHaveTheirOwnReasons() {
        assertEquals("Usa una foto JPG, PNG o WebP de hasta 8 MB. Si sigue fallando, reduce su resolución.",
                UserText.imageError(new ApiException(400, "HTTP 400: {}")));
        assertEquals("El archivo pesa demasiado.", UserText.imageError(new ApiException(413, "x")));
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

    /** El servidor no deja cambiar el acceso de quien está en varias familias, y contesta igual que con un dato mal puesto. */
    @Test
    void changingTheAccessOfAMemberMentionsOtherFamilies() {
        ApiException rejected = new ApiException(400, "HTTP 400: Cannot change this member's email directly");
        assertTrue(UserText.editMemberError(rejected, true).contains("más de una familia"));
        assertTrue(UserText.resetEmailError(rejected, true).contains("más de una familia"));
        assertEquals("Revisa los datos.", UserText.editMemberError(rejected, false));
        assertEquals("Revisa los datos.", UserText.resetEmailError(rejected, false));
        assertEquals("Ese correo ya está en uso.", UserText.editMemberError(new ApiException(409, ""), true));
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
