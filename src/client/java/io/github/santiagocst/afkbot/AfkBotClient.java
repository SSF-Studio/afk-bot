package io.github.santiagocst.afkbot;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AfkBotClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("afkbot");

    @Override
    public void onInitializeClient() {
        ConfigStore store = new ConfigStore();
        store.load();
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("afkbot", "controls"));
        KeyMapping menuFirst = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.afkbot.menu_first", InputConstants.KEY_M, category));
        KeyMapping menuSecond = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.afkbot.menu_second", InputConstants.KEY_N, category));
        BotEngine engine = new BotEngine(store, menuFirst, menuSecond);
        ClientTickEvents.START_CLIENT_TICK.register(engine::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("afkbot", "status"),
                (graphics, deltaTracker) -> engine.extractHud(graphics));
        LOGGER.info("AFK Bot loaded for Minecraft 26.3");
    }
}
