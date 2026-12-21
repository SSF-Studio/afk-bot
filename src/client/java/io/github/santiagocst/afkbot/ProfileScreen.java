package io.github.santiagocst.afkbot;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ProfileScreen extends Screen {
    private static final int MAX_PROFILES = 30;

    private final ConfigStore store;
    private final Screen parent;
    private boolean confirmingDelete;
    private Component feedback = Component.empty();

    public ProfileScreen(ConfigStore store, Screen parent) {
        super(Lang.tr("profiles.title"));
        this.store = store;
        this.parent = parent;
    }

    @Override
    protected void init() {
        BotConfig config = store.config();
        int panelWidth = Math.min(300, width - 16);
        int left = (width - panelWidth) / 2;

        EditBox name = new EditBox(font, left, 52, panelWidth, 20, Lang.tr("profiles.name_field"));
        name.setMaxLength(Profile.MAX_NAME_LENGTH);
        name.setValue(config.selected().name());
        name.setResponder(text -> {
            if (!text.isBlank()) {
                config.selected().rename(text.strip());
                store.save();
            }
        });
        addRenderableWidget(name);

        Button create = addRenderableWidget(Button.builder(Lang.tr("profiles.new"),
                button -> add(Lang.tr("profiles.default_name", config.profiles.size() + 1).getString(), new ProfileSettings()))
                .bounds(left, 80, panelWidth, 20).build());
        Button duplicate = addRenderableWidget(Button.builder(Lang.tr("profiles.duplicate"),
                button -> add(copyName(config.selected().name()), config.selected().settings().copy()))
                .bounds(left, 104, panelWidth, 20).build());
        create.active = config.profiles.size() < MAX_PROFILES;
        duplicate.active = create.active;

        Button delete = addRenderableWidget(Button.builder(
                Lang.tr(confirmingDelete ? "profiles.delete_confirm" : "profiles.delete"), button -> {
                    if (confirmingDelete) {
                        config.profiles.remove(config.selectedProfile);
                        config.selectedProfile = Math.max(0, config.selectedProfile - 1);
                        store.save();
                    }
                    confirmingDelete = !confirmingDelete;
                    rebuildWidgets();
                }).bounds(left, 128, panelWidth, 20).build());
        delete.active = config.profiles.size() > 1;

        addRenderableWidget(Button.builder(Lang.tr("profiles.export"), button -> {
            minecraft.keyboardHandler.setClipboard(ProfileCodec.encode(config.selected()));
            say(Lang.tr("profiles.exported").withStyle(ChatFormatting.GREEN));
        }).bounds(left, 152, panelWidth, 20).build());
        Button importButton = addRenderableWidget(Button.builder(Lang.tr("profiles.import"), button -> {
            Profile imported = ProfileCodec.decode(minecraft.keyboardHandler.getClipboard());
            if (imported == null) {
                say(Lang.tr("profiles.import_invalid").withStyle(ChatFormatting.RED));
            } else {
                add(imported.name(), imported.settings());
                say(Lang.tr("profiles.imported", imported.name()).withStyle(ChatFormatting.GREEN));
            }
        }).bounds(left, 176, panelWidth, 20).build());
        importButton.active = create.active;
        if (!feedback.getString().isEmpty()) {
            StringWidget message = new StringWidget(feedback, font);
            message.setPosition((width - message.getWidth()) / 2, 202);
            addRenderableWidget(message);
        }

        StringWidget heading = new StringWidget(title, font);
        heading.setPosition((width - heading.getWidth()) / 2, 16);
        addRenderableWidget(heading);
        StringWidget nameLabel = new StringWidget(Lang.tr("profiles.name"), font);
        nameLabel.setPosition((width - nameLabel.getWidth()) / 2, 38);
        addRenderableWidget(nameLabel);

        addRenderableWidget(Button.builder(Lang.tr("profiles.back"), button -> onClose())
                .bounds(left, height - 24, panelWidth, 20).build());
    }

    private void say(Component message) {
        feedback = message;
        rebuildWidgets();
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
        String copy = name + " " + Lang.tr("profiles.copy_suffix").getString();
        return copy.length() > Profile.MAX_NAME_LENGTH ? copy.substring(0, Profile.MAX_NAME_LENGTH) : copy;
    }

    @Override
    public void onClose() {
        Compat.setScreen(minecraft, parent);
    }
}
