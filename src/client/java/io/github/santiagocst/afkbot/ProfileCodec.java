package io.github.santiagocst.afkbot;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class ProfileCodec {
    private static final String PREFIX = "AFKBOT1:";
    private static final int MAX_LENGTH = 6000;

    private ProfileCodec() { }

    public static String encode(Profile profile) {
        JsonObject json = profile.settings().toJson();
        json.addProperty("name", profile.name());
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static Profile decode(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.strip();
        if (!trimmed.startsWith(PREFIX) || trimmed.length() > MAX_LENGTH) {
            return null;
        }
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(trimmed.substring(PREFIX.length()));
            JsonObject json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            String name = ConfigStore.text(json, "name", "").replaceAll("[\\p{Cntrl}§]", "").strip();
            if (name.isEmpty()) {
                return null;
            }
            if (name.length() > Profile.MAX_NAME_LENGTH) {
                name = name.substring(0, Profile.MAX_NAME_LENGTH).strip();
            }
            ProfileSettings settings = new ProfileSettings();
            settings.read(json);
            return new Profile(name, settings);
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
