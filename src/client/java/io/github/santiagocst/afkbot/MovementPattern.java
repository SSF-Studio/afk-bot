package io.github.santiagocst.afkbot;

public enum MovementPattern {
    NONE("Ninguno"),
    STRAFE("Izquierda / derecha"),
    FORWARD_BACK("Adelante / atrás"),
    SQUARE("Cuadrado");

    private final String label;

    MovementPattern(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
