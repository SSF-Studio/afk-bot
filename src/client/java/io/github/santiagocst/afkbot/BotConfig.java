package io.github.santiagocst.afkbot;

import java.util.EnumMap;
import java.util.Map;

public final class BotConfig {
    public Profile selectedProfile = Profile.MOBS;
    public final Map<Profile, ProfileSettings> profiles = new EnumMap<>(Profile.class);
    public boolean stopOnLowHealth = true;
    public double healthThreshold = 6.0;
    public boolean stopOnLowDurability = true;
    public boolean stopOnDisconnect = true;
    public boolean stopOnDimensionChange = true;
    public boolean stopOnDrift = true;
    public double maxDriftBlocks = 1.5;
    public boolean respawnAndBack;

    public BotConfig() {
        for (Profile profile : Profile.values()) {
            profiles.put(profile, ProfileSettings.defaults(profile));
        }
    }

    public ProfileSettings selectedSettings() {
        return profiles.get(selectedProfile);
    }
}
