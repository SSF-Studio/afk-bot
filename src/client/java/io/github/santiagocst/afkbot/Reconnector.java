package io.github.santiagocst.afkbot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;

public final class Reconnector {
    private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId(10000L);
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final int ENTER_DELAY_TICKS = 200;
    private static final int STABLE_TICKS = 6000;

    private enum Phase { IDLE, WAITING, CONNECTING, ENTERING }

    private final ConfigStore store;
    private final Alerts alerts;
    private Phase phase = Phase.IDLE;
    private boolean armed;
    private Screen disconnectScreen;
    private LocalDateTime attemptAt;
    private int attempts;
    private int ticks;
    private int connectedTicks;

    public Reconnector(ConfigStore store, Alerts alerts) {
        this.store = store;
        this.alerts = alerts;
    }

    public boolean busy() {
        return phase != Phase.IDLE;
    }

    public void arm(Minecraft client) {
        BotConfig config = store.config();
        armed = config.rejoinEnabled;
        phase = Phase.IDLE;
        connectedTicks = 0;
        ServerData current = client.getCurrentServer();
        if (armed && config.rejoinAddress.isBlank() && current != null) {
            config.rejoinAddress = current.ip;
            store.save();
        }
    }

    public void disarm() {
        armed = false;
        phase = Phase.IDLE;
        attempts = 0;
    }

    public void tick(Minecraft client, Consumer<Minecraft> resume) {
        if (!armed) {
            return;
        }
        BotConfig config = store.config();
        if (!config.rejoinEnabled) {
            disarm();
            return;
        }
        Screen screen = Compat.screen(client);
        switch (phase) {
            case IDLE -> watch(client, screen);
            case WAITING -> waitForAttempt(client, screen);
            case CONNECTING -> {
                if (screen instanceof DisconnectedScreen && screen != disconnectScreen) {
                    schedule(client, screen);
                } else if (leftByPlayer(screen)) {
                    cancel(client);
                } else if (ready(client)) {
                    phase = Phase.ENTERING;
                    ticks = 0;
                    toast(client, Lang.tr("rejoin.inside"));
                }
            }
            case ENTERING -> {
                if (screen instanceof DisconnectedScreen) {
                    schedule(client, screen);
                } else if (leftByPlayer(screen)) {
                    cancel(client);
                } else if (ready(client) && ++ticks >= ENTER_DELAY_TICKS) {
                    phase = Phase.IDLE;
                    connectedTicks = 0;
                    resume.accept(client);
                }
            }
        }
    }

    private static boolean ready(Minecraft client) {
        return client.player != null && client.level != null && client.getConnection() != null
                && Compat.clientLoaded(client) && Compat.screen(client) == null
                && !Compat.overlay(client);
    }

    private void watch(Minecraft client, Screen screen) {
        if (client.level != null) {
            if (++connectedTicks >= STABLE_TICKS) {
                attempts = 0;
            }
            return;
        }
        if (leftByPlayer(screen)) {
            disarm();
        } else if (screen instanceof DisconnectedScreen) {
            if (store.config().rejoinAddress.isBlank()) {
                toast(client, Lang.tr("rejoin.missing_ip"));
                disarm();
                return;
            }
            schedule(client, screen);
        }
    }

    private static boolean leftByPlayer(Screen screen) {
        return screen instanceof TitleScreen || screen instanceof JoinMultiplayerScreen;
    }

    private void schedule(Minecraft client, Screen screen) {
        int limit = store.config().rejoinAttempts;
        if (limit > 0 && attempts >= limit) {
            Component exhausted = Lang.tr("rejoin.attempts_exhausted", limit);
            toast(client, exhausted);
            alerts.notice(client, store.config(), exhausted);
            disarm();
            return;
        }
        disconnectScreen = screen;
        attemptAt = LocalDateTime.now().plusSeconds(store.config().rejoinDelaySeconds);
        phase = Phase.WAITING;
        ticks = 0;
        toast(client, waitingMessage());
    }

    private Component waitingMessage() {
        return Lang.tr("rejoin.waiting", attemptAt.format(CLOCK));
    }

    private void waitForAttempt(Minecraft client, Screen screen) {
        if (screen != disconnectScreen) {
            cancel(client);
            return;
        }
        if (LocalDateTime.now().isBefore(attemptAt)) {
            if (++ticks % 80 == 0) {
                show(client, waitingMessage());
            }
            return;
        }
        attempts++;
        phase = Phase.CONNECTING;
        connect(client, store.config().rejoinAddress.strip());
    }

    private void cancel(Minecraft client) {
        disarm();
        toast(client, Lang.tr("rejoin.cancelled"));
    }

    private void connect(Minecraft client, String address) {
        AfkBotClient.LOGGER.info("AFK Bot: rejoin attempt {}", attempts);
        ServerList servers = new ServerList(client);
        servers.load();
        ServerData data = servers.get(address);
        if (data == null) {
            data = new ServerData("AFK Bot", address, ServerData.Type.OTHER);
        }
        Compat.connect(client, ServerAddress.parseString(address), data);
    }

    private void toast(Minecraft client, Component message) {
        AfkBotClient.LOGGER.info("AFK Bot: {}", message.getString());
        show(client, message);
    }

    private void show(Minecraft client, Component message) {
        Compat.toast(client, TOAST, Component.literal("AFK Bot"), message);
    }
}
