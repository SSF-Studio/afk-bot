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
    public int rejoinDelaySeconds = 60;
    public int rejoinAttempts = 20;
    public boolean rejoinSameSpot = true;
    public boolean alertSound = true;
    public boolean alertWebhookEnabled;
    public String alertWebhookUrl = "";
    public boolean stopOnNearbyPlayer;
    public double nearbyPlayerRadius = 16.0;
    public boolean nearbyDisconnect;
    public String nearbyIgnored = "";
    public boolean alertMention;
    public String mentionWords = "-> me";
    public boolean alertSummary = true;
    public boolean inventoryAlert;
    public int inventoryFreeSlots = 3;
    public boolean inventoryStop;

    public BotConfig() {
        profiles.add(Profile.factory("mobs", ProfileSettings.mobs()));
        profiles.add(Profile.factory("fishing", ProfileSettings.fishing()));
        profiles.add(Profile.factory("gold", ProfileSettings.gold()));
    }

    public Profile selected() {
        selectedProfile = Math.clamp(selectedProfile, 0, profiles.size() - 1);
        return profiles.get(selectedProfile);
    }

    public ProfileSettings selectedSettings() {
        return selected().settings();
    }
}
