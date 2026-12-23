package org.gipsybuho.recetasfamiliares.ui.state;

/** Cuenta atrás de un paso de la receta. Quien la usa llama a {@link #tick()} cada segundo. */
public final class KitchenTimer {

    private int total;
    private int left;
    private boolean running;

    public KitchenTimer(int minutes) {
        total = minutes * 60;
        left = total;
    }

    public int total() { return total; }

    public int left() { return left; }

    public boolean running() { return running; }

    public boolean done() { return left == 0; }

    /** @return true en el segundo en que se cumple */
    public boolean tick() {
        if (!running) return false;
        left--;
        if (left > 0) return false;
        running = false;
        return true;
    }

    /** Empieza, para o sigue. Si ya se había cumplido, vuelve a empezar desde el principio. */
    public void toggle() {
        if (done()) left = total;
        running = !running;
    }

    public void addMinute() {
        total += 60;
        left += 60;
    }

    /** Lo que hará {@link #toggle()}, para el rótulo del botón. */
    public String action() {
        if (running) return "Pausa";
        if (done()) return "Otra vez";
        return left < total ? "Seguir" : "Empezar";
    }

    public static String clock(int seconds) {
        return "%02d:%02d".formatted(seconds / 60, seconds % 60);
    }
}
