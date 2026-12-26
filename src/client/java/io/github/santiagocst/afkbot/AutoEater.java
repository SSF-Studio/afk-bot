package io.github.santiagocst.afkbot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.food.FoodProperties;

public final class AutoEater {
    private static final int SELECT_DELAY_TICKS = 5;
    private static final int EAT_TIMEOUT_TICKS = 100;
    private static final int SETTLE_TICKS = 20;
    private static final int RETRY_TICKS = 200;

    private enum Phase { IDLE, SELECTING, EATING, SETTLING }

    private Phase phase = Phase.IDLE;
    private int ticks;
    private int meals;
    private int retryTicks;
    private int foodSlot;
    private int previousSlot;
    private int hungerBefore;
    private Component warning = Component.empty();

    public boolean active() {
        return phase != Phase.IDLE;
    }

    public int meals() {
        return meals;
    }

    public Component warning() {
        return warning;
    }

    public boolean tryStart(LocalPlayer player, int slot, int eatAtHunger, boolean canPause) {
        int hunger = player.getFoodData().getFoodLevel();
        if (hunger > eatAtHunger) {
            retryTicks = 0;
            warning = Component.empty();
            return false;
        }
        if (retryTicks > 0) {
            retryTicks--;
            return false;
        }
        if (!canPause) {
            return false;
        }
        FoodProperties food = player.getInventory().getItem(slot).get(DataComponents.FOOD);
        if (food == null) {
            warn(Lang.tr("warn.no_food", slot + 1));
            return false;
        }
        if (!player.canEat(food.canAlwaysEat())) {
            return false;
        }
        foodSlot = slot;
        previousSlot = Compat.selectedSlot(player);
        hungerBefore = hunger;
        Compat.selectSlot(player, foodSlot);
        phase = Phase.SELECTING;
        ticks = 0;
        warning = Component.empty();
        AfkBotClient.LOGGER.info("AFK Bot: eating from slot {}", foodSlot + 1);
        return true;
    }

    public boolean tick(Minecraft client) {
        LocalPlayer player = client.player;
        ticks++;
        if (phase == Phase.SELECTING) {
            if (ticks < SELECT_DELAY_TICKS) {
                return false;
            }
            if (Compat.selectedSlot(player) == foodSlot
                    && player.getMainHandItem().has(DataComponents.FOOD)) {
                client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
            }
            if (!player.isUsingItem()) {
                fail(player);
                return false;
            }
            phase = Phase.EATING;
            ticks = 0;
            return true;
        }
        if (phase == Phase.EATING) {
            if (player.isUsingItem() && ticks <= EAT_TIMEOUT_TICKS) {
                return true;
            }
            restoreSlot(player);
            phase = Phase.SETTLING;
            ticks = 0;
            return false;
        }
        if (ticks >= SETTLE_TICKS) {
            phase = Phase.IDLE;
            int hunger = player.getFoodData().getFoodLevel();
            if (hunger <= hungerBefore) {
                warn(Lang.tr("warn.eat_failed"));
            } else {
                meals++;
                AfkBotClient.LOGGER.info("AFK Bot: ate; hunger from {} to {}", hungerBefore, hunger);
            }
        }
        return false;
    }

    public void cancel(LocalPlayer player) {
        if (player != null && (phase == Phase.SELECTING || phase == Phase.EATING)) {
            restoreSlot(player);
        }
        phase = Phase.IDLE;
    }

    public void reset(LocalPlayer player) {
        cancel(player);
        retryTicks = 0;
        warning = Component.empty();
    }

    private void fail(LocalPlayer player) {
        restoreSlot(player);
        phase = Phase.IDLE;
        warn(Lang.tr("warn.eat_failed"));
    }

    private void warn(Component message) {
        warning = message;
        retryTicks = RETRY_TICKS;
        AfkBotClient.LOGGER.warn("AFK Bot: {}", message.getString());
    }

    private void restoreSlot(LocalPlayer player) {
        if (Compat.selectedSlot(player) == foodSlot) {
            Compat.selectSlot(player, previousSlot);
        }
    }
}
