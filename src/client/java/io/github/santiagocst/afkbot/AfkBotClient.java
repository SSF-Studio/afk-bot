package io.github.santiagocst.afkbot;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AfkBotClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("afkbot");

    @Override
    public void onInitializeClient() {
        ConfigStore store = new ConfigStore();
        store.load();
        KeyMapping menuFirst = Compat.registerKey("key.afkbot.menu_first", InputConstants.KEY_M);
        KeyMapping menuSecond = Compat.registerKey("key.afkbot.menu_second", InputConstants.KEY_N);
        BotEngine engine = new BotEngine(store, menuFirst, menuSecond);
        ClientTickEvents.START_CLIENT_TICK.register(engine::tick);
        Compat.registerHud(engine::hudView);
        LOGGER.info("AFK Bot loaded");
    }
}
