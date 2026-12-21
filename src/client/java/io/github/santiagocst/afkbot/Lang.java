package io.github.santiagocst.afkbot;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class Lang {
    private Lang() { }

    public static MutableComponent tr(String key, Object... arguments) {
        return Component.translatable("afkbot." + key, arguments);
    }
}
