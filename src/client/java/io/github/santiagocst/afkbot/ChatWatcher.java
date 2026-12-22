package io.github.santiagocst.afkbot;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

public final class ChatWatcher {
    private ChatWatcher() { }

    public static void register(BotEngine engine) {
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, received) -> {
            if (params.chatType().is(ChatType.MSG_COMMAND_OUTGOING)) {
                return;
            }
            engine.onChat(params.decorate(message), message, signed == null ? null : signed.sender(),
                    params.chatType().is(ChatType.MSG_COMMAND_INCOMING));
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && !isGameNoise(message)) {
                engine.onChat(message, message, null, false);
            }
        });
    }

    private static boolean isGameNoise(Component message) {
        if (!(message.getContents() instanceof TranslatableContents contents)) {
            return false;
        }
        String key = contents.getKey();
        return key.startsWith("death.") || key.startsWith("chat.type.advancement") || key.startsWith("multiplayer.")
                || key.startsWith("commands.") && !key.equals("commands.message.display.incoming");
    }
}
