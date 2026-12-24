package org.gipsybuho.recetasfamiliares.ui.state;

import java.time.Duration;

/** La línea «Sincronizado hace…» del menú lateral. */
public final class SyncText {

    private SyncText() {}

    /** {@code elapsed} es null si aún no se ha sincronizado. */
    public static String since(Duration elapsed) {
        if (elapsed == null) {
            return "Sin sincronizar";
        }
        long minutes = elapsed.toMinutes();
        if (minutes < 1) {
            return "Sincronizado ahora";
        }
        if (minutes < 60) {
            return "Sincronizado hace " + minutes + " min";
        }
        long hours = elapsed.toHours();
        if (hours < 24) {
            return "Sincronizado hace " + hours + " h";
        }
        long days = elapsed.toDays();
        return "Sincronizado hace " + days + (days == 1 ? " día" : " días");
    }
}
