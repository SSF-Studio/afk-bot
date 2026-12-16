package io.github.santiagocst.afkbot;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.santiagocst.afkbot.mixin.KeyMappingAccess;
import io.github.santiagocst.afkbot.mixin.ToggleKeyMappingAccess;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ToggleKeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.player.LocalPlayer;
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
    private static final int RESPAWN_DELAY_TICKS = 60;
    private static final int RESPAWN_TIMEOUT_TICKS = 700;
    private static final int BACK_TIMEOUT_TICKS = 400;
    private static final int RECOVERY_COOLDOWN_TICKS = 2400;
    private static long playerTeleportCount;

    public enum State { STOPPED, RUNNING, PAUSED }

    private final ConfigStore store;
    private final KeyMapping menuFirst;
    private final KeyMapping menuSecond;
    private final Set<KeyMapping> ownedKeys = Collections.newSetFromMap(new IdentityHashMap<>());
    private final ManeuverEngine maneuver = new ManeuverEngine();
    private final AutoEater eater = new AutoEater();
    private final MendRotator mender = new MendRotator();
    private final Reconnector reconnector;
    private boolean returningHome;
    private State state = State.STOPPED;
    private Profile activeProfile;
    private long elapsedTicks;
    private long movementTicks;
    private long actionTicks;
    private long nextActionAt;
    private Vec3 origin;
    private ResourceKey<Level> startingDimension;
    private String stopReason = "";
    private boolean comboLatched;
    private boolean savedPauseOnLostFocus;
    private boolean changedPauseSetting;
    private boolean waitingForLevel;
    private JumpPhase jumpPhase = JumpPhase.NONE;
    private int jumpPhaseTicks;
    private boolean seenAir;
    private boolean recoveryArmed;
    private boolean resumeAfterRecovery;
    private RecoveryPhase recoveryPhase = RecoveryPhase.IDLE;
    private int recoveryTicks;
    private int arrivalTicks;
    private long clientTicks;
    private long lastRecoveredTick = -1;
    private long teleportBaseline;
    private boolean backTeleportSeen;
    private LocalPlayer respawningPlayer;
    private float savedYaw;
    private float savedPitch;
    private String recoveryStatus = "";
    private long recoveryNoticeUntil;

    public BotEngine(ConfigStore store, KeyMapping menuFirst, KeyMapping menuSecond) {
        this.store = store;
        this.reconnector = new Reconnector(store);
        this.activeProfile = store.config().selected();
        this.menuFirst = menuFirst;
        this.menuSecond = menuSecond;
    }

    public State state() {
        return state;
    }

    public String stopReason() {
        return stopReason;
    }

    public static void recordPlayerTeleport() {
        playerTeleportCount++;
    }

    public void tick(Minecraft client) {
        clientTicks++;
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
        reconnector.tick(client, this::resumeAfterRejoin);
        if (reconnector.busy()) {
            keepRunningUnfocused(client);
        } else if (state != State.RUNNING && !recoveryArmed) {
            restorePauseSetting(client);
        }
        if (recoveryArmed && !store.config().respawnAndBack) {
            recoveryArmed = false;
            recoveryPhase = RecoveryPhase.IDLE;
            recoveryStatus = "";
            if (state != State.RUNNING) {
                restorePauseSetting(client);
            }
            AfkBotClient.LOGGER.info("Recuperación desactivada");
        }
        try {
            if (recoveryArmed && recoveryTick(client)) {
                return;
            }
        } catch (RuntimeException exception) {
            AfkBotClient.LOGGER.error("Falló la recuperación", exception);
            failRecovery(client, "Error durante la recuperación");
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
        if (client.getConnection() == null) {
            if (config.stopOnDisconnect) {
                stop(client, "Desconexión del servidor");
            } else {
                pause(client, "Desconectado");
            }
            return;
        }
        if (client.player != null && client.player.isDeadOrDying()) {
            stop(client, "El jugador murió");
            return;
        }
        if (client.level != null && !client.level.dimension().equals(startingDimension)
                && config.stopOnDimensionChange) {
            stop(client, "Cambio de dimensión");
            return;
        }
        if (client.gui.screen() instanceof LevelLoadingScreen) {
            if (!waitingForLevel) {
                releaseKeys();
                waitingForLevel = true;
            }
            return;
        }
        if (client.player == null || client.level == null || client.gameMode == null) {
            stop(client, "Desconexión del servidor");
            return;
        }
        if (waitingForLevel) {
            waitingForLevel = false;
            if (!client.level.dimension().equals(startingDimension)) {
                startingDimension = client.level.dimension();
                origin = client.player.position();
            }
        }
        if (client.gui.screen() != null || client.gui.overlay() != null) {
            stop(client, "Otra pantalla abierta");
            return;
        }

        ProfileSettings settings = activeProfile.settings();
        if (config.stopOnLowHealth && client.player.getHealth() < config.healthThreshold) {
            stop(client, "Vida bajo el umbral");
            return;
        }
        if (config.stopOnLowDurability && !mender.active() && (settings.attackEnabled || settings.useEnabled)
                && (aboutToBreak(client.player.getMainHandItem()) || aboutToBreak(client.player.getOffhandItem())
                        && !(config.autoMendEnabled && MendRotator.hasMending(client.player.getOffhandItem())))) {
            stop(client, "Herramienta o caña por romperse");
            return;
        }
        Vec3 position = client.player.position();
        double dy = position.y - origin.y;
        boolean outOfHeight = dy < -config.maxDriftBlocks || dy > config.maxDriftBlocks
                && (client.player.onGround() || client.player.isInWater() || client.player.isInLava());
        if (config.stopOnDrift && (horizontalDriftSquared(position) > config.maxDriftBlocks * config.maxDriftBlocks
                || outOfHeight)) {
            stop(client, "Posición fuera del límite");
            return;
        }

        elapsedTicks++;
        if (settings.shutdownEnabled && elapsedTicks >= settings.shutdownAfterTicks) {
            recoveryArmed = false;
            reconnector.disarm();
            stop(client, "Temporizador de apagado");
            return;
        }

        if (returningHome) {
            runReturnHome(client, config, settings);
            return;
        }
        if (eater.active()) {
            runEating(client);
            return;
        }
        if (mender.active()) {
            runMending(client);
            return;
        }

        if (config.antiAfkEnabled && ManeuverEngine.hasActions(config)) {
            boolean canStart = !ManeuverEngine.needsGround(config)
                    || client.player.onGround() && !client.player.isPassenger();
            if (maneuver.due(elapsedTicks) && canStart) {
                maneuver.start(config);
                ((KeyMappingAccess) client.options.keyAttack).afkbot$setClickCount(0);
                ((KeyMappingAccess) client.options.keyUse).afkbot$setClickCount(0);
                AfkBotClient.LOGGER.info("AFK Bot: maniobra anti-AFK iniciada");
            }
            if (maneuver.active()) {
                ManeuverEngine.Input input = maneuver.tick(client.player, origin, savedYaw, savedPitch,
                        config.maxDriftBlocks);
                if (input.status() == ManeuverEngine.Status.FAILED) {
                    stop(client, maneuver.failureReason());
                    return;
                }
                applyInput(client, input);
                if (input.status() == ManeuverEngine.Status.DONE) {
                    if (config.antiAfkMovement) {
                        resetMovementPhase(settings);
                    }
                    maneuver.schedule(elapsedTicks, config.antiAfkMinTicks, config.antiAfkMaxTicks);
                    AfkBotClient.LOGGER.info("AFK Bot: maniobra terminada; perfil reanudado");
                }
                return;
            }
        }

        if (config.autoEatEnabled && jumpPhase == JumpPhase.NONE
                && eater.tryStart(client.player, config.foodSlot - 1, config.eatAtHunger)) {
            ((KeyMappingAccess) client.options.keyAttack).afkbot$setClickCount(0);
            ((KeyMappingAccess) client.options.keyUse).afkbot$setClickCount(0);
            runEating(client);
            return;
        }
        if (config.autoMendEnabled && jumpPhase == JumpPhase.NONE
                && mender.tryStart(client.player, config.autoEatEnabled ? config.foodSlot - 1 : -1)) {
            ((KeyMappingAccess) client.options.keyAttack).afkbot$setClickCount(0);
            ((KeyMappingAccess) client.options.keyUse).afkbot$setClickCount(0);
            runMending(client);
            return;
        }

        boolean jumpNow = updateJump(client, settings);
        if (state != State.RUNNING) {
            return;
        }
        Movement movement = jumpPhase == JumpPhase.NONE ? movementAt(settings, movementTicks++) : Movement.NONE;
        hold(client.options.keyLeft, movement == Movement.LEFT);
        hold(client.options.keyRight, movement == Movement.RIGHT);
        hold(client.options.keyUp, movement == Movement.FORWARD);
        hold(client.options.keyDown, movement == Movement.BACK);
        hold(client.options.keyShift, settings.sneakWhileMoving && movement != Movement.NONE);
        hold(client.options.keyJump, jumpNow);
        hold(client.options.keyUse, settings.useEnabled && settings.holdUse);

        boolean actionDue = config.antiAfkEnabled ? ++actionTicks >= nextActionAt
                : (elapsedTicks - 1) % settings.actionIntervalTicks == 0;
        if (actionDue) {
            if (settings.attackEnabled) {
                click(client.options.keyAttack);
            }
            if (settings.useEnabled && !settings.holdUse) {
                click(client.options.keyUse);
            }
            if (config.antiAfkEnabled) {
                nextActionAt = actionTicks + maneuver.jitteredActionInterval(settings.actionIntervalTicks);
            }
        }
    }

    private static boolean aboutToBreak(ItemStack stack) {
        return !stack.isEmpty() && stack.isDamageableItem()
                && stack.getMaxDamage() - stack.getDamageValue() <= 5;
    }

    private double horizontalDriftSquared(Vec3 position) {
        double dx = position.x - origin.x;
        double dz = position.z - origin.z;
        return dx * dx + dz * dz;
    }

    private void resetMovementPhase(ProfileSettings settings) {
        jumpPhase = JumpPhase.NONE;
        jumpPhaseTicks = 0;
        seenAir = false;
        if (settings.movementEnabled && settings.movementPattern == MovementPattern.SQUARE) {
            long period = Math.max(settings.movementIntervalTicks, 4L * settings.stepTicks);
            long phase = movementTicks % period;
            if (phase > 0 && phase < 4L * settings.stepTicks) {
                movementTicks += 4L * settings.stepTicks - phase;
            }
        } else {
            movementTicks = 0;
        }
    }

    private void runReturnHome(Minecraft client, BotConfig config, ProfileSettings settings) {
        ManeuverEngine.Input input = maneuver.tick(client.player, origin, savedYaw, savedPitch, config.maxDriftBlocks);
        if (input.status() == ManeuverEngine.Status.FAILED) {
            stop(client, maneuver.failureReason());
            return;
        }
        applyInput(client, input);
        if (input.status() == ManeuverEngine.Status.DONE) {
            client.player.absSnapRotationTo(savedYaw, savedPitch);
            returningHome = false;
            resetMovementPhase(settings);
            if (config.antiAfkEnabled) {
                maneuver.schedule(elapsedTicks, config.antiAfkMinTicks, config.antiAfkMaxTicks);
            }
        }
    }

    private void resumeAfterRejoin(Minecraft client) {
        if (client.player == null || client.level == null || client.player.isDeadOrDying()) {
            stop(client, "Reingreso: no se pudo activar");
            return;
        }
        Vec3 home = origin;
        float homeYaw = savedYaw;
        float homePitch = savedPitch;
        boolean sameSpot = store.config().rejoinSameSpot && home != null;
        double limit = store.config().maxDriftBlocks;
        if (sameSpot && (!client.level.dimension().equals(startingDimension)
                || client.player.position().distanceToSqr(home) >= limit * limit)) {
            reconnector.disarm();
            stop(client, "Reingresaste en otro sitio; bot sin activar");
            return;
        }
        long elapsedBefore = elapsedTicks;
        start(client);
        elapsedTicks = elapsedBefore;
        BotConfig config = store.config();
        if (config.antiAfkEnabled) {
            maneuver.schedule(elapsedTicks, config.antiAfkMinTicks, config.antiAfkMaxTicks);
        }
        if (sameSpot && state == State.RUNNING) {
            origin = home;
            savedYaw = homeYaw;
            savedPitch = homePitch;
            returningHome = true;
            maneuver.startReturnOnly();
        }
    }

    private void runEating(Minecraft client) {
        applyInput(client, ManeuverEngine.Input.NONE);
        hold(client.options.keyUse, eater.tick(client));
    }

    private void runMending(Minecraft client) {
        applyInput(client, ManeuverEngine.Input.NONE);
        mender.tick(client);
    }

    private void applyInput(Minecraft client, ManeuverEngine.Input input) {
        hold(client.options.keyUp, input.forward());
        hold(client.options.keyDown, input.back());
        hold(client.options.keyLeft, input.left());
        hold(client.options.keyRight, input.right());
        hold(client.options.keyJump, input.jump());
        hold(client.options.keyShift, input.sneak());
        hold(client.options.keyUse, false);
    }

    private static boolean physicalDown(KeyMapping mapping) {
        if (mapping.isUnbound()) {
            return false;
        }
        InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(mapping);
        return key.getType() == InputConstants.Type.KEYBOARD
                ? InputConstants.isKeyDown(key.getValue()) : mapping.isDown();
    }

    private boolean updateJump(Minecraft client, ProfileSettings settings) {
        if (!settings.jumpEnabled) {
            jumpPhase = JumpPhase.NONE;
            return false;
        }
        if (jumpPhase == JumpPhase.NONE && elapsedTicks % settings.jumpIntervalTicks == 0) {
            jumpPhase = JumpPhase.SETTLE;
            jumpPhaseTicks = 0;
        }
        if (jumpPhase == JumpPhase.SETTLE) {
            jumpPhaseTicks++;
            if (jumpPhaseTicks >= 10 && client.player.onGround()) {
                jumpPhase = JumpPhase.AIR;
                jumpPhaseTicks = 0;
                seenAir = false;
                return true;
            }
        } else if (jumpPhase == JumpPhase.AIR) {
            jumpPhaseTicks++;
            seenAir |= !client.player.onGround();
            if (client.player.onGround() && (seenAir || jumpPhaseTicks >= 3)) {
                jumpPhase = JumpPhase.NONE;
            }
        }
        if (jumpPhase != JumpPhase.NONE && jumpPhaseTicks >= 80) {
            stop(client, "Salto no terminó");
        }
        return false;
    }

    private Movement movementAt(ProfileSettings settings, long tick) {
        if (!settings.movementEnabled) {
            return Movement.NONE;
        }
        return switch (settings.movementPattern) {
            case NONE -> Movement.NONE;
            case STRAFE -> ((tick + settings.stepTicks / 2) / settings.stepTicks) % 2 == 0
                    ? Movement.LEFT : Movement.RIGHT;
            case FORWARD_BACK -> ((tick + settings.stepTicks / 2) / settings.stepTicks) % 2 == 0
                    ? Movement.FORWARD : Movement.BACK;
            case SQUARE -> {
                long period = Math.max(settings.movementIntervalTicks, 4L * settings.stepTicks);
                long phase = tick % period / settings.stepTicks;
                if (phase < 4 && tick / period % 2 == 1) {
                    phase = (phase + 2) % 4;
                }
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

    private boolean recoveryTick(Minecraft client) {
        if (client.getConnection() == null) {
            if (recoveryPhase == RecoveryPhase.IDLE) {
                recoveryArmed = false;
                if (state != State.RUNNING) {
                    restorePauseSetting(client);
                }
                AfkBotClient.LOGGER.info("Recuperación cancelada por desconexión");
                return false;
            }
            failRecovery(client, "Desconexión durante la recuperación");
            return true;
        }
        if (recoveryPhase == RecoveryPhase.IDLE) {
            if (lastRecoveredTick >= 0 && clientTicks - lastRecoveredTick < RECOVERY_COOLDOWN_TICKS
                    && client.player != null && client.player.isDeadOrDying()) {
                failRecovery(client, "Nueva muerte antes de dos minutos");
                return true;
            }
            if (!(client.gui.screen() instanceof DeathScreen)) {
                if (state != State.RUNNING && recoveryStatus.isEmpty()) {
                    recoveryStep("Esperando pantalla de muerte");
                }
                return false;
            }
            if (lastRecoveredTick >= 0 && clientTicks - lastRecoveredTick < RECOVERY_COOLDOWN_TICKS) {
                failRecovery(client, "Nueva muerte antes de dos minutos");
                return true;
            }
            stop(client, "El jugador murió");
            recoveryPhase = RecoveryPhase.DEATH_DELAY;
            recoveryTicks = 0;
            recoveryStep("Pantalla de muerte; esperando antes de reaparecer");
            return true;
        }
        if (recoveryPhase == RecoveryPhase.DEATH_DELAY) {
            if (!(client.gui.screen() instanceof DeathScreen) || client.player == null) {
                failRecovery(client, "La pantalla de muerte desapareció");
                return true;
            }
            if (++recoveryTicks >= RESPAWN_DELAY_TICKS) {
                respawningPlayer = client.player;
                respawningPlayer.respawn();
                recoveryPhase = RecoveryPhase.RESPAWN_WAIT;
                recoveryTicks = 0;
                recoveryStep("Reaparición solicitada; esperando el mundo");
            }
            return true;
        }
        if (recoveryPhase == RecoveryPhase.RESPAWN_WAIT) {
            if (++recoveryTicks > RESPAWN_TIMEOUT_TICKS) {
                failRecovery(client, "No se completó la reaparición");
                return true;
            }
            if (client.player != null && client.player != respawningPlayer
                    && !client.player.isDeadOrDying() && client.level != null
                    && client.gui.screen() == null && client.gui.overlay() == null
                    && client.getConnection().hasClientLoaded()) {
                teleportBaseline = playerTeleportCount;
                backTeleportSeen = false;
                arrivalTicks = 0;
                client.getConnection().sendCommand("back");
                recoveryPhase = RecoveryPhase.BACK_WAIT;
                recoveryTicks = 0;
                recoveryStep("/back enviado una vez; esperando llegada");
            }
            return true;
        }
        if (recoveryPhase == RecoveryPhase.RETURN_TO_ORIGIN) {
            if (client.player == null || client.level == null || client.player.isDeadOrDying()
                    || !client.level.dimension().equals(startingDimension)
                    || client.gui.screen() != null || client.gui.overlay() != null
                    || !client.getConnection().hasClientLoaded()) {
                failRecovery(client, "No pudo volver al punto guardado");
                return true;
            }
            ManeuverEngine.Input input = maneuver.tick(client.player, origin, savedYaw, savedPitch,
                    store.config().maxDriftBlocks);
            if (input.status() == ManeuverEngine.Status.FAILED) {
                failRecovery(client, maneuver.failureReason());
                return true;
            }
            applyInput(client, input);
            if (input.status() == ManeuverEngine.Status.DONE) {
                resumeRecovered(client);
            }
            return true;
        }
        if (++recoveryTicks > BACK_TIMEOUT_TICKS) {
            failRecovery(client, "/back no devolvió al punto guardado");
            return true;
        }
        if (client.player != null && client.player.isDeadOrDying()) {
            failRecovery(client, "Nueva muerte durante /back");
            return true;
        }
        if (playerTeleportCount > teleportBaseline) {
            teleportBaseline = playerTeleportCount;
            arrivalTicks = 0;
            if (!backTeleportSeen) {
                backTeleportSeen = true;
                recoveryStep("Llegada de /back; comprobando posición");
            }
        }
        if (backTeleportSeen && client.player != null && client.level != null
                && client.gui.screen() == null && client.gui.overlay() == null
                && client.getConnection().hasClientLoaded()) {
            if (++arrivalTicks >= 5) {
                if (!client.level.dimension().equals(startingDimension)
                        || client.player.position().distanceToSqr(origin)
                        >= store.config().maxDriftBlocks * store.config().maxDriftBlocks) {
                    failRecovery(client, "/back llegó fuera del límite guardado");
                    return true;
                }
                maneuver.startReturnOnly();
                recoveryPhase = RecoveryPhase.RETURN_TO_ORIGIN;
                recoveryStep("/back llegó; regresando al punto inicial");
            }
        } else {
            arrivalTicks = 0;
        }
        return true;
    }

    private void recoveryStep(String status) {
        recoveryStatus = status;
        AfkBotClient.LOGGER.info("AFK Bot: {}", status);
    }

    private void failRecovery(Minecraft client, String reason) {
        recoveryArmed = false;
        resumeAfterRecovery = false;
        recoveryPhase = RecoveryPhase.IDLE;
        respawningPlayer = null;
        recoveryStatus = "";
        recoveryNoticeUntil = 0;
        stop(client, reason);
    }

    private void resumeRecovered(Minecraft client) {
        client.player.absSnapRotationTo(savedYaw, savedPitch);
        recoveryPhase = RecoveryPhase.IDLE;
        respawningPlayer = null;
        if (!resumeAfterRecovery) {
            recoveryArmed = false;
            recoveryStatus = "";
            stop(client, "Regresó al punto; inicio manual pendiente");
            return;
        }
        resetMovementPhase(activeProfile.settings());
        keepRunningUnfocused(client);
        if (store.config().antiAfkEnabled) {
            maneuver.schedule(elapsedTicks, store.config().antiAfkMinTicks, store.config().antiAfkMaxTicks);
        }
        state = State.RUNNING;
        stopReason = "";
        lastRecoveredTick = clientTicks;
        recoveryNoticeUntil = clientTicks + 100;
        recoveryStep("Vista recuperada; perfil reanudado");
    }

    public void openMenu(Minecraft client) {
        resumeAfterRecovery = false;
        reconnector.disarm();
        if (recoveryPhase != RecoveryPhase.IDLE) {
            failRecovery(client, "Recuperación cancelada al abrir el menú");
        }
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
        reconnector.arm(client);
        returningHome = false;
        activeProfile = store.config().selected();
        origin = client.player.position();
        startingDimension = client.level.dimension();
        savedYaw = client.player.getYRot();
        savedPitch = client.player.getXRot();
        recoveryArmed = store.config().respawnAndBack;
        resumeAfterRecovery = true;
        recoveryPhase = RecoveryPhase.IDLE;
        recoveryStatus = "";
        recoveryNoticeUntil = 0;
        lastRecoveredTick = -1;
        respawningPlayer = null;
        waitingForLevel = false;
        elapsedTicks = 0;
        movementTicks = 0;
        actionTicks = 0;
        nextActionAt = 1;
        maneuver.cancel();
        eater.reset(client.player);
        mender.reset(client.player);
        if (store.config().antiAfkEnabled) {
            maneuver.schedule(0, store.config().antiAfkMinTicks, store.config().antiAfkMaxTicks);
        }
        jumpPhase = JumpPhase.NONE;
        jumpPhaseTicks = 0;
        seenAir = false;
        stopReason = "";
        keepRunningUnfocused(client);
        state = State.RUNNING;
        AfkBotClient.LOGGER.info("AFK Bot iniciado: {}", activeProfile.name());
    }

    public void pause(Minecraft client) {
        resumeAfterRecovery = false;
        reconnector.disarm();
        pause(client, "Menú abierto");
    }

    private void pause(Minecraft client, String reason) {
        if (state == State.RUNNING) {
            state = State.PAUSED;
            returningHome = false;
            maneuver.cancel();
            eater.cancel(client.player);
            mender.cancel(client.player);
            releaseKeys();
            if (!recoveryArmed) {
                restorePauseSetting(client);
            }
            stopReason = reason;
            AfkBotClient.LOGGER.info("AFK Bot pausado: {}", reason);
        }
    }

    public void stop(Minecraft client, String reason) {
        state = State.STOPPED;
        returningHome = false;
        maneuver.cancel();
        eater.cancel(client.player);
        mender.cancel(client.player);
        releaseKeys();
        if (!recoveryArmed) {
            restorePauseSetting(client);
        }
        stopReason = reason;
        AfkBotClient.LOGGER.warn("AFK Bot detenido: {}", reason);
        SystemToast.addOrUpdate(client.gui.toastManager(), STOP_TOAST,
                Component.literal("AFK Bot detenido"), Component.literal(reason));
    }

    public void stopManually(Minecraft client) {
        reconnector.disarm();
        recoveryArmed = false;
        resumeAfterRecovery = false;
        recoveryPhase = RecoveryPhase.IDLE;
        respawningPlayer = null;
        recoveryStatus = "";
        recoveryNoticeUntil = 0;
        stop(client, "Detenido manualmente");
    }

    private void releaseKeys() {
        for (KeyMapping mapping : ownedKeys) {
            ((KeyMappingAccess) mapping).afkbot$setDownDirect(false);
        }
        KeyMapping.releaseAll();
        for (KeyMapping mapping : ownedKeys) {
            if (mapping instanceof ToggleKeyMapping) {
                ((ToggleKeyMappingAccess) mapping).afkbot$setRestoreOnScreenClose(false);
            }
        }
        ownedKeys.clear();
    }

    private void keepRunningUnfocused(Minecraft client) {
        if (!changedPauseSetting) {
            savedPauseOnLostFocus = client.options.pauseOnLostFocus;
            changedPauseSetting = true;
        }
        client.options.pauseOnLostFocus = false;
    }

    private void restorePauseSetting(Minecraft client) {
        if (changedPauseSetting) {
            client.options.pauseOnLostFocus = savedPauseOnLostFocus;
            changedPauseSetting = false;
        }
    }

    public void extractHud(GuiGraphicsExtractor graphics) {
        if (!store.config().showHud || state == State.STOPPED && stopReason.isEmpty() && !recoveryArmed) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        String line = "AFK Bot · " + activeProfile.name() + " · " + formatElapsed();
        String detail = maneuver.active() ? "Maniobra anti-AFK"
                : eater.active() ? "Comiendo"
                : mender.active() ? "Cambiando objeto"
                : state == State.RUNNING ? clientTicks < recoveryNoticeUntil ? recoveryStatus
                        : activity(client)
                : state == State.PAUSED ? "Pausado: " + stopReason : "Detenido: " + stopReason;
        String recoveryLine = recoveryPhase != RecoveryPhase.IDLE ? recoveryStatus
                : recoveryArmed && state != State.RUNNING ? "Recuperación: esperando muerte" : null;
        int width = Math.max(client.font.width(line), client.font.width(detail));
        if (recoveryLine != null) {
            width = Math.max(width, client.font.width(recoveryLine));
        }
        width += 12;
        graphics.fill(5, 5, width + 5, recoveryLine == null ? 31 : 43, 0xA0000000);
        graphics.text(client.font, line, 11, 9, 0xFFFFFFFF, true);
        graphics.text(client.font, detail, 11, 20, state == State.RUNNING ? 0xFF9AE6A0 : 0xFFFFCC80, true);
        if (recoveryLine != null) {
            graphics.text(client.font, recoveryLine, 11, 31, 0xFFFFCC80, true);
        }
    }

    private String activity(Minecraft client) {
        if (!eater.warning().isEmpty()) {
            return eater.warning();
        }
        if (!mender.warning().isEmpty()) {
            return mender.warning();
        }
        StringBuilder text = new StringBuilder("Activo");
        if (store.config().autoEatEnabled && client.player != null) {
            text.append(" · hambre ").append(client.player.getFoodData().getFoodLevel() / 2.0F).append("/10");
        }
        if (store.config().autoMendEnabled && mender.repairingSlot() >= 0) {
            text.append(" · reparando ranura ").append(mender.repairingSlot() + 1);
        }
        return text.toString();
    }

    public String formatElapsed() {
        long seconds = elapsedTicks / 20;
        return String.format("%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    private enum Movement { NONE, LEFT, RIGHT, FORWARD, BACK }

    private enum JumpPhase { NONE, SETTLE, AIR }

    private enum RecoveryPhase { IDLE, DEATH_DELAY, RESPAWN_WAIT, BACK_WAIT, RETURN_TO_ORIGIN }
}
