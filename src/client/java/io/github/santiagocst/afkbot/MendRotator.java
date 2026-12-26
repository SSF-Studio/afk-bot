package io.github.santiagocst.afkbot;

import io.github.santiagocst.afkbot.mixin.KeyMappingAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;

public final class MendRotator {
    private static final int SELECT_DELAY_TICKS = 5;
    private static final int SWAP_DELAY_TICKS = 15;
    private static final int SWAP_TIMEOUT_TICKS = 60;
    private static final int SETTLE_TICKS = 10;
    private static final int RETRY_TICKS = 200;
    private static final int HOTBAR_SLOTS = 9;
    private static final int INVENTORY_SLOTS = 36;

    private enum Phase { IDLE, SELECTING, SWAPPING, SETTLING }

    private Phase phase = Phase.IDLE;
    private int ticks;
    private int repairs;
    private int retryTicks;
    private int workSlot;
    private int previousSlot;
    private boolean taking;
    private Item workItem;
    private Item repairing;
    private int homeSlot = -1;
    private Component warning = Component.empty();

    public boolean active() {
        return phase != Phase.IDLE;
    }

    public int repairs() {
        return repairs;
    }

    public Component warning() {
        return warning;
    }

    public int repairingSlot() {
        return repairing == null ? -1 : homeSlot;
    }

    public static boolean hasMending(ItemStack stack) {
        return !stack.isEmpty() && stack.isDamageableItem()
                && stack.getEnchantments().keySet().stream().anyMatch(holder -> holder.is(Enchantments.MENDING));
    }

    public boolean tryStart(LocalPlayer player, int reservedSlot, boolean canPause) {
        if (retryTicks > 0) {
            retryTicks--;
            return false;
        }
        if (!canPause) {
            return false;
        }
        ItemStack offhand = player.getOffhandItem();
        if (repairing != null && offhand.getItem() != repairing) {
            repairing = null;
        }
        if (repairing != null) {
            if (offhand.isDamaged()) {
                return false;
            }
            begin(player, homeSlot, repairing, false);
            return true;
        }
        if (hasMending(offhand) && offhand.isDamaged()) {
            return false;
        }
        int held = Compat.selectedSlot(player);
        for (int slot = 0; slot < INVENTORY_SLOTS; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (slot != held && slot != reservedSlot && hasMending(stack) && stack.isDamaged()) {
                begin(player, slot, stack.getItem(), true);
                return true;
            }
        }
        return false;
    }

    public void tick(Minecraft client) {
        LocalPlayer player = client.player;
        ticks++;
        if (phase == Phase.SELECTING) {
            if (ticks >= SELECT_DELAY_TICKS) {
                if (workSlot < HOTBAR_SLOTS) {
                    KeyMappingAccess swap = (KeyMappingAccess) client.options.keySwapOffhand;
                    swap.afkbot$setClickCount(swap.afkbot$getClickCount() + 1);
                } else {
                    Compat.swapWithOffhand(client, player, workSlot);
                }
                phase = Phase.SWAPPING;
                ticks = 0;
            }
            return;
        }
        if (phase == Phase.SWAPPING) {
            if (ticks < SWAP_DELAY_TICKS) {
                return;
            }
            ItemStack result = taking ? player.getOffhandItem() : player.getInventory().getItem(workSlot);
            if (result.getItem() == workItem) {
                if (!taking) {
                    repairs++;
                }
                repairing = taking ? workItem : null;
                homeSlot = taking ? workSlot : -1;
                finish(player);
            } else if (ticks >= SWAP_TIMEOUT_TICKS) {
                finish(player);
                warning = Lang.tr("warn.swap_failed");
                retryTicks = RETRY_TICKS;
                AfkBotClient.LOGGER.warn("AFK Bot: {}", warning.getString());
            }
            return;
        }
        if (ticks >= SETTLE_TICKS) {
            phase = Phase.IDLE;
        }
    }

    public void cancel(LocalPlayer player) {
        if (player != null && (phase == Phase.SELECTING || phase == Phase.SWAPPING)) {
            if (phase == Phase.SWAPPING && taking) {
                repairing = workItem;
                homeSlot = workSlot;
            }
            restoreSlot(player);
        }
        phase = Phase.IDLE;
    }

    public void reset(LocalPlayer player) {
        cancel(player);
        retryTicks = 0;
        warning = Component.empty();
    }

    private void begin(LocalPlayer player, int slot, Item item, boolean take) {
        workSlot = slot;
        workItem = item;
        taking = take;
        previousSlot = Compat.selectedSlot(player);
        if (workSlot < HOTBAR_SLOTS) {
            Compat.selectSlot(player, workSlot);
        }
        phase = Phase.SELECTING;
        ticks = 0;
        warning = Component.empty();
        AfkBotClient.LOGGER.info(take ? "AFK Bot: repairing the item in slot {}"
                : "AFK Bot: item repaired; returning to slot {}", workSlot + 1);
    }

    private void finish(LocalPlayer player) {
        restoreSlot(player);
        phase = Phase.SETTLING;
        ticks = 0;
    }

    private void restoreSlot(LocalPlayer player) {
        if (Compat.selectedSlot(player) == workSlot) {
            Compat.selectSlot(player, previousSlot);
        }
    }
}
