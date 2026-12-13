package io.github.santiagocst.afkbot;

public enum Profile {
    MOBS("Mobs"),
    FISHING("Pesca"),
    GOLD("Oro / quieto"),
    CUSTOM("Personalizado");

    private final String label;

    Profile(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
