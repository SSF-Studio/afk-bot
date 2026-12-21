package io.github.santiagocst.afkbot;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.santiagocst.afkbot.mixin.ToggleKeyMappingAccess;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ToggleKeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ClickType;

import java.util.function.Function;
import java.util.function.Supplier;

public final class Compat {
    private static final int OFFHAND_BUTTON = 40;
    private static KeyMapping.Category category;

    private Compat() { }

    public static Screen screen(Minecraft client) {
        return client.screen;
    }

    public static void setScreen(Minecraft client, Screen screen) {
        client.setScreen(screen);
    }

    public static boolean overlay(Minecraft client) {
        return client.getOverlay() != null;
    }

    public static void toast(Minecraft client, SystemToast.SystemToastId id, Component title, Component message) {
        SystemToast.addOrUpdate(client.getToastManager(), id, title, message);
    }

    public static void alarm(Minecraft client, float pitch) {
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), pitch, 1.0F));
    }

    public static boolean physicalDown(KeyMapping mapping) {
        InputConstants.Key key = KeyBindingHelper.getBoundKeyOf(mapping);
        return key.getType() == InputConstants.Type.KEYSYM
                ? InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key.getValue()) : mapping.isDown();
    }

    public static void connect(Minecraft client, ServerAddress address, ServerData data) {
        ConnectScreen.startConnecting(new TitleScreen(), client, address, data, false, null);
    }

    public static boolean clientLoaded(Minecraft client) {
        return client.level != null && client.player != null && !(client.screen instanceof LevelLoadingScreen);
    }

    public static int selectedSlot(LocalPlayer player) {
        return player.getInventory().getSelectedSlot();
    }

    public static void selectSlot(LocalPlayer player, int slot) {
        player.getInventory().setSelectedSlot(slot);
    }

    public static void swapWithOffhand(Minecraft client, LocalPlayer player, int slot) {
        client.gameMode.handleInventoryMouseClick(player.inventoryMenu.containerId, slot, OFFHAND_BUTTON, ClickType.SWAP, player);
    }

    public static void snapRotation(LocalPlayer player, float yaw, float pitch) {
        player.absSnapRotationTo(yaw, pitch);
    }

    public static <T> CycleButton.Builder<T> cycle(Function<T, Component> label, T initial) {
        return CycleButton.builder(label).withInitialValue(initial);
    }

    public static void releaseScreenRestore(KeyMapping mapping) {
        if (mapping instanceof ToggleKeyMapping) {
            ((ToggleKeyMappingAccess) mapping).afkbot$setRestoreOnScreenClose(false);
        }
    }

    public static KeyMapping registerKey(String name, int key) {
        if (category == null) {
            category = KeyMapping.Category.register(ResourceLocation.fromNamespaceAndPath("afkbot", "controls"));
        }
        return KeyBindingHelper.registerKeyBinding(new KeyMapping(name, key, category));
    }

    public static void registerHud(Supplier<HudView> view) {
        HudElementRegistry.addLast(ResourceLocation.fromNamespaceAndPath("afkbot", "status"), (graphics, deltaTracker) -> {
            HudView current = view.get();
            if (current != null) {
                draw(graphics, current);
            }
        });
    }

    private static void draw(GuiGraphics graphics, HudView view) {
        Minecraft client = Minecraft.getInstance();
        int width = Math.max(client.font.width(view.line()), client.font.width(view.detail()));
        if (view.recovery() != null) {
            width = Math.max(width, client.font.width(view.recovery()));
        }
        width += 12;
        graphics.fill(5, 5, width + 5, view.recovery() == null ? 31 : 43, 0xA0000000);
        graphics.drawString(client.font, view.line(), 11, 9, 0xFFFFFFFF, true);
        graphics.drawString(client.font, view.detail(), 11, 20, view.running() ? 0xFF9AE6A0 : 0xFFFFCC80, true);
        if (view.recovery() != null) {
            graphics.drawString(client.font, view.recovery(), 11, 31, 0xFFFFCC80, true);
        }
    }
}
