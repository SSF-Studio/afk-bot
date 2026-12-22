package io.github.santiagocst.afkbot;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class Alerts {
    private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId(10000L);
    private static final float[] ALARM_PITCHES = {0.9F, 1.2F, 1.6F};
    private static final int ALARM_GAP_TICKS = 6;
    private static final int WEBHOOK_COOLDOWN_TICKS = 300;
    private static final int MAX_CONTENT_LENGTH = 1800;
    private static final Set<String> WEBHOOK_HOSTS = Set.of(
            "discord.com", "discordapp.com", "ptb.discord.com", "canary.discord.com");

    private enum Channel { STOP, NOTICE, CHAT }

    private final Map<Channel, Long> lastSent = new EnumMap<>(Channel.class);
    private HttpClient http;
    private long ticks;
    private int alarmStep = -1;
    private int alarmWait;

    public static boolean validWebhook(String value) {
        if (value.isEmpty()) {
            return true;
        }
        try {
            URI uri = new URI(value);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && uri.getUserInfo() == null && uri.getPort() == -1
                    && host != null && WEBHOOK_HOSTS.contains(host.toLowerCase(Locale.ROOT))
                    && uri.getPath() != null && uri.getPath().startsWith("/api/webhooks/");
        } catch (URISyntaxException exception) {
            return false;
        }
    }

    public void tick(Minecraft client) {
        ticks++;
        if (alarmStep < 0) {
            return;
        }
        if (alarmWait > 0) {
            alarmWait--;
            return;
        }
        Compat.alarm(client, ALARM_PITCHES[alarmStep]);
        if (++alarmStep >= ALARM_PITCHES.length) {
            alarmStep = -1;
        } else {
            alarmWait = ALARM_GAP_TICKS;
        }
    }

    public void stopped(Minecraft client, BotConfig config, Component reason, String profile, String elapsed,
                        float health, Component summary) {
        sound(config);
        String text = Lang.tr("alert.webhook_stopped", reason, profile, elapsed,
                String.format(Locale.ROOT, "%.1f", health)).getString();
        webhook(config, summary == null ? text : text + "\n" + summary.getString(), Channel.STOP);
    }

    public void notice(Minecraft client, BotConfig config, Component message) {
        sound(config);
        webhook(config, Lang.tr("alert.webhook_notice", message).getString(), Channel.NOTICE);
    }

    public void mention(Minecraft client, BotConfig config, Component message) {
        Long last = lastSent.get(Channel.CHAT);
        if (last != null && ticks - last < WEBHOOK_COOLDOWN_TICKS) {
            return;
        }
        sound(config);
        Compat.toast(client, TOAST, Component.literal("AFK Bot"), message);
        AfkBotClient.LOGGER.info("AFK Bot: chat alert raised");
        webhook(config, Lang.tr("alert.webhook_notice", message).getString(), Channel.CHAT);
        lastSent.put(Channel.CHAT, ticks);
    }

    public void test(Minecraft client, BotConfig config) {
        sound(config);
        if (config.alertWebhookUrl.isEmpty() || !validWebhook(config.alertWebhookUrl)) {
            Compat.toast(client, TOAST, Component.literal("AFK Bot"), Lang.tr("alert.test_missing"));
            return;
        }
        webhook(config, Lang.tr("alert.webhook_test").getString(), null);
        Compat.toast(client, TOAST, Component.literal("AFK Bot"), Lang.tr("alert.test_sent"));
    }

    private void sound(BotConfig config) {
        if (config.alertSound) {
            alarmStep = 0;
            alarmWait = 0;
        }
    }

    private void webhook(BotConfig config, String text, Channel channel) {
        if (channel != null && !config.alertWebhookEnabled || config.alertWebhookUrl.isEmpty()
                || !validWebhook(config.alertWebhookUrl)) {
            return;
        }
        if (channel != null) {
            Long last = lastSent.get(channel);
            if (last != null && ticks - last < WEBHOOK_COOLDOWN_TICKS) {
                return;
            }
            lastSent.put(channel, ticks);
        }
        JsonObject mentions = new JsonObject();
        mentions.add("parse", new JsonArray());
        JsonObject body = new JsonObject();
        body.addProperty("username", "AFK Bot");
        body.addProperty("content", text.length() > MAX_CONTENT_LENGTH ? text.substring(0, MAX_CONTENT_LENGTH) : text);
        body.add("allowed_mentions", mentions);
        if (http == null) {
            http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(config.alertWebhookUrl))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();
        http.sendAsync(request, HttpResponse.BodyHandlers.discarding()).whenComplete((response, error) -> {
            if (error != null) {
                AfkBotClient.LOGGER.warn("Webhook request failed: {}", error.getClass().getSimpleName());
            } else if (response.statusCode() >= 300) {
                AfkBotClient.LOGGER.warn("Webhook rejected the request: HTTP {}", response.statusCode());
            }
        });
    }
}
