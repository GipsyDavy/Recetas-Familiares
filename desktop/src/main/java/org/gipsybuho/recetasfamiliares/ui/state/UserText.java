package org.gipsybuho.recetasfamiliares.ui.state;

import org.gipsybuho.recetasfamiliares.api.ApiException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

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

    /** Un instante del servidor como «hoy», «ayer» o la fecha. null si no se entiende. */
    public static String day(String instant, ZonedDateTime now) {
        if (instant == null) return null;
        try {
            LocalDate day = Instant.parse(instant).atZone(now.getZone()).toLocalDate();
            LocalDate today = now.toLocalDate();
            if (day.equals(today)) return "hoy";
            if (day.equals(today.minusDays(1))) return "ayer";
            String pattern = day.getYear() == today.getYear() ? "d 'de' MMMM" : "d 'de' MMMM 'de' yyyy";
            return day.format(DateTimeFormatter.ofPattern(pattern, Locale.of("es")));
        } catch (DateTimeParseException ex) {
            return null;
        }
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
