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
    public boolean antiAfkEnabled;
    public boolean antiAfkCamera = true;
    public boolean antiAfkMovement = true;
    public boolean antiAfkJump = true;
    public boolean antiAfkSneak;
    public int antiAfkMinTicks = 800;
    public int antiAfkMaxTicks = 2400;
    public boolean showHud = true;
    public boolean autoEatEnabled;
    public int foodSlot = 7;
    public int eatAtHunger = 18;
    public boolean autoMendEnabled;

    public BotConfig() {
        for (Profile profile : Profile.values()) {
            profiles.put(profile, ProfileSettings.defaults(profile));
        }
    }

    public ProfileSettings selectedSettings() {
        return profiles.get(selectedProfile);
    }
}
