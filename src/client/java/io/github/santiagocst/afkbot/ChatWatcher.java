package io.github.santiagocst.afkbot;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

public final class ChatWatcher {
    private static final String INCOMING_WHISPER = "commands.message.display.incoming";

    private ChatWatcher() { }

    public static void register(BotEngine engine) {
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, received) -> {
            if (params.chatType().is(ChatType.MSG_COMMAND_OUTGOING)) {
                return;
            }
            engine.onChat(message, signed == null ? message : signed.decoratedContent(),
                    signed == null ? null : signed.sender(),
                    params.chatType().is(ChatType.MSG_COMMAND_INCOMING));
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            String key = translationKey(message);
            if (!overlay && !isGameNoise(key)) {
                engine.onChat(message, message, null, key.equals(INCOMING_WHISPER));
            }
        });
    }

    private static String translationKey(Component message) {
        return message.getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
    }

    private static boolean isGameNoise(String key) {
        return key.startsWith("death.") || key.startsWith("chat.type.advancement") || key.startsWith("multiplayer.")
                || key.equals("chat.type.admin") || key.startsWith("commands.") && !key.equals(INCOMING_WHISPER);
    }
}
