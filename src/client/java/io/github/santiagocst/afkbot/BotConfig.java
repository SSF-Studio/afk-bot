package io.github.santiagocst.afkbot;

import java.util.ArrayList;
import java.util.List;

public final class BotConfig {
    public int selectedProfile;
    public final List<Profile> profiles = new ArrayList<>();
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
    public boolean rejoinEnabled;
    public String rejoinAddress = "";
    public String rejoinRestartTime = "05:00";
    public int rejoinRestartWaitMinutes = 5;
    public int rejoinDelaySeconds = 60;
    public int rejoinAttempts = 20;
    public boolean rejoinSameSpot = true;

    public BotConfig() {
        profiles.add(new Profile("Mobs", ProfileSettings.mobs()));
        profiles.add(new Profile("Pesca", ProfileSettings.fishing()));
        profiles.add(new Profile("Oro / quieto", ProfileSettings.gold()));
    }

    public Profile selected() {
        selectedProfile = Math.clamp(selectedProfile, 0, profiles.size() - 1);
        return profiles.get(selectedProfile);
    }

    public ProfileSettings selectedSettings() {
        return selected().settings();
    }
}
