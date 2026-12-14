package io.github.santiagocst.afkbot;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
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
            config.selectedProfile = enumValue(root, "selectedProfile", Profile.class, config.selectedProfile);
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
            JsonElement profiles = root.get("profiles");
            if (profiles != null && profiles.isJsonObject()) {
                JsonObject profileJson = profiles.getAsJsonObject();
                for (Profile profile : Profile.values()) {
                    JsonElement entry = profileJson.get(profile.name());
                    if (entry != null && entry.isJsonObject()) {
                        config.profiles.get(profile).read(entry.getAsJsonObject());
                    }
                }
            }
        } catch (IOException | RuntimeException exception) {
            AfkBotClient.LOGGER.warn("Config dañada; se usan valores por defecto: {}", path, exception);
            resetDefaults();
        }
    }

    private void resetDefaults() {
        BotConfig defaults = new BotConfig();
        config.selectedProfile = defaults.selectedProfile;
        config.profiles.clear();
        config.profiles.putAll(defaults.profiles);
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
    }

    public void save() {
        JsonObject root = new JsonObject();
        root.addProperty("selectedProfile", config.selectedProfile.name());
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
        JsonObject profiles = new JsonObject();
        for (Profile profile : Profile.values()) {
            profiles.add(profile.name(), config.profiles.get(profile).toJson());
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
            AfkBotClient.LOGGER.error("No se pudo guardar la configuración: {}", path, exception);
        }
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
