package io.github.santiagocst.afkbot;

import net.minecraft.network.chat.Component;

import java.util.Map;

public final class Profile {
    public static final int MAX_NAME_LENGTH = 24;
    private static final Map<String, String> LEGACY_NAMES = Map.of(
            "Mobs", "mobs", "Pesca", "fishing", "Oro / quieto", "gold", "Fishing", "fishing", "Gold / idle", "gold");

    private String name;
    private String key;
    private final ProfileSettings settings;

    public Profile(String name, ProfileSettings settings) {
        this.name = name;
        this.settings = settings;
    }

    public static Profile factory(String key, ProfileSettings settings) {
        Profile profile = new Profile("", settings);
        profile.key = key;
        return profile;
    }

    public static Profile restored(String name, String key, ProfileSettings settings) {
        if (key != null && LEGACY_NAMES.containsValue(key)) {
            return factory(key, settings);
        }
        String legacyKey = LEGACY_NAMES.get(name);
        return legacyKey == null ? new Profile(name, settings) : factory(legacyKey, settings);
    }

    public String name() {
        return key == null ? name : Lang.tr("profile." + key).getString();
    }

    public Component displayName() {
        return key == null ? Component.literal(name) : Lang.tr("profile." + key);
    }

    public String key() {
        return key;
    }

    public void rename(String newName) {
        name = newName;
        key = null;
    }

    public ProfileSettings settings() {
        return settings;
    }
}
