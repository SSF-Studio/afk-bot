package io.github.santiagocst.afkbot;

import net.minecraft.network.chat.Component;

public enum MovementPattern {
    NONE("none"),
    STRAFE("strafe"),
    FORWARD_BACK("forward_back"),
    SQUARE("square");

    private final String key;

    MovementPattern(String key) {
        this.key = key;
    }

    public Component label() {
        return Lang.tr("pattern." + key);
    }
}
