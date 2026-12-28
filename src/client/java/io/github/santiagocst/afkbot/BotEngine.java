package io.github.santiagocst.afkbot;

import io.github.santiagocst.afkbot.mixin.KeyMappingAccess;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class BotEngine {
    private static final SystemToast.SystemToastId STOP_TOAST = new SystemToast.SystemToastId(10000L);
    private static final int RESPAWN_DELAY_TICKS = 60;
    private static final int RESPAWN_TIMEOUT_TICKS = 700;
    private static final int BACK_TIMEOUT_TICKS = 400;
    private static final int RECOVERY_COOLDOWN_TICKS = 2400;
    private static final int NEARBY_CONFIRM_TICKS = 5;
    private static final int INVENTORY_CHECK_TICKS = 20;
    private static final int INVENTORY_SLOTS = 36;
    private static final int MAX_CHAT_LENGTH = 300;
    private static final int SQUARE_SIDES = 4;
    private static final int SHORTEST_REST_TICKS = 2;
    private static final double CENTERED_DISTANCE = 0.02;
    private static final double COAST_TICKS = 2.2;
    private static final double WALKING_SPEED = 0.1;
    private static final double BLOCKS_PER_TICK_AND_SPEED = 2.1585;
    private static final double TURN_LOSS_TICKS = 0.5;
    private static final double SPEED_CHANGE = 0.001;
    private static long playerTeleportCount;

    public enum State { STOPPED, RUNNING, PAUSED }

    private final ConfigStore store;
    private final KeyMapping menuFirst;
    private final KeyMapping menuSecond;
    private final Set<KeyMapping> ownedKeys = Collections.newSetFromMap(new IdentityHashMap<>());
    private final ManeuverEngine maneuver = new ManeuverEngine();
    private final AutoEater eater = new AutoEater();
    private final MendRotator mender = new MendRotator();
    private final Alerts alerts = new Alerts();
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
    private Component stopReason = Component.empty();
    private boolean comboLatched;
    private boolean savedPauseOnLostFocus;
    private boolean changedPauseSetting;
    private boolean waitingForLevel;
    private JumpPhase jumpPhase = JumpPhase.NONE;
    private int jumpPhaseTicks;
    private boolean seenAir;
    private boolean jumpDue;
    private int squareTurn;
    private boolean routeShifted;
    private double routeSpeed;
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
    private Component recoveryStatus = Component.empty();
    private long recoveryNoticeUntil;
    private int nearbyTicks;
    private int maneuvers;
    private int mealsBefore;
    private int repairsBefore;
    private boolean inventoryWarned;
    private String ignoredSource = "";
    private Set<String> ignoredNames = Set.of();

    public BotEngine(ConfigStore store, KeyMapping menuFirst, KeyMapping menuSecond) {
        this.store = store;
        this.reconnector = new Reconnector(store, alerts);
        this.activeProfile = store.config().selected();
        this.menuFirst = menuFirst;
        this.menuSecond = menuSecond;
    }

    public State state() {
        return state;
    }

    public Component stopReason() {
        return stopReason;
    }

    public Alerts alerts() {
        return alerts;
    }

    public static void recordPlayerTeleport() {
        playerTeleportCount++;
    }

    public void tick(Minecraft client) {
        clientTicks++;
        alerts.tick(client);
        boolean bothDown = !menuFirst.isUnbound() && !menuSecond.isUnbound()
                && !menuFirst.same(menuSecond) && menuFirst.isDown() && menuSecond.isDown();
        if (!physicalDown(menuFirst) || !physicalDown(menuSecond)) {
            comboLatched = false;
        }
        if (bothDown && !comboLatched && Compat.screen(client) == null) {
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
            recoveryStatus = Component.empty();
            if (state != State.RUNNING) {
                restorePauseSetting(client);
            }
            AfkBotClient.LOGGER.info("Recovery disabled");
        }
        try {
            if (recoveryArmed && recoveryTick(client)) {
                return;
            }
        } catch (RuntimeException exception) {
            AfkBotClient.LOGGER.error("Recovery failed", exception);
            failRecovery(client, Lang.tr("recovery.fail.error"));
            return;
        }
        if (state != State.RUNNING) {
            return;
        }
        try {
            runTick(client);
        } catch (RuntimeException exception) {
            AfkBotClient.LOGGER.error("AFK Bot failed; releasing keys", exception);
            stop(client, Lang.tr("stop.internal"));
        }
    }

    private void runTick(Minecraft client) {
        BotConfig config = store.config();
        if (client.getConnection() == null) {
            if (config.stopOnDisconnect) {
                stop(client, Lang.tr("stop.disconnected"));
            } else {
                pause(client, Lang.tr("pause.disconnected"));
            }
            return;
        }
        if (client.player != null && client.player.isDeadOrDying()) {
            stop(client, Lang.tr("stop.died"));
            return;
        }
        if (client.level != null && !client.level.dimension().equals(startingDimension)
                && config.stopOnDimensionChange) {
            stop(client, Lang.tr("stop.dimension"));
            return;
        }
        if (Compat.screen(client) instanceof LevelLoadingScreen) {
            if (!waitingForLevel) {
                releaseKeys();
                waitingForLevel = true;
            }
            return;
        }
        if (client.player == null || client.level == null || client.gameMode == null) {
            stop(client, Lang.tr("stop.disconnected"));
            return;
        }
        if (waitingForLevel) {
            waitingForLevel = false;
            if (!client.level.dimension().equals(startingDimension)) {
                startingDimension = client.level.dimension();
                origin = client.player.position();
                movementTicks = 0;
                routeShifted = false;
                routeSpeed = 0;
            }
        }
        if (Compat.screen(client) != null || Compat.overlay(client)) {
            stop(client, Lang.tr("stop.screen"));
            return;
        }

        ProfileSettings settings = activeProfile.settings();
        if (config.stopOnLowHealth && client.player.getHealth() < config.healthThreshold) {
            stop(client, Lang.tr("stop.health"));
            return;
        }
        if (config.stopOnLowDurability && !mender.active() && (settings.attackEnabled || settings.useEnabled)
                && (aboutToBreak(client.player.getMainHandItem()) || aboutToBreak(client.player.getOffhandItem())
                        && !(config.autoMendEnabled && MendRotator.hasMending(client.player.getOffhandItem())))) {
            stop(client, Lang.tr("stop.durability"));
            return;
        }
        if (config.stopOnNearbyPlayer) {
            String nearby = nearbyPlayerName(client, config);
            nearbyTicks = nearby == null ? 0 : nearbyTicks + 1;
            if (nearby != null && nearbyTicks >= NEARBY_CONFIRM_TICKS) {
                if (config.nearbyDisconnect) {
                    leaveServer(client, nearby);
                } else {
                    stop(client, Lang.tr("stop.nearby", nearby));
                }
                return;
            }
        }
        trackRouteSpeed(client.player);
        Vec3 position = client.player.position();
        double dy = position.y - origin.y;
        boolean outOfHeight = dy < -config.maxDriftBlocks || dy > config.maxDriftBlocks
                && (client.player.onGround() || client.player.isInWater() || client.player.isInLava());
        if (config.stopOnDrift && (horizontalDrift(client.player) > config.maxDriftBlocks || outOfHeight)) {
            stop(client, Lang.tr("stop.drift"));
            return;
        }

        elapsedTicks++;
        if (settings.shutdownEnabled && elapsedTicks >= settings.shutdownAfterTicks) {
            recoveryArmed = false;
            reconnector.disarm();
            stop(client, Lang.tr("stop.timer"));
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

        if ((config.inventoryAlert || config.inventoryStop) && elapsedTicks % INVENTORY_CHECK_TICKS == 0) {
            checkInventory(client, config);
            if (state != State.RUNNING) {
                return;
            }
        }

        boolean squareOpen = squareTicksLeft(settings) > 0;
        if (config.antiAfkEnabled && ManeuverEngine.hasActions(config)) {
            boolean canStart = !squareOpen && (!ManeuverEngine.needsGround(config)
                    || client.player.onGround() && !client.player.isPassenger());
            if (maneuver.due(elapsedTicks) && canStart) {
                maneuver.start(config);
                ((KeyMappingAccess) client.options.keyAttack).afkbot$setClickCount(0);
                ((KeyMappingAccess) client.options.keyUse).afkbot$setClickCount(0);
                AfkBotClient.LOGGER.info("AFK Bot: anti-AFK maneuver started");
            }
            if (maneuver.active()) {
                ManeuverEngine.Input input = maneuver.tick(client.player, origin, savedYaw, savedPitch,
                        config.maxDriftBlocks, horizontalDrift(client.player));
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
                    maneuvers++;
                    AfkBotClient.LOGGER.info("AFK Bot: maneuver finished; profile resumed");
                }
                return;
            }
        }

        if (config.autoEatEnabled && jumpPhase == JumpPhase.NONE
                && eater.tryStart(client.player, config.foodSlot - 1, config.eatAtHunger, !squareOpen)) {
            ((KeyMappingAccess) client.options.keyAttack).afkbot$setClickCount(0);
            ((KeyMappingAccess) client.options.keyUse).afkbot$setClickCount(0);
            runEating(client);
            return;
        }
        if (config.autoMendEnabled && jumpPhase == JumpPhase.NONE
                && mender.tryStart(client.player, config.autoEatEnabled ? config.foodSlot - 1 : -1, !squareOpen)) {
            ((KeyMappingAccess) client.options.keyAttack).afkbot$setClickCount(0);
            ((KeyMappingAccess) client.options.keyUse).afkbot$setClickCount(0);
            runMending(client);
            return;
        }

        boolean jumpNow = updateJump(client, settings, squareOpen);
        if (state != State.RUNNING) {
            return;
        }
        if (jumpPhase == JumpPhase.NONE && movementTicks % squarePeriod(settings) == 0) {
            squareTurn = nextSquareTurn(client.player);
        }
        Movement movement = jumpPhase == JumpPhase.NONE ? movementAt(settings, movementTicks++) : Movement.NONE;
        routeShifted |= movement != Movement.NONE && client.player.horizontalCollision;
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

    private void checkInventory(Minecraft client, BotConfig config) {
        int free = 0;
        for (int slot = 0; slot < INVENTORY_SLOTS; slot++) {
            if (client.player.getInventory().getItem(slot).isEmpty()) {
                free++;
            }
        }
        if (free > config.inventoryFreeSlots) {
            inventoryWarned = false;
            return;
        }
        if (config.inventoryStop) {
            stop(client, Lang.tr("stop.inventory", free));
            return;
        }
        if (!inventoryWarned) {
            inventoryWarned = true;
            Component message = Lang.tr("alert.inventory", free);
            AfkBotClient.LOGGER.warn("AFK Bot: {}", message.getString());
            Compat.toast(client, STOP_TOAST, Component.literal("AFK Bot"), message);
            alerts.notice(client, config, message);
        }
    }

    public void onChat(Component shown, Component content, UUID sender, boolean direct) {
        BotConfig config = store.config();
        Minecraft client = Minecraft.getInstance();
        if (state != State.RUNNING || !config.alertMention || client.player == null
                || client.player.getUUID().equals(sender)) {
            return;
        }
        if (!direct && !Mentions.matches(content.getString(), client.getUser().getName(), config.mentionWords)) {
            return;
        }
        String text = shown.getString().replaceAll("§.", "");
        if (text.length() > MAX_CHAT_LENGTH) {
            text = text.substring(0, MAX_CHAT_LENGTH);
        }
        alerts.mention(client, config, Lang.tr(direct ? "alert.private" : "alert.mention", text));
    }

    private String nearbyPlayerName(Minecraft client, BotConfig config) {
        if (client.getConnection() == null) {
            return null;
        }
        double limit = config.nearbyPlayerRadius * config.nearbyPlayerRadius;
        for (AbstractClientPlayer other : client.level.players()) {
            if (other == client.player || other.isSpectator()
                    || client.getConnection().getPlayerInfo(other.getUUID()) == null
                    || other.distanceToSqr(client.player) > limit) {
                continue;
            }
            String name = other.getName().getString();
            if (!ignored(config, name)) {
                return name;
            }
        }
        return null;
    }

    private boolean ignored(BotConfig config, String name) {
        if (!config.nearbyIgnored.equals(ignoredSource)) {
            ignoredSource = config.nearbyIgnored;
            Set<String> names = new HashSet<>();
            for (String entry : ignoredSource.split(",")) {
                if (!entry.isBlank()) {
                    names.add(entry.strip().toLowerCase(Locale.ROOT));
                }
            }
            ignoredNames = names;
        }
        return ignoredNames.contains(name.toLowerCase(Locale.ROOT));
    }

    private void leaveServer(Minecraft client, String name) {
        Component reason = Lang.tr("stop.nearby_disconnect", name);
        reconnector.disarm();
        recoveryArmed = false;
        resumeAfterRecovery = false;
        stop(client, reason);
        if (client.getConnection() != null) {
            client.getConnection().getConnection().disconnect(reason);
        }
    }

    private static boolean aboutToBreak(ItemStack stack) {
        return !stack.isEmpty() && stack.isDamageableItem()
                && stack.getMaxDamage() - stack.getDamageValue() <= 5;
    }

    private double horizontalDrift(LocalPlayer player) {
        double dx = player.getX() - origin.x;
        double dz = player.getZ() - origin.z;
        double distance = Math.hypot(dx, dz);
        ProfileSettings settings = activeProfile.settings();
        if (!settings.movementEnabled || settings.movementPattern == MovementPattern.NONE) {
            return distance;
        }
        double step = (settings.stepTicks - TURN_LOSS_TICKS) * BLOCKS_PER_TICK_AND_SPEED
                * Math.max(WALKING_SPEED, routeSpeed);
        double reach = settings.movementPattern == MovementPattern.SQUARE || routeShifted ? step : step / 2;
        double sideReach = settings.movementPattern == MovementPattern.FORWARD_BACK ? 0 : reach;
        double frontReach = settings.movementPattern == MovementPattern.STRAFE ? 0 : reach;
        if (Math.hypot(sideReach, frontReach) <= store.config().maxDriftBlocks) {
            return distance;
        }
        double yaw = Math.toRadians(savedYaw);
        double side = Math.abs(dx * Math.cos(yaw) + dz * Math.sin(yaw));
        double front = Math.abs(dz * Math.cos(yaw) - dx * Math.sin(yaw));
        return Math.hypot(Math.max(0, side - sideReach), Math.max(0, front - frontReach));
    }

    private void trackRouteSpeed(LocalPlayer player) {
        double speed = player.getSpeed();
        routeShifted |= routeSpeed > 0 && Math.abs(speed - routeSpeed) > SPEED_CHANGE;
        routeSpeed = Math.max(routeSpeed, speed);
    }

    private boolean outsideRoute(LocalPlayer player) {
        return Math.hypot(horizontalDrift(player), player.getY() - origin.y) >= store.config().maxDriftBlocks;
    }

    private void resetMovementPhase(ProfileSettings settings) {
        jumpPhase = JumpPhase.NONE;
        jumpPhaseTicks = 0;
        seenAir = false;
        if (settings.movementEnabled && settings.movementPattern == MovementPattern.SQUARE) {
            movementTicks += squareTicksLeft(settings);
        } else {
            movementTicks = 0;
        }
    }

    private long squareTicksLeft(ProfileSettings settings) {
        if (!settings.movementEnabled || settings.movementPattern != MovementPattern.SQUARE) {
            return 0;
        }
        long walking = (long) SQUARE_SIDES * settings.stepTicks;
        long phase = movementTicks % squarePeriod(settings);
        return phase > 0 && phase < walking ? walking - phase : 0;
    }

    private static long squarePeriod(ProfileSettings settings) {
        long walking = (long) SQUARE_SIDES * settings.stepTicks;
        return settings.movementIntervalTicks - walking < SHORTEST_REST_TICKS ? walking : settings.movementIntervalTicks;
    }

    private int nextSquareTurn(LocalPlayer player) {
        Vec3 velocity = player.getDeltaMovement();
        double dx = player.getX() + velocity.x * COAST_TICKS - origin.x;
        double dz = player.getZ() + velocity.z * COAST_TICKS - origin.z;
        if (dx * dx + dz * dz < CENTERED_DISTANCE * CENTERED_DISTANCE) {
            return (squareTurn + 2) % SQUARE_SIDES;
        }
        double yaw = Math.toRadians(player.getYRot());
        boolean goRight = dx * Math.cos(yaw) + dz * Math.sin(yaw) > 0;
        boolean goForward = -dx * Math.sin(yaw) + dz * Math.cos(yaw) < 0;
        if (goForward) {
            return goRight ? 0 : 3;
        }
        return goRight ? 1 : 2;
    }

    private void runReturnHome(Minecraft client, BotConfig config, ProfileSettings settings) {
        ManeuverEngine.Input input = maneuver.tick(client.player, origin, savedYaw, savedPitch,
                config.maxDriftBlocks, horizontalDrift(client.player));
        if (input.status() == ManeuverEngine.Status.FAILED) {
            stop(client, maneuver.failureReason());
            return;
        }
        applyInput(client, input);
        if (input.status() == ManeuverEngine.Status.DONE) {
            Compat.snapRotation(client.player, savedYaw, savedPitch);
            returningHome = false;
            resetMovementPhase(settings);
            if (config.antiAfkEnabled) {
                maneuver.schedule(elapsedTicks, config.antiAfkMinTicks, config.antiAfkMaxTicks);
            }
        }
    }

    private void resumeAfterRejoin(Minecraft client) {
        if (client.player == null || client.level == null || client.player.isDeadOrDying()) {
            stop(client, Lang.tr("stop.rejoin_failed"));
            return;
        }
        Vec3 home = origin;
        float homeYaw = savedYaw;
        float homePitch = savedPitch;
        boolean sameSpot = store.config().rejoinSameSpot && home != null;
        if (sameSpot && (!client.level.dimension().equals(startingDimension) || outsideRoute(client.player))) {
            reconnector.disarm();
            stop(client, Lang.tr("stop.rejoin_elsewhere"));
            return;
        }
        long elapsedBefore = elapsedTicks;
        int maneuversDone = maneuvers;
        int mealsStart = mealsBefore;
        int repairsStart = repairsBefore;
        boolean shiftedBefore = routeShifted;
        double speedBefore = routeSpeed;
        start(client);
        elapsedTicks = elapsedBefore;
        maneuvers = maneuversDone;
        mealsBefore = mealsStart;
        repairsBefore = repairsStart;
        BotConfig config = store.config();
        if (config.antiAfkEnabled) {
            maneuver.schedule(elapsedTicks, config.antiAfkMinTicks, config.antiAfkMaxTicks);
        }
        if (sameSpot && state == State.RUNNING) {
            origin = home;
            routeShifted = shiftedBefore;
            routeSpeed = speedBefore;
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
        return Compat.physicalDown(mapping);
    }

    private boolean updateJump(Minecraft client, ProfileSettings settings, boolean squareOpen) {
        if (!settings.jumpEnabled) {
            jumpPhase = JumpPhase.NONE;
            jumpDue = false;
            return false;
        }
        if (jumpPhase == JumpPhase.NONE) {
            jumpDue |= elapsedTicks % settings.jumpIntervalTicks == 0;
            if (jumpDue && !squareOpen) {
                jumpDue = false;
                jumpPhase = JumpPhase.SETTLE;
                jumpPhaseTicks = 0;
            }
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
            stop(client, Lang.tr("stop.jump"));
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
                long side = tick % squarePeriod(settings) / settings.stepTicks;
                if (side >= SQUARE_SIDES) {
                    yield Movement.NONE;
                }
                yield switch ((int) (side + squareTurn) % SQUARE_SIDES) {
                    case 0 -> Movement.FORWARD;
                    case 1 -> Movement.RIGHT;
                    case 2 -> Movement.BACK;
                    default -> Movement.LEFT;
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
                AfkBotClient.LOGGER.info("Recovery cancelled by disconnect");
                return false;
            }
            failRecovery(client, Lang.tr("recovery.fail.disconnect"));
            return true;
        }
        if (recoveryPhase == RecoveryPhase.IDLE) {
            if (lastRecoveredTick >= 0 && clientTicks - lastRecoveredTick < RECOVERY_COOLDOWN_TICKS
                    && client.player != null && client.player.isDeadOrDying()) {
                failRecovery(client, Lang.tr("recovery.fail.second_death"));
                return true;
            }
            if (!(Compat.screen(client) instanceof DeathScreen)) {
                if (state != State.RUNNING && recoveryStatus.getString().isEmpty()) {
                    recoveryStep(Lang.tr("recovery.step.waiting_death"));
                }
                return false;
            }
            if (lastRecoveredTick >= 0 && clientTicks - lastRecoveredTick < RECOVERY_COOLDOWN_TICKS) {
                failRecovery(client, Lang.tr("recovery.fail.second_death"));
                return true;
            }
            stop(client, Lang.tr("stop.died"));
            recoveryPhase = RecoveryPhase.DEATH_DELAY;
            recoveryTicks = 0;
            recoveryStep(Lang.tr("recovery.step.death_screen"));
            return true;
        }
        if (recoveryPhase == RecoveryPhase.DEATH_DELAY) {
            if (!(Compat.screen(client) instanceof DeathScreen) || client.player == null) {
                failRecovery(client, Lang.tr("recovery.fail.screen_gone"));
                return true;
            }
            if (++recoveryTicks >= RESPAWN_DELAY_TICKS) {
                respawningPlayer = client.player;
                respawningPlayer.respawn();
                recoveryPhase = RecoveryPhase.RESPAWN_WAIT;
                recoveryTicks = 0;
                recoveryStep(Lang.tr("recovery.step.respawn_requested"));
            }
            return true;
        }
        if (recoveryPhase == RecoveryPhase.RESPAWN_WAIT) {
            if (++recoveryTicks > RESPAWN_TIMEOUT_TICKS) {
                failRecovery(client, Lang.tr("recovery.fail.respawn"));
                return true;
            }
            if (client.player != null && client.player != respawningPlayer
                    && !client.player.isDeadOrDying() && client.level != null
                    && Compat.screen(client) == null && !Compat.overlay(client)
                    && Compat.clientLoaded(client)) {
                teleportBaseline = playerTeleportCount;
                backTeleportSeen = false;
                arrivalTicks = 0;
                client.getConnection().sendCommand("back");
                recoveryPhase = RecoveryPhase.BACK_WAIT;
                recoveryTicks = 0;
                recoveryStep(Lang.tr("recovery.step.back_sent"));
            }
            return true;
        }
        if (recoveryPhase == RecoveryPhase.RETURN_TO_ORIGIN) {
            if (client.player == null || client.level == null || client.player.isDeadOrDying()
                    || !client.level.dimension().equals(startingDimension)
                    || Compat.screen(client) != null || Compat.overlay(client)
                    || !Compat.clientLoaded(client)) {
                failRecovery(client, Lang.tr("recovery.fail.return"));
                return true;
            }
            ManeuverEngine.Input input = maneuver.tick(client.player, origin, savedYaw, savedPitch,
                    store.config().maxDriftBlocks, horizontalDrift(client.player));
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
            failRecovery(client, Lang.tr("recovery.fail.back"));
            return true;
        }
        if (client.player != null && client.player.isDeadOrDying()) {
            failRecovery(client, Lang.tr("recovery.fail.death_during_back"));
            return true;
        }
        if (playerTeleportCount > teleportBaseline) {
            teleportBaseline = playerTeleportCount;
            arrivalTicks = 0;
            if (!backTeleportSeen) {
                backTeleportSeen = true;
                recoveryStep(Lang.tr("recovery.step.back_arrived"));
            }
        }
        if (backTeleportSeen && client.player != null && client.level != null
                && Compat.screen(client) == null && !Compat.overlay(client)
                && Compat.clientLoaded(client)) {
            if (++arrivalTicks >= 5) {
                if (!client.level.dimension().equals(startingDimension)
                        || outsideRoute(client.player)) {
                    failRecovery(client, Lang.tr("recovery.fail.out_of_bounds"));
                    return true;
                }
                maneuver.startReturnOnly();
                recoveryPhase = RecoveryPhase.RETURN_TO_ORIGIN;
                recoveryStep(Lang.tr("recovery.step.returning"));
            }
        } else {
            arrivalTicks = 0;
        }
        return true;
    }

    private void recoveryStep(Component status) {
        recoveryStatus = status;
        AfkBotClient.LOGGER.info("AFK Bot: {}", status.getString());
    }

    private void failRecovery(Minecraft client, Component reason) {
        recoveryArmed = false;
        resumeAfterRecovery = false;
        recoveryPhase = RecoveryPhase.IDLE;
        respawningPlayer = null;
        recoveryStatus = Component.empty();
        recoveryNoticeUntil = 0;
        stop(client, reason);
    }

    private void resumeRecovered(Minecraft client) {
        Compat.snapRotation(client.player, savedYaw, savedPitch);
        recoveryPhase = RecoveryPhase.IDLE;
        respawningPlayer = null;
        if (!resumeAfterRecovery) {
            recoveryArmed = false;
            recoveryStatus = Component.empty();
            stop(client, Lang.tr("stop.returned"));
            return;
        }
        resetMovementPhase(activeProfile.settings());
        keepRunningUnfocused(client);
        if (store.config().antiAfkEnabled) {
            maneuver.schedule(elapsedTicks, store.config().antiAfkMinTicks, store.config().antiAfkMaxTicks);
        }
        state = State.RUNNING;
        stopReason = Component.empty();
        lastRecoveredTick = clientTicks;
        recoveryNoticeUntil = clientTicks + 100;
        recoveryStep(Lang.tr("recovery.step.resumed"));
    }

    public void openMenu(Minecraft client) {
        suspendForMenu(client);
        Compat.setScreen(client, new AfkScreen(store, this, null));
    }

    public void suspendForMenu(Minecraft client) {
        resumeAfterRecovery = false;
        reconnector.disarm();
        if (recoveryPhase != RecoveryPhase.IDLE) {
            failRecovery(client, Lang.tr("recovery.fail.menu"));
        }
        if (state == State.RUNNING) {
            pause(client);
        } else {
            releaseKeys();
        }
    }

    public void start(Minecraft client) {
        if (client.player == null || client.level == null || client.getConnection() == null) {
            halt(client, Lang.tr("stop.no_world"), false);
            return;
        }
        nearbyTicks = 0;
        maneuvers = 0;
        mealsBefore = eater.meals();
        repairsBefore = mender.repairs();
        inventoryWarned = false;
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
        recoveryStatus = Component.empty();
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
        jumpDue = false;
        squareTurn = 2;
        routeShifted = false;
        routeSpeed = 0;
        stopReason = Component.empty();
        keepRunningUnfocused(client);
        state = State.RUNNING;
        AfkBotClient.LOGGER.info("AFK Bot started: {}", activeProfile.name());
    }

    public void pause(Minecraft client) {
        resumeAfterRecovery = false;
        reconnector.disarm();
        pause(client, Lang.tr("pause.menu"));
    }

    private void pause(Minecraft client, Component reason) {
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
            AfkBotClient.LOGGER.info("AFK Bot paused: {}", reason.getString());
        }
    }

    public void stop(Minecraft client, Component reason) {
        halt(client, reason, true);
    }

    private void halt(Minecraft client, Component reason, boolean alert) {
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
        AfkBotClient.LOGGER.warn("AFK Bot stopped: {}", reason.getString());
        Compat.toast(client, STOP_TOAST, Lang.tr("toast.stopped"), reason);
        if (alert) {
            float health = client.player != null ? client.player.getHealth() : 0.0F;
            Component summary = store.config().alertSummary ? Lang.tr("alert.summary",
                    eater.meals() - mealsBefore, mender.repairs() - repairsBefore, maneuvers) : null;
            alerts.stopped(client, store.config(), reason, activeProfile.name(), formatElapsed(), health, summary);
        }
    }

    public void stopManually(Minecraft client) {
        reconnector.disarm();
        recoveryArmed = false;
        resumeAfterRecovery = false;
        recoveryPhase = RecoveryPhase.IDLE;
        respawningPlayer = null;
        recoveryStatus = Component.empty();
        recoveryNoticeUntil = 0;
        halt(client, Lang.tr("stop.manual"), false);
    }

    private void releaseKeys() {
        for (KeyMapping mapping : ownedKeys) {
            ((KeyMappingAccess) mapping).afkbot$setDownDirect(false);
        }
        KeyMapping.releaseAll();
        for (KeyMapping mapping : ownedKeys) {
            Compat.releaseScreenRestore(mapping);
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

    public HudView hudView() {
        if (!store.config().showHud || state == State.STOPPED && stopReason.getString().isEmpty() && !recoveryArmed) {
            return null;
        }
        Minecraft client = Minecraft.getInstance();
        Component line = Component.literal("AFK Bot · " + activeProfile.name() + " · " + formatElapsed());
        Component detail = maneuver.active() ? Lang.tr("hud.maneuver")
                : eater.active() ? Lang.tr("hud.eating")
                : mender.active() ? Lang.tr("hud.swapping")
                : state == State.RUNNING ? clientTicks < recoveryNoticeUntil ? recoveryStatus
                        : activity(client)
                : state == State.PAUSED ? Lang.tr("hud.paused", stopReason) : Lang.tr("hud.stopped", stopReason);
        Component recoveryLine = recoveryPhase != RecoveryPhase.IDLE ? recoveryStatus
                : recoveryArmed && state != State.RUNNING ? Lang.tr("hud.recovery_waiting") : null;
        return new HudView(line, detail, recoveryLine, state == State.RUNNING);
    }

    private Component activity(Minecraft client) {
        if (!eater.warning().getString().isEmpty()) {
            return eater.warning();
        }
        if (!mender.warning().getString().isEmpty()) {
            return mender.warning();
        }
        if (inventoryWarned && store.config().inventoryAlert) {
            return Lang.tr("hud.inventory");
        }
        MutableComponent text = Lang.tr("hud.active");
        if (store.config().autoEatEnabled && client.player != null) {
            text.append(Lang.tr("hud.hunger", client.player.getFoodData().getFoodLevel() / 2.0F));
        }
        if (store.config().autoMendEnabled && mender.repairingSlot() >= 0) {
            text.append(Lang.tr("hud.repairing", mender.repairingSlot() + 1));
        }
        return text;
    }

    public String formatElapsed() {
        long seconds = elapsedTicks / 20;
        return String.format("%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    private enum Movement { NONE, LEFT, RIGHT, FORWARD, BACK }

    private enum JumpPhase { NONE, SETTLE, AIR }

    private enum RecoveryPhase { IDLE, DEATH_DELAY, RESPAWN_WAIT, BACK_WAIT, RETURN_TO_ORIGIN }
}
