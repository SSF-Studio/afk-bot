package io.github.santiagocst.afkbot;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

public final class ConfigStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path path = FabricLoader.getInstance().getConfigDir().resolve("afkbot.json");
    private final BotConfig config = new BotConfig();

    public BotConfig config() {
        return config;
    }

    public void load() {
        if (!Files.exists(path)) {
            save();
            return;
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
            config.stopOnLowHealth = bool(root, "stopOnLowHealth", config.stopOnLowHealth);
            config.healthThreshold = decimal(root, "healthThreshold", config.healthThreshold, 0.5, 20.0);
            config.stopOnLowDurability = bool(root, "stopOnLowDurability", config.stopOnLowDurability);
            config.stopOnDisconnect = bool(root, "stopOnDisconnect", config.stopOnDisconnect);
            config.stopOnDimensionChange = bool(root, "stopOnDimensionChange", config.stopOnDimensionChange);
            config.stopOnDrift = bool(root, "stopOnDrift", config.stopOnDrift);
            config.maxDriftBlocks = decimal(root, "maxDriftBlocks", config.maxDriftBlocks, 0.1, 16.0);
            config.respawnAndBack = bool(root, "respawnAndBack", config.respawnAndBack);
            config.antiAfkEnabled = bool(root, "antiAfkEnabled", config.antiAfkEnabled);
            config.antiAfkCamera = bool(root, "antiAfkCamera", config.antiAfkCamera);
            config.antiAfkMovement = bool(root, "antiAfkMovement", config.antiAfkMovement);
            config.antiAfkJump = bool(root, "antiAfkJump", config.antiAfkJump);
            config.antiAfkSneak = bool(root, "antiAfkSneak", config.antiAfkSneak);
            config.autoMendEnabled = bool(root, "autoMendEnabled", config.autoMendEnabled);
            config.showHud = bool(root, "showHud", config.showHud);
            config.autoEatEnabled = bool(root, "autoEatEnabled", config.autoEatEnabled);
            int foodSlot = ticks(root, "foodSlot", config.foodSlot);
            if (foodSlot <= 9) {
                config.foodSlot = foodSlot;
            }
            int eatAtHunger = ticks(root, "eatAtHunger", config.eatAtHunger);
            if (eatAtHunger <= 19) {
                config.eatAtHunger = eatAtHunger;
            }
            int antiAfkMinTicks = ticks(root, "antiAfkMinTicks", config.antiAfkMinTicks);
            int antiAfkMaxTicks = ticks(root, "antiAfkMaxTicks", config.antiAfkMaxTicks);
            if (antiAfkMinTicks >= 20 && antiAfkMinTicks <= antiAfkMaxTicks) {
                config.antiAfkMinTicks = antiAfkMinTicks;
                config.antiAfkMaxTicks = antiAfkMaxTicks;
            }
            config.rejoinEnabled = bool(root, "rejoinEnabled", config.rejoinEnabled);
            config.rejoinAddress = text(root, "rejoinAddress", config.rejoinAddress);
            config.rejoinDelaySeconds = whole(root, "rejoinDelaySeconds", config.rejoinDelaySeconds, 5, 3600);
            config.rejoinAttempts = whole(root, "rejoinAttempts", config.rejoinAttempts, 0, 100000);
            config.rejoinSameSpot = bool(root, "rejoinSameSpot", config.rejoinSameSpot);
            config.alertSound = bool(root, "alertSound", config.alertSound);
            config.alertWebhookEnabled = bool(root, "alertWebhookEnabled", config.alertWebhookEnabled);
            String webhook = text(root, "alertWebhookUrl", "").strip();
            config.alertWebhookUrl = Alerts.validWebhook(webhook) ? webhook : "";
            config.stopOnNearbyPlayer = bool(root, "stopOnNearbyPlayer", config.stopOnNearbyPlayer);
            config.nearbyPlayerRadius = decimal(root, "nearbyPlayerRadius", config.nearbyPlayerRadius, 2.0, 128.0);
            config.nearbyDisconnect = bool(root, "nearbyDisconnect", config.nearbyDisconnect);
            String ignored = text(root, "nearbyIgnored", "");
            config.nearbyIgnored = ignored.length() > 120 ? ignored.substring(0, 120) : ignored;
            config.alertMention = bool(root, "alertMention", config.alertMention);
            String words = text(root, "mentionWords", config.mentionWords);
            config.mentionWords = words.length() > 120 ? words.substring(0, 120) : words;
            config.alertSummary = bool(root, "alertSummary", config.alertSummary);
            config.inventoryAlert = bool(root, "inventoryAlert", config.inventoryAlert);
            config.inventoryFreeSlots = whole(root, "inventoryFreeSlots", config.inventoryFreeSlots, 0, 35);
            config.inventoryStop = bool(root, "inventoryStop", config.inventoryStop);
            readProfiles(root);
        } catch (IOException | RuntimeException exception) {
            AfkBotClient.LOGGER.warn("Corrupt config; using defaults: {}", path, exception);
            resetDefaults();
        }
    }

    private void readProfiles(JsonObject root) {
        JsonElement profiles = root.get("profiles");
        if (profiles == null) {
            return;
        }
        if (profiles.isJsonArray()) {
            List<Profile> loaded = new ArrayList<>();
            for (JsonElement entry : profiles.getAsJsonArray()) {
                if (entry.isJsonObject() && (!text(entry.getAsJsonObject(), "name", "").isBlank()
                        || text(entry.getAsJsonObject(), "key", null) != null)) {
                    ProfileSettings settings = new ProfileSettings();
                    settings.read(entry.getAsJsonObject());
                    loaded.add(Profile.restored(text(entry.getAsJsonObject(), "name", ""), text(entry.getAsJsonObject(), "key", null), settings));
                }
            }
            if (!loaded.isEmpty()) {
                config.profiles.clear();
                config.profiles.addAll(loaded);
            }
            config.selectedProfile = whole(root, "selectedProfile", 0, 0, config.profiles.size() - 1);
        } else if (profiles.isJsonObject()) {
            migrate(root, profiles.getAsJsonObject());
        }
    }

    private void migrate(JsonObject root, JsonObject old) {
        String[] keys = {"MOBS", "FISHING", "GOLD"};
        for (int index = 0; index < keys.length; index++) {
            JsonElement entry = old.get(keys[index]);
            if (entry != null && entry.isJsonObject()) {
                config.profiles.get(index).settings().read(entry.getAsJsonObject());
            }
        }
        String selected = text(root, "selectedProfile", keys[0]);
        ProfileSettings custom = new ProfileSettings();
        JsonElement entry = old.get("CUSTOM");
        if (entry != null && entry.isJsonObject()) {
            custom.read(entry.getAsJsonObject());
        }
        if (selected.equals("CUSTOM") || !custom.toJson().equals(new ProfileSettings().toJson())) {
            config.profiles.add(new Profile("Custom", custom));
        }
        config.selectedProfile = switch (selected) {
            case "FISHING" -> 1;
            case "GOLD" -> 2;
            case "CUSTOM" -> 3;
            default -> 0;
        };
    }

    private void resetDefaults() {
        BotConfig defaults = new BotConfig();
        config.selectedProfile = defaults.selectedProfile;
        config.profiles.clear();
        config.profiles.addAll(defaults.profiles);
        config.stopOnLowHealth = defaults.stopOnLowHealth;
        config.healthThreshold = defaults.healthThreshold;
        config.stopOnLowDurability = defaults.stopOnLowDurability;
        config.stopOnDisconnect = defaults.stopOnDisconnect;
        config.stopOnDimensionChange = defaults.stopOnDimensionChange;
        config.stopOnDrift = defaults.stopOnDrift;
        config.maxDriftBlocks = defaults.maxDriftBlocks;
        config.respawnAndBack = defaults.respawnAndBack;
        config.antiAfkEnabled = defaults.antiAfkEnabled;
        config.antiAfkCamera = defaults.antiAfkCamera;
        config.antiAfkMovement = defaults.antiAfkMovement;
        config.antiAfkJump = defaults.antiAfkJump;
        config.antiAfkSneak = defaults.antiAfkSneak;
        config.autoMendEnabled = defaults.autoMendEnabled;
        config.antiAfkMinTicks = defaults.antiAfkMinTicks;
        config.antiAfkMaxTicks = defaults.antiAfkMaxTicks;
        config.showHud = defaults.showHud;
        config.autoEatEnabled = defaults.autoEatEnabled;
        config.foodSlot = defaults.foodSlot;
        config.eatAtHunger = defaults.eatAtHunger;
        config.rejoinEnabled = defaults.rejoinEnabled;
        config.rejoinAddress = defaults.rejoinAddress;
        config.rejoinDelaySeconds = defaults.rejoinDelaySeconds;
        config.rejoinAttempts = defaults.rejoinAttempts;
        config.rejoinSameSpot = defaults.rejoinSameSpot;
        config.alertSound = defaults.alertSound;
        config.alertWebhookEnabled = defaults.alertWebhookEnabled;
        config.alertWebhookUrl = defaults.alertWebhookUrl;
        config.stopOnNearbyPlayer = defaults.stopOnNearbyPlayer;
        config.nearbyPlayerRadius = defaults.nearbyPlayerRadius;
        config.nearbyDisconnect = defaults.nearbyDisconnect;
        config.nearbyIgnored = defaults.nearbyIgnored;
        config.alertMention = defaults.alertMention;
        config.mentionWords = defaults.mentionWords;
        config.alertSummary = defaults.alertSummary;
        config.inventoryAlert = defaults.inventoryAlert;
        config.inventoryFreeSlots = defaults.inventoryFreeSlots;
        config.inventoryStop = defaults.inventoryStop;
    }

    public void save() {
        JsonObject root = new JsonObject();
        root.addProperty("selectedProfile", config.selectedProfile);
        root.addProperty("rejoinEnabled", config.rejoinEnabled);
        root.addProperty("rejoinAddress", config.rejoinAddress);
        root.addProperty("rejoinDelaySeconds", config.rejoinDelaySeconds);
        root.addProperty("rejoinAttempts", config.rejoinAttempts);
        root.addProperty("rejoinSameSpot", config.rejoinSameSpot);
        root.addProperty("stopOnLowHealth", config.stopOnLowHealth);
        root.addProperty("healthThreshold", config.healthThreshold);
        root.addProperty("stopOnLowDurability", config.stopOnLowDurability);
        root.addProperty("stopOnDisconnect", config.stopOnDisconnect);
        root.addProperty("stopOnDimensionChange", config.stopOnDimensionChange);
        root.addProperty("stopOnDrift", config.stopOnDrift);
        root.addProperty("maxDriftBlocks", config.maxDriftBlocks);
        root.addProperty("respawnAndBack", config.respawnAndBack);
        root.addProperty("antiAfkEnabled", config.antiAfkEnabled);
        root.addProperty("antiAfkCamera", config.antiAfkCamera);
        root.addProperty("antiAfkMovement", config.antiAfkMovement);
        root.addProperty("antiAfkJump", config.antiAfkJump);
        root.addProperty("antiAfkSneak", config.antiAfkSneak);
        root.addProperty("autoMendEnabled", config.autoMendEnabled);
        root.addProperty("antiAfkMinTicks", config.antiAfkMinTicks);
        root.addProperty("antiAfkMaxTicks", config.antiAfkMaxTicks);
        root.addProperty("showHud", config.showHud);
        root.addProperty("autoEatEnabled", config.autoEatEnabled);
        root.addProperty("foodSlot", config.foodSlot);
        root.addProperty("eatAtHunger", config.eatAtHunger);
        root.addProperty("alertSound", config.alertSound);
        root.addProperty("alertWebhookEnabled", config.alertWebhookEnabled);
        root.addProperty("alertWebhookUrl", config.alertWebhookUrl);
        root.addProperty("stopOnNearbyPlayer", config.stopOnNearbyPlayer);
        root.addProperty("nearbyPlayerRadius", config.nearbyPlayerRadius);
        root.addProperty("nearbyDisconnect", config.nearbyDisconnect);
        root.addProperty("nearbyIgnored", config.nearbyIgnored);
        root.addProperty("alertMention", config.alertMention);
        root.addProperty("mentionWords", config.mentionWords);
        root.addProperty("alertSummary", config.alertSummary);
        root.addProperty("inventoryAlert", config.inventoryAlert);
        root.addProperty("inventoryFreeSlots", config.inventoryFreeSlots);
        root.addProperty("inventoryStop", config.inventoryStop);
        JsonArray profiles = new JsonArray();
        for (Profile profile : config.profiles) {
            JsonObject entry = profile.settings().toJson();
            entry.addProperty("name", profile.name());
            if (profile.key() != null) {
                entry.addProperty("key", profile.key());
            }
            profiles.add(entry);
        }
        root.add("profiles", profiles);
        Path temporary = path.resolveSibling("afkbot.json.tmp");
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(temporary, GSON.toJson(root), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            AfkBotClient.LOGGER.error("Could not save config: {}", path, exception);
        }
    }

    static String text(JsonObject json, String key, String fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString() : fallback;
    }

    static int whole(JsonObject json, String key, int fallback, int min, int max) {
        return (int) Math.round(decimal(json, key, fallback, min, max));
    }

    static boolean bool(JsonObject json, String key, boolean fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()
                ? element.getAsBoolean() : fallback;
    }

    static int ticks(JsonObject json, String key, int fallback) {
        JsonElement element = json.get(key);
        try {
            if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
                int value = element.getAsBigDecimal().intValueExact();
                if (value >= 1 && value <= 1_728_000) {
                    return value;
                }
            }
        } catch (RuntimeException ignored) { }
        return fallback;
    }

    static double decimal(JsonObject json, String key, double fallback, double min, double max) {
        JsonElement element = json.get(key);
        try {
            if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
                double value = element.getAsDouble();
                if (Double.isFinite(value) && value >= min && value <= max) {
                    return value;
                }
            }
        } catch (RuntimeException ignored) { }
        return fallback;
    }

    static <T extends Enum<T>> T enumValue(JsonObject json, String key, Class<T> type, T fallback) {
        JsonElement element = json.get(key);
        try {
            if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
                return Enum.valueOf(type, element.getAsString());
            }
        } catch (RuntimeException ignored) { }
        return fallback;
    }
}
