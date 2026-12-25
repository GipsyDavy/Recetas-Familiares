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

    public static final String SESSION_OVER = "La sesión ha caducado. Vuelve a entrar.";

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

    /** Lo mismo, pero si ya no hay sesión, sea cual sea el fallo, lo que hace falta es volver a entrar. */
    public static String error(Throwable ex, boolean signedIn) {
        return signedIn ? error(ex) : SESSION_OVER;
    }

    /** Qué ha pasado y qué hacer. Va detrás de «No se ha podido…», que pone cada pantalla. */
    public static String error(Throwable ex) {
        if (ex instanceof IllegalArgumentException && !(ex instanceof NumberFormatException) && ex.getMessage() != null) return ex.getMessage();
        if (!(ex instanceof ApiException api)) return "Prueba de nuevo.";
        return switch (api.getHttpStatus()) {
            case 0 -> "No hay conexión. Comprueba la red y prueba de nuevo.";
            case 401 -> SESSION_OVER;
            case 403 -> "No tienes permiso para hacerlo.";
            case 404 -> "Ya no existe. Actualiza para ver los últimos cambios.";
            case 409 -> "Alguien lo ha cambiado antes. Actualiza y prueba de nuevo.";
            case 413 -> "El archivo pesa demasiado.";
            case 429 -> "Demasiados intentos seguidos. Espera un momento y prueba de nuevo.";
            default -> "Prueba de nuevo.";
        };
    }

    /** Al añadir, editar, cambiar de rol o expulsar a alguien. */
    public static String memberError(Throwable ex) {
        return switch (status(ex)) {
            case 400 -> "Revisa los datos.";
            case 404 -> "Esa persona ya no está en la familia. Actualiza la lista.";
            case 409 -> "Ese correo ya está en uso.";
            default -> error(ex);
        };
    }

    /** Al editar a alguien. Con el correo o la contraseña, el servidor también rechaza a quien está en varias familias. */
    public static String editMemberError(Throwable ex, boolean changesAccess) {
        return changesAccess && status(ex) == 400
                ? "Revisa los datos. Si está en más de una familia, su correo y su contraseña no se pueden cambiar desde aquí."
                : memberError(ex);
    }

    /** Al editar a alguien pidiendo que se le envíe el correo de recuperación. */
    public static String resetEmailError(Throwable ex, boolean changesEmail) {
        return status(ex) == 503 ? "El servidor no puede enviar correos. Pon una contraseña temporal." : editMemberError(ex, changesEmail);
    }

    /** Al enviar un mensaje: el 409 es un identificador repetido, y al reintentar lleva otro. */
    public static String sendError(Throwable ex) {
        return status(ex) == 409 ? "Prueba de nuevo." : error(ex);
    }

    /** Al editar o eliminar un mensaje. */
    public static String messageError(Throwable ex) {
        return switch (status(ex)) {
            case 404 -> "Ese mensaje ya no existe.";
            case 409 -> "Ya ha pasado el tiempo para cambiarlo.";
            default -> error(ex);
        };
    }

    public static String imageError(Throwable ex) {
        return status(ex) == 400
                ? "Usa una foto JPG, PNG o WebP de hasta 8 MB. Si sigue fallando, reduce su resolución."
                : sendError(ex);
    }

    private static int status(Throwable ex) {
        return ex instanceof ApiException api ? api.getHttpStatus() : -1;
    }
}
