package io.github.santiagocst.afkbot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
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
    private int retryTicks;
    private int foodSlot;
    private int previousSlot;
    private int hungerBefore;
    private String warning = "";

    public boolean active() {
        return phase != Phase.IDLE;
    }

    public String warning() {
        return warning;
    }

    public boolean tryStart(LocalPlayer player, int slot, int eatAtHunger) {
        int hunger = player.getFoodData().getFoodLevel();
        if (hunger > eatAtHunger) {
            retryTicks = 0;
            warning = "";
            return false;
        }
        if (retryTicks > 0) {
            retryTicks--;
            return false;
        }
        FoodProperties food = player.getInventory().getItem(slot).get(DataComponents.FOOD);
        if (food == null) {
            warn("Sin comida en la ranura " + (slot + 1));
            return false;
        }
        if (!player.canEat(food.canAlwaysEat())) {
            return false;
        }
        foodSlot = slot;
        previousSlot = player.getInventory().getSelectedSlot();
        hungerBefore = hunger;
        player.getInventory().setSelectedSlot(foodSlot);
        phase = Phase.SELECTING;
        ticks = 0;
        warning = "";
        AfkBotClient.LOGGER.info("AFK Bot: comiendo de la ranura {}", foodSlot + 1);
        return true;
    }

    public boolean tick(Minecraft client) {
        LocalPlayer player = client.player;
        ticks++;
        if (phase == Phase.SELECTING) {
            if (ticks < SELECT_DELAY_TICKS) {
                return false;
            }
            if (player.getInventory().getSelectedSlot() == foodSlot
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
                warn("No se pudo comer");
            } else {
                AfkBotClient.LOGGER.info("AFK Bot: comió; hambre de {} a {}", hungerBefore, hunger);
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
        warning = "";
    }

    private void fail(LocalPlayer player) {
        restoreSlot(player);
        phase = Phase.IDLE;
        warn("No se pudo comer");
    }

    private void warn(String message) {
        warning = message;
        retryTicks = RETRY_TICKS;
        AfkBotClient.LOGGER.warn("AFK Bot: {}", message);
    }

    private void restoreSlot(LocalPlayer player) {
        if (player.getInventory().getSelectedSlot() == foodSlot) {
            player.getInventory().setSelectedSlot(previousSlot);
        }
    }
}
