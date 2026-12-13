package io.github.santiagocst.afkbot;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.santiagocst.afkbot.mixin.KeyMappingAccess;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

public final class BotEngine {
    private static final SystemToast.SystemToastId STOP_TOAST = new SystemToast.SystemToastId(10000L);

    public enum State { STOPPED, RUNNING, PAUSED }

    private final ConfigStore store;
    private final KeyMapping menuFirst;
    private final KeyMapping menuSecond;
    private final Set<KeyMapping> ownedKeys = Collections.newSetFromMap(new IdentityHashMap<>());
    private State state = State.STOPPED;
    private Profile activeProfile = Profile.MOBS;
    private long elapsedTicks;
    private Vec3 origin;
    private ResourceKey<Level> startingDimension;
    private String stopReason = "";
    private boolean comboLatched;
    private boolean savedPauseOnLostFocus;
    private boolean changedPauseSetting;

    public BotEngine(ConfigStore store, KeyMapping menuFirst, KeyMapping menuSecond) {
        this.store = store;
        this.menuFirst = menuFirst;
        this.menuSecond = menuSecond;
    }

    public State state() {
        return state;
    }

    public String stopReason() {
        return stopReason;
    }

    public void tick(Minecraft client) {
        boolean bothDown = !menuFirst.isUnbound() && !menuSecond.isUnbound()
                && !menuFirst.same(menuSecond) && menuFirst.isDown() && menuSecond.isDown();
        if (!physicalDown(menuFirst) || !physicalDown(menuSecond)) {
            comboLatched = false;
        }
        if (bothDown && !comboLatched && client.gui.screen() == null) {
            comboLatched = true;
            openMenu(client);
            return;
        }
        if (state != State.RUNNING) {
            return;
        }
        try {
            runTick(client);
        } catch (RuntimeException exception) {
            AfkBotClient.LOGGER.error("AFK Bot falló; se liberan las teclas", exception);
            stop(client, "Error interno");
        }
    }

    private void runTick(Minecraft client) {
        BotConfig config = store.config();
        if (client.player == null || client.level == null || client.getConnection() == null || client.gameMode == null) {
            if (config.stopOnDisconnect) {
                stop(client, "Desconexión del servidor");
            } else {
                pause(client, "Desconectado");
            }
            return;
        }
        if (client.gui.screen() != null || client.gui.overlay() != null) {
            stop(client, "Otra pantalla abierta");
            return;
        }
        if (client.player.isDeadOrDying()) {
            stop(client, "El jugador murió");
            return;
        }

        ProfileSettings settings = config.profiles.get(activeProfile);
        if (config.stopOnLowHealth && client.player.getHealth() < config.healthThreshold) {
            stop(client, "Vida bajo el umbral");
            return;
        }
        if (config.stopOnLowDurability && (settings.attackEnabled || settings.useEnabled)
                && (aboutToBreak(client.player.getMainHandItem()) || aboutToBreak(client.player.getOffhandItem()))) {
            stop(client, "Herramienta o caña por romperse");
            return;
        }
        if (config.stopOnDimensionChange && !client.level.dimension().equals(startingDimension)) {
            stop(client, "Cambio de dimensión");
            return;
        }
        if (config.stopOnDrift && driftSquared(client.player.position()) > config.maxDriftBlocks * config.maxDriftBlocks) {
            stop(client, "Posición fuera del límite");
            return;
        }

        elapsedTicks++;
        if (settings.shutdownEnabled && elapsedTicks >= settings.shutdownAfterTicks) {
            stop(client, "Temporizador de apagado");
            return;
        }

        Movement movement = movementAt(settings);
        hold(client.options.keyLeft, movement == Movement.LEFT);
        hold(client.options.keyRight, movement == Movement.RIGHT);
        hold(client.options.keyUp, movement == Movement.FORWARD);
        hold(client.options.keyDown, movement == Movement.BACK);
        hold(client.options.keyShift, settings.sneakWhileMoving && movement != Movement.NONE);
        hold(client.options.keyJump, settings.jumpEnabled && elapsedTicks % settings.jumpIntervalTicks == 0);
        hold(client.options.keyUse, settings.useEnabled && settings.holdUse);

        if ((elapsedTicks - 1) % settings.actionIntervalTicks == 0) {
            if (settings.attackEnabled) {
                click(client.options.keyAttack);
            }
            if (settings.useEnabled && !settings.holdUse) {
                click(client.options.keyUse);
            }
        }
    }

    private static boolean aboutToBreak(ItemStack stack) {
        return !stack.isEmpty() && stack.nextDamageWillBreak();
    }

    private double driftSquared(Vec3 position) {
        return position.distanceToSqr(origin);
    }

    private static boolean physicalDown(KeyMapping mapping) {
        if (mapping.isUnbound()) {
            return false;
        }
        InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(mapping);
        return key.getType() == InputConstants.Type.KEYBOARD
                ? InputConstants.isKeyDown(key.getValue()) : mapping.isDown();
    }

    private Movement movementAt(ProfileSettings settings) {
        if (!settings.movementEnabled) {
            return Movement.NONE;
        }
        long tick = elapsedTicks - 1;
        return switch (settings.movementPattern) {
            case NONE -> Movement.NONE;
            case STRAFE -> (tick / settings.stepTicks) % 2 == 0 ? Movement.LEFT : Movement.RIGHT;
            case FORWARD_BACK -> (tick / settings.stepTicks) % 2 == 0 ? Movement.FORWARD : Movement.BACK;
            case SQUARE -> {
                long period = Math.max(settings.movementIntervalTicks, 4L * settings.stepTicks);
                long phase = tick % period / settings.stepTicks;
                yield switch ((int) phase) {
                    case 0 -> Movement.FORWARD;
                    case 1 -> Movement.RIGHT;
                    case 2 -> Movement.BACK;
                    case 3 -> Movement.LEFT;
                    default -> Movement.NONE;
                };
            }
        };
    }

    private void hold(KeyMapping mapping, boolean down) {
        KeyMappingAccess access = (KeyMappingAccess) mapping;
        if (down) {
            access.afkbot$setDownDirect(true);
            ownedKeys.add(mapping);
        } else if (ownedKeys.remove(mapping)) {
            access.afkbot$setDownDirect(false);
        }
    }

    private static void click(KeyMapping mapping) {
        KeyMappingAccess access = (KeyMappingAccess) mapping;
        access.afkbot$setClickCount(access.afkbot$getClickCount() + 1);
    }

    public void openMenu(Minecraft client) {
        if (state == State.RUNNING) {
            pause(client);
        } else {
            releaseKeys();
        }
        client.gui.setScreen(new AfkScreen(store, this));
    }

    public void start(Minecraft client) {
        if (client.player == null || client.level == null || client.getConnection() == null) {
            stop(client, "Entra primero a un mundo o servidor");
            return;
        }
        releaseKeys();
        restorePauseSetting(client);
        activeProfile = store.config().selectedProfile;
        origin = client.player.position();
        startingDimension = client.level.dimension();
        elapsedTicks = 0;
        stopReason = "";
        savedPauseOnLostFocus = client.options.pauseOnLostFocus;
        changedPauseSetting = true;
        client.options.pauseOnLostFocus = false;
        state = State.RUNNING;
        AfkBotClient.LOGGER.info("AFK Bot iniciado: {}", activeProfile.label());
    }

    public void pause(Minecraft client) {
        pause(client, "Menú abierto");
    }

    private void pause(Minecraft client, String reason) {
        if (state == State.RUNNING) {
            state = State.PAUSED;
            releaseKeys();
            restorePauseSetting(client);
            stopReason = reason;
            AfkBotClient.LOGGER.info("AFK Bot pausado: {}", reason);
        }
    }

    public void stop(Minecraft client, String reason) {
        state = State.STOPPED;
        releaseKeys();
        restorePauseSetting(client);
        stopReason = reason;
        AfkBotClient.LOGGER.warn("AFK Bot detenido: {}", reason);
        SystemToast.addOrUpdate(client.gui.toastManager(), STOP_TOAST,
                Component.literal("AFK Bot detenido"), Component.literal(reason));
    }

    private void releaseKeys() {
        for (KeyMapping mapping : ownedKeys) {
            ((KeyMappingAccess) mapping).afkbot$setDownDirect(false);
        }
        ownedKeys.clear();
        KeyMapping.releaseAll();
    }

    private void restorePauseSetting(Minecraft client) {
        if (changedPauseSetting) {
            client.options.pauseOnLostFocus = savedPauseOnLostFocus;
            changedPauseSetting = false;
        }
    }

    public void extractHud(GuiGraphicsExtractor graphics) {
        if (state == State.STOPPED && stopReason.isEmpty()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        String line = "AFK Bot · " + activeProfile.label() + " · " + formatElapsed();
        String detail = state == State.RUNNING ? "Activo"
                : state == State.PAUSED ? "Pausado: " + stopReason : "Detenido: " + stopReason;
        int width = Math.max(client.font.width(line), client.font.width(detail)) + 12;
        graphics.fill(5, 5, width + 5, 31, 0xA0000000);
        graphics.text(client.font, line, 11, 9, 0xFFFFFFFF, true);
        graphics.text(client.font, detail, 11, 20, state == State.RUNNING ? 0xFF9AE6A0 : 0xFFFFCC80, true);
    }

    public String formatElapsed() {
        long seconds = elapsedTicks / 20;
        return String.format("%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    private enum Movement { NONE, LEFT, RIGHT, FORWARD, BACK }
}
