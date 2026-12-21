package io.github.santiagocst.afkbot;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.santiagocst.afkbot.mixin.ToggleKeyMappingAccess;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ToggleKeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.ContainerInput;

import java.util.function.Function;
import java.util.function.Supplier;

public final class Compat {
    private static final int OFFHAND_BUTTON = 40;
    private static KeyMapping.Category category;

    private Compat() { }

    public static Screen screen(Minecraft client) {
        return client.gui.screen();
    }

    public static void setScreen(Minecraft client, Screen screen) {
        client.gui.setScreen(screen);
    }

    public static boolean overlay(Minecraft client) {
        return client.gui.overlay() != null;
    }

    public static void toast(Minecraft client, SystemToast.SystemToastId id, Component title, Component message) {
        SystemToast.addOrUpdate(client.gui.toastManager(), id, title, message);
    }

    public static void alarm(Minecraft client, float pitch) {
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), pitch, 1.0F));
    }

    public static boolean physicalDown(KeyMapping mapping) {
        InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(mapping);
        return key.getType() == InputConstants.Type.KEYSYM
                ? InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key.getValue()) : mapping.isDown();
    }

    public static void connect(Minecraft client, ServerAddress address, ServerData data) {
        ConnectScreen.startConnecting(new TitleScreen(), client, address, data, false, null);
    }

    public static boolean clientLoaded(Minecraft client) {
        return client.getConnection() != null && client.getConnection().hasClientLoaded();
    }

    public static int selectedSlot(LocalPlayer player) {
        return player.getInventory().getSelectedSlot();
    }

    public static void selectSlot(LocalPlayer player, int slot) {
        player.getInventory().setSelectedSlot(slot);
    }

    public static void swapWithOffhand(Minecraft client, LocalPlayer player, int slot) {
        client.gameMode.handleContainerInput(player.inventoryMenu.containerId, slot, OFFHAND_BUTTON, ContainerInput.SWAP, player);
    }

    public static void snapRotation(LocalPlayer player, float yaw, float pitch) {
        player.absSnapRotationTo(yaw, pitch);
    }

    public static <T> CycleButton.Builder<T> cycle(Function<T, Component> label, T initial) {
        return CycleButton.builder(label, initial);
    }

    public static void releaseScreenRestore(KeyMapping mapping) {
        if (mapping instanceof ToggleKeyMapping) {
            ((ToggleKeyMappingAccess) mapping).afkbot$setRestoreOnScreenClose(false);
        }
    }

    public static KeyMapping registerKey(String name, int key) {
        if (category == null) {
            category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("afkbot", "controls"));
        }
        return KeyMappingHelper.registerKeyMapping(new KeyMapping(name, key, category));
    }

    public static void registerHud(Supplier<HudView> view) {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("afkbot", "status"), (graphics, deltaTracker) -> {
            HudView current = view.get();
            if (current != null) {
                draw(graphics, current);
            }
        });
    }

    private static void draw(GuiGraphicsExtractor graphics, HudView view) {
        Minecraft client = Minecraft.getInstance();
        int width = Math.max(client.font.width(view.line()), client.font.width(view.detail()));
        if (view.recovery() != null) {
            width = Math.max(width, client.font.width(view.recovery()));
        }
        width += 12;
        graphics.fill(5, 5, width + 5, view.recovery() == null ? 31 : 43, 0xA0000000);
        graphics.text(client.font, view.line(), 11, 9, 0xFFFFFFFF, true);
        graphics.text(client.font, view.detail(), 11, 20, view.running() ? 0xFF9AE6A0 : 0xFFFFCC80, true);
        if (view.recovery() != null) {
            graphics.text(client.font, view.recovery(), 11, 31, 0xFFFFCC80, true);
        }
    }
}
