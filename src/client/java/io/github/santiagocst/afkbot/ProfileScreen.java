package io.github.santiagocst.afkbot;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ProfileScreen extends Screen {
    private static final int MAX_PROFILES = 30;

    private final ConfigStore store;
    private final Screen parent;
    private boolean confirmingDelete;

    public ProfileScreen(ConfigStore store, Screen parent) {
        super(Component.literal("Perfiles"));
        this.store = store;
        this.parent = parent;
    }

    @Override
    protected void init() {
        BotConfig config = store.config();
        int panelWidth = Math.min(300, width - 16);
        int left = (width - panelWidth) / 2;

        EditBox name = new EditBox(font, left, 52, panelWidth, 20, Component.literal("Nombre del perfil"));
        name.setMaxLength(Profile.MAX_NAME_LENGTH);
        name.setValue(config.selected().name());
        name.setResponder(text -> {
            if (!text.isBlank()) {
                config.selected().rename(text.strip());
                store.save();
            }
        });
        addRenderableWidget(name);

        Button create = addRenderableWidget(Button.builder(Component.literal("Nuevo perfil vacío"),
                button -> add("Perfil " + (config.profiles.size() + 1), new ProfileSettings()))
                .bounds(left, 80, panelWidth, 20).build());
        Button duplicate = addRenderableWidget(Button.builder(Component.literal("Duplicar este perfil"),
                button -> add(copyName(config.selected().name()), config.selected().settings().copy()))
                .bounds(left, 104, panelWidth, 20).build());
        create.active = config.profiles.size() < MAX_PROFILES;
        duplicate.active = create.active;

        Button delete = addRenderableWidget(Button.builder(
                Component.literal(confirmingDelete ? "Pulsa otra vez para borrar" : "Borrar este perfil"), button -> {
                    if (confirmingDelete) {
                        config.profiles.remove(config.selectedProfile);
                        config.selectedProfile = Math.max(0, config.selectedProfile - 1);
                        store.save();
                    }
                    confirmingDelete = !confirmingDelete;
                    rebuildWidgets();
                }).bounds(left, 128, panelWidth, 20).build());
        delete.active = config.profiles.size() > 1;

        addRenderableWidget(Button.builder(Component.literal("Volver"), button -> onClose())
                .bounds(left, height - 24, panelWidth, 20).build());
    }

    private void add(String name, ProfileSettings settings) {
        BotConfig config = store.config();
        config.profiles.add(new Profile(name, settings));
        config.selectedProfile = config.profiles.size() - 1;
        confirmingDelete = false;
        store.save();
        rebuildWidgets();
    }

    private static String copyName(String name) {
        String copy = name + " (copia)";
        return copy.length() > Profile.MAX_NAME_LENGTH ? copy.substring(0, Profile.MAX_NAME_LENGTH) : copy;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 16, 0xFFFFFFFF);
        graphics.centeredText(font, Component.literal("Nombre"), width / 2, 38, 0xFFA0A0A0);
    }
}
