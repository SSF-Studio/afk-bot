package io.github.santiagocst.afkbot;

import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AfkBotClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("afkbot");

    @Override
    public void onInitializeClient() {
        LOGGER.info("AFK Bot loaded for Minecraft 26.3");
    }
}
