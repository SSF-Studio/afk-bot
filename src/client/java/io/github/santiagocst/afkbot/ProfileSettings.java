package io.github.santiagocst.afkbot;

import com.google.gson.JsonObject;

public final class ProfileSettings {
    public boolean attackEnabled;
    public boolean useEnabled;
    public boolean holdUse;
    public int actionIntervalTicks = 40;
    public boolean movementEnabled;
    public MovementPattern movementPattern = MovementPattern.NONE;
    public int stepTicks = 10;
    public int movementIntervalTicks = 1200;
    public boolean sneakWhileMoving;
    public boolean jumpEnabled;
    public int jumpIntervalTicks = 200;
    public boolean shutdownEnabled;
    public int shutdownAfterTicks = 72000;

    public static ProfileSettings defaults(Profile profile) {
        ProfileSettings settings = new ProfileSettings();
        switch (profile) {
            case MOBS -> {
                settings.attackEnabled = true;
                settings.movementEnabled = true;
                settings.movementPattern = MovementPattern.STRAFE;
            }
            case FISHING -> {
                settings.useEnabled = true;
                settings.actionIntervalTicks = 100;
            }
            case GOLD -> {
                settings.movementEnabled = true;
                settings.movementPattern = MovementPattern.SQUARE;
                settings.stepTicks = 5;
            }
            case CUSTOM -> { }
        }
        return settings;
    }

    public void read(JsonObject json) {
        attackEnabled = ConfigStore.bool(json, "attackEnabled", attackEnabled);
        useEnabled = ConfigStore.bool(json, "useEnabled", useEnabled);
        holdUse = ConfigStore.bool(json, "holdUse", holdUse);
        actionIntervalTicks = ConfigStore.ticks(json, "actionIntervalTicks", actionIntervalTicks);
        movementEnabled = ConfigStore.bool(json, "movementEnabled", movementEnabled);
        movementPattern = ConfigStore.enumValue(json, "movementPattern", MovementPattern.class, movementPattern);
        stepTicks = ConfigStore.ticks(json, "stepTicks", stepTicks);
        movementIntervalTicks = ConfigStore.ticks(json, "movementIntervalTicks", movementIntervalTicks);
        sneakWhileMoving = ConfigStore.bool(json, "sneakWhileMoving", sneakWhileMoving);
        jumpEnabled = ConfigStore.bool(json, "jumpEnabled", jumpEnabled);
        jumpIntervalTicks = ConfigStore.ticks(json, "jumpIntervalTicks", jumpIntervalTicks);
        shutdownEnabled = ConfigStore.bool(json, "shutdownEnabled", shutdownEnabled);
        shutdownAfterTicks = ConfigStore.ticks(json, "shutdownAfterTicks", shutdownAfterTicks);
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("attackEnabled", attackEnabled);
        json.addProperty("useEnabled", useEnabled);
        json.addProperty("holdUse", holdUse);
        json.addProperty("actionIntervalTicks", actionIntervalTicks);
        json.addProperty("movementEnabled", movementEnabled);
        json.addProperty("movementPattern", movementPattern.name());
        json.addProperty("stepTicks", stepTicks);
        json.addProperty("movementIntervalTicks", movementIntervalTicks);
        json.addProperty("sneakWhileMoving", sneakWhileMoving);
        json.addProperty("jumpEnabled", jumpEnabled);
        json.addProperty("jumpIntervalTicks", jumpIntervalTicks);
        json.addProperty("shutdownEnabled", shutdownEnabled);
        json.addProperty("shutdownAfterTicks", shutdownAfterTicks);
        return json;
    }
}
