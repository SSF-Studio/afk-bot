package io.github.santiagocst.afkbot;

import net.minecraft.network.chat.Component;

public record HudView(Component line, Component detail, Component recovery, boolean running) { }
