package io.github.santiagocst.afkbot;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

public final class ManeuverEngine {
    public enum Status { RUNNING, DONE, FAILED }

    public record Input(boolean forward, boolean back, boolean left, boolean right,
                        boolean jump, boolean sneak, Status status) {
        public static final Input NONE = new Input(false, false, false, false, false, false, Status.RUNNING);
        public static final Input DONE = new Input(false, false, false, false, false, false, Status.DONE);
        public static final Input FAILED = new Input(false, false, false, false, false, false, Status.FAILED);
    }

    private static final int SPRINT_TAP_TICKS = 8;
    private static final int RETURN_TICKS = 100;
    private static final double NEAR_RETURN_BLOCKS = 2.0;
    private static final double SLOWEST_RETURN_SPEED = 0.15;

    private enum Phase { IDLE, SETTLE, ACTIONS, RETURN, RESTORE }
    private enum Action { LOOK, JUMP, SNEAK, STEP, IDLE }

    private final Random random = new Random();
    private Phase phase = Phase.IDLE;
    private Action[] actions = new Action[0];
    private Action[] lastActions = new Action[0];
    private int actionIndex;
    private int actionTicks;
    private int actionDuration;
    private int returnTicks;
    private int returnLimit = RETURN_TICKS;
    private int stableTicks;
    private boolean jumpStarted;
    private boolean seenAir;
    private float lookStartYaw;
    private float lookStartPitch;
    private float lookDeltaYaw;
    private float lookDeltaPitch;
    private Input stepInput = Input.NONE;
    private long nextAt;
    private boolean moveCamera;
    private boolean moveCharacter;
    private Component failureReason = Component.empty();

    public boolean active() {
        return phase != Phase.IDLE;
    }

    public boolean due(long elapsedTicks) {
        return !active() && elapsedTicks >= nextAt;
    }

    public Component failureReason() {
        return failureReason;
    }

    public void schedule(long elapsedTicks, int minTicks, int maxTicks) {
        int lower = Math.max(1, Math.min(minTicks, maxTicks));
        int upper = Math.max(lower, Math.max(minTicks, maxTicks));
        nextAt = elapsedTicks + lower + random.nextInt(upper - lower + 1);
    }

    public int jitteredActionInterval(int baseTicks) {
        return Math.max(1, (int) Math.round(baseTicks * (0.8 + random.nextDouble() * 0.4)));
    }

    public static boolean hasActions(BotConfig config) {
        return !availableActions(config).isEmpty();
    }

    public static boolean needsGround(BotConfig config) {
        return config.antiAfkMovement || config.antiAfkJump || config.antiAfkSneak;
    }

    private static List<Action> availableActions(BotConfig config) {
        List<Action> available = new ArrayList<>();
        if (config.antiAfkCamera) {
            available.add(Action.LOOK);
        }
        if (config.antiAfkMovement && config.maxDriftBlocks >= 1.2) {
            available.add(Action.STEP);
        }
        if (config.antiAfkJump) {
            available.add(Action.JUMP);
        }
        if (config.antiAfkSneak) {
            available.add(Action.SNEAK);
        }
        return available;
    }

    public void start(BotConfig config) {
        moveCamera = config.antiAfkCamera;
        moveCharacter = config.antiAfkMovement;
        List<Action> available = availableActions(config);
        available.add(Action.IDLE);
        do {
            actions = new Action[random.nextInt(2, 5)];
            for (int index = 0; index < actions.length; index++) {
                Action choice;
                do {
                    choice = available.get(random.nextInt(available.size()));
                } while (index > 0 && choice == actions[index - 1]);
                actions[index] = choice;
            }
        } while (Arrays.equals(actions, lastActions) || moveCamera && !Arrays.asList(actions).contains(Action.LOOK));
        lastActions = actions.clone();
        phase = Phase.SETTLE;
        actionIndex = 0;
        actionTicks = 0;
        failureReason = Component.empty();
    }

    public void cancel() {
        phase = Phase.IDLE;
    }

    public void startReturnOnly() {
        moveCamera = true;
        moveCharacter = true;
        phase = Phase.RETURN;
        returnTicks = 0;
        stableTicks = 0;
        failureReason = Component.empty();
    }

    public Input tick(LocalPlayer player, Vec3 origin, float savedYaw, float savedPitch, double maxDrift,
                      double horizontalDrift) {
        double dy = player.getY() - origin.y;
        boolean outOfHeight = dy < -maxDrift || dy > maxDrift
                && (player.onGround() || player.isInWater() || player.isInLava());
        if (horizontalDrift > maxDrift || outOfHeight) {
            failureReason = Lang.tr("stop.maneuver_drift");
            return Input.FAILED;
        }
        if (phase == Phase.SETTLE) {
            if (++actionTicks >= 10) {
                phase = Phase.ACTIONS;
                configureAction(player, origin, maxDrift);
            }
            return Input.NONE;
        }
        if (phase == Phase.ACTIONS) {
            Input input = tickAction(player, origin, maxDrift);
            if (phase == Phase.RETURN && !moveCharacter) {
                beginRestore(player, savedYaw, savedPitch);
            }
            return input;
        }
        if (phase == Phase.RETURN) {
            return tickReturn(player, origin, savedYaw, savedPitch);
        }
        if (phase == Phase.RESTORE) {
            if (++returnTicks > returnLimit) {
                failureReason = Lang.tr("stop.maneuver_return");
                return Input.FAILED;
            }
            if (++actionTicks >= actionDuration) {
                Compat.snapRotation(player, savedYaw, savedPitch);
                if (!moveCharacter || player.position().distanceToSqr(origin) <= 0.15 * 0.15
                        && player.getDeltaMovement().horizontalDistanceSqr() <= 0.025 * 0.025) {
                    phase = Phase.IDLE;
                    return Input.DONE;
                }
                phase = Phase.RETURN;
                stableTicks = 0;
                return Input.NONE;
            }
            rotate(player, actionTicks / (double) actionDuration);
            return Input.NONE;
        }
        return Input.NONE;
    }

    private void beginRestore(LocalPlayer player, float savedYaw, float savedPitch) {
        phase = Phase.RESTORE;
        actionTicks = 0;
        actionDuration = random.nextInt(12, 25);
        lookStartYaw = player.getYRot();
        lookStartPitch = player.getXRot();
        lookDeltaYaw = (float) Math.IEEEremainder(savedYaw - lookStartYaw, 360.0);
        lookDeltaPitch = savedPitch - lookStartPitch;
    }

    private Input tickAction(LocalPlayer player, Vec3 origin, double maxDrift) {
        Action action = actions[actionIndex];
        if (action == Action.JUMP) {
            if (++actionTicks > 50) {
                failureReason = Lang.tr("stop.maneuver_jump");
                return Input.FAILED;
            }
            if (!jumpStarted && player.onGround()) {
                jumpStarted = true;
                return new Input(false, false, false, false, true, false, Status.RUNNING);
            }
            if (jumpStarted) {
                seenAir |= !player.onGround();
                if (seenAir && player.onGround()) {
                    advanceAction(player, origin, maxDrift);
                }
            }
            return Input.NONE;
        }
        Input input = action == Action.STEP ? stepInput
                : action == Action.SNEAK ? new Input(false, false, false, false, false, true, Status.RUNNING)
                : Input.NONE;
        if (action == Action.LOOK) {
            rotate(player, (actionTicks + 1.0) / actionDuration);
        }
        if (++actionTicks >= actionDuration) {
            advanceAction(player, origin, maxDrift);
        }
        return input;
    }

    private void configureAction(LocalPlayer player, Vec3 origin, double maxDrift) {
        actionTicks = 0;
        Action action = actions[actionIndex];
        switch (action) {
            case LOOK -> {
                actionDuration = random.nextInt(18, 37);
                lookStartYaw = player.getYRot();
                lookStartPitch = player.getXRot();
                float angle = random.nextInt(30, 361);
                lookDeltaYaw = random.nextBoolean() ? angle : -angle;
                float desiredPitch = random.nextInt(-65, 66);
                if (Math.abs(desiredPitch - lookStartPitch) < 8.0F) {
                    desiredPitch = lookStartPitch < 0 ? 25.0F : -25.0F;
                }
                lookDeltaPitch = desiredPitch - lookStartPitch;
            }
            case JUMP -> {
                jumpStarted = false;
                seenAir = false;
            }
            case SNEAK -> actionDuration = random.nextInt(8, 26);
            case STEP -> {
                actionDuration = random.nextInt(2, 5);
                stepInput = chooseStep(player, origin, maxDrift);
            }
            case IDLE -> actionDuration = random.nextInt(7, 21);
        }
    }

    private Input chooseStep(LocalPlayer player, Vec3 origin, double maxDrift) {
        double dx = origin.x - player.getX();
        double dz = origin.z - player.getZ();
        int choice;
        if (dx * dx + dz * dz > Math.min(0.3, maxDrift * 0.4) * Math.min(0.3, maxDrift * 0.4)) {
            double yaw = Math.toRadians(player.getYRot());
            double localX = dx * Math.cos(yaw) + dz * Math.sin(yaw);
            double localZ = -dx * Math.sin(yaw) + dz * Math.cos(yaw);
            choice = Math.abs(localX) > Math.abs(localZ) ? localX > 0 ? 2 : 3 : localZ > 0 ? 0 : 1;
        } else {
            choice = random.nextInt(4);
        }
        return switch (choice) {
            case 0 -> new Input(true, false, false, false, false, false, Status.RUNNING);
            case 1 -> new Input(false, true, false, false, false, false, Status.RUNNING);
            case 2 -> new Input(false, false, true, false, false, false, Status.RUNNING);
            default -> new Input(false, false, false, true, false, false, Status.RUNNING);
        };
    }

    private void advanceAction(LocalPlayer player, Vec3 origin, double maxDrift) {
        if (++actionIndex >= actions.length) {
            phase = Phase.RETURN;
            returnTicks = 0;
            stableTicks = 0;
        } else {
            configureAction(player, origin, maxDrift);
        }
    }

    private Input tickReturn(LocalPlayer player, Vec3 origin, float savedYaw, float savedPitch) {
        Vec3 position = player.position();
        if (returnTicks == 0) {
            double distance = Math.hypot(origin.x - position.x, origin.z - position.z);
            returnLimit = distance <= NEAR_RETURN_BLOCKS ? RETURN_TICKS
                    : RETURN_TICKS + (int) Math.ceil(distance / SLOWEST_RETURN_SPEED);
            if (distance > NEAR_RETURN_BLOCKS) {
                beginRestore(player, savedYaw, savedPitch);
            }
        }
        if (++returnTicks > returnLimit) {
            failureReason = Lang.tr("stop.maneuver_return");
            return Input.FAILED;
        }
        if (phase == Phase.RESTORE) {
            return Input.NONE;
        }
        Vec3 velocity = player.getDeltaMovement();
        if (position.distanceToSqr(origin) <= 0.15 * 0.15
                && velocity.horizontalDistanceSqr() <= 0.025 * 0.025 && player.onGround()) {
            if (++stableTicks >= (moveCamera ? 3 : SPRINT_TAP_TICKS)) {
                if (!moveCamera) {
                    phase = Phase.IDLE;
                    return Input.DONE;
                }
                beginRestore(player, savedYaw, savedPitch);
            }
            return Input.NONE;
        } else {
            stableTicks = 0;
        }
        double targetX = origin.x - position.x - velocity.x * 1.5;
        double targetZ = origin.z - position.z - velocity.z * 1.5;
        double yaw = Math.toRadians(player.getYRot());
        double localX = targetX * Math.cos(yaw) + targetZ * Math.sin(yaw);
        double localZ = -targetX * Math.sin(yaw) + targetZ * Math.cos(yaw);
        return new Input(localZ > 0.1, localZ < -0.1, localX > 0.1, localX < -0.1,
                false, false, Status.RUNNING);
    }

    private void rotate(LocalPlayer player, double progress) {
        double eased = progress * progress * (3.0 - 2.0 * progress);
        player.setYRot((float) (lookStartYaw + lookDeltaYaw * eased));
        player.setXRot((float) (lookStartPitch + lookDeltaPitch * eased));
    }
}
