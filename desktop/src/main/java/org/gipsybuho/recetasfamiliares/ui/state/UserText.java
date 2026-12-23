package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.ApiException;

/** Lo que lee la persona en lugar de códigos y mensajes técnicos. */
public final class UserText {

    private UserText() {
    }

    /** Los valores que no conoce salen como vienen: hay recetas antiguas con la dificultad escrita a mano. */
    public static String difficulty(String code) {
        return switch (code) {
            case null -> "";
            case "EASY" -> "Fácil";
            case "MEDIUM" -> "Media";
            case "HARD" -> "Difícil";
            default -> code;
        };
    }

    public static String meal(String code) {
        return switch (code) {
            case null -> "";
            case "BREAKFAST" -> "Desayuno";
            case "LUNCH" -> "Comida";
            case "SNACK" -> "Merienda";
            case "DINNER" -> "Cena";
            default -> code;
        };
    }

    public static String count(int n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }

    /** Qué ha pasado y qué hacer. Va detrás de «No se ha podido…», que pone cada pantalla. */
    public static String error(Throwable ex) {
        if (ex instanceof IllegalArgumentException && !(ex instanceof NumberFormatException) && ex.getMessage() != null) return ex.getMessage();
        if (!(ex instanceof ApiException api)) return "Prueba de nuevo.";
        return switch (api.getHttpStatus()) {
            case 0 -> "No hay conexión. Comprueba la red y prueba de nuevo.";
            case 401 -> "La sesión ha caducado. Vuelve a entrar.";
            case 403 -> "No tienes permiso para hacerlo.";
            case 404 -> "Ya no existe. Actualiza para ver los últimos cambios.";
            case 409 -> "Alguien lo ha cambiado antes. Actualiza y prueba de nuevo.";
            case 413 -> "El archivo pesa demasiado.";
            default -> "Prueba de nuevo.";
        };
    }
}
