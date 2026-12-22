package io.github.santiagocst.afkbot;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntFunction;
import java.util.function.Predicate;

public final class AfkScreen extends Screen {
    private final ConfigStore store;
    private final BotEngine engine;
    private final Screen parent;
    private boolean suspended;
    private Page page = Page.ACTIONS;
    private Dropdown<Profile> profileDropdown;
    private int left;
    private int row;

    public AfkScreen(ConfigStore store, BotEngine engine, Screen parent) {
        super(Component.literal("AFK Bot"));
        this.store = store;
        this.engine = engine;
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (parent != null && !suspended) {
            suspended = true;
            engine.suspendForMenu(minecraft);
        }
        left = (width - Math.min(464, width - 16)) / 2;
        int panelWidth = width - left * 2;
        BotConfig config = store.config();
        ProfileSettings settings = config.selectedSettings();

        profileDropdown = new Dropdown<>(font, left, 27, panelWidth - 84, 20, config.profiles, config.selectedProfile,
                Lang.tr("profile.selected", config.selected().displayName()), Profile::displayName, profile -> {
                    config.selectedProfile = config.profiles.indexOf(profile);
                    store.save();
                    rebuildWidgets();
                });

        StringWidget heading = new StringWidget(title, font);
        heading.setPosition((width - heading.getWidth()) / 2, 9);
        addRenderableWidget(heading);
        addRenderableWidget(Button.builder(Lang.tr("edit"),
                button -> Compat.setScreen(minecraft, new ProfileScreen(store, this)))
                .bounds(left + panelWidth - 80, 27, 80, 20).build());

        int tabWidth = panelWidth / Page.values().length;
        for (int index = 0; index < Page.values().length; index++) {
            Page tab = Page.values()[index];
            int x = left + index * tabWidth;
            int buttonWidth = index == Page.values().length - 1 ? panelWidth - index * tabWidth : tabWidth;
            Button button = addRenderableWidget(Button.builder(Lang.tr("tab." + tab.key), ignored -> {
                page = tab;
                rebuildWidgets();
            }).bounds(x, 52, buttonWidth, 20).build());
            button.active = tab != page;
        }

        row = 0;
        switch (page) {
            case ACTIONS -> {
                toggle("attack", settings.attackEnabled, value -> settings.attackEnabled = value);
                toggle("use", settings.useEnabled, value -> settings.useEnabled = value);
                toggle("hold_use", settings.holdUse, value -> settings.holdUse = value);
                seconds("action_interval", settings.actionIntervalTicks, value -> settings.actionIntervalTicks = value);
                toggle("auto_shutdown", settings.shutdownEnabled, value -> settings.shutdownEnabled = value);
                seconds("shutdown_after", settings.shutdownAfterTicks, value -> settings.shutdownAfterTicks = value);
            }
            case MOVEMENT -> {
                toggle("move", settings.movementEnabled, value -> settings.movementEnabled = value);
                addRenderableWidget(Compat.<MovementPattern>cycle(
                        MovementPattern::label, settings.movementPattern)
                        .withValues(MovementPattern.values())
                        .create(left, nextY(), panelWidth, 20, Lang.tr("option.pattern"), (button, pattern) -> {
                            settings.movementPattern = pattern;
                            store.save();
                        }));
                seconds("step", settings.stepTicks, value -> settings.stepTicks = value);
                seconds("square_every", settings.movementIntervalTicks, value -> settings.movementIntervalTicks = value);
                toggle("sneak_moving", settings.sneakWhileMoving, value -> settings.sneakWhileMoving = value);
                decimal("max_drift", config.maxDriftBlocks, 0.1, 16.0,
                        value -> config.maxDriftBlocks = value);
            }
            case EXTRA -> {
                toggle("jump", settings.jumpEnabled, value -> settings.jumpEnabled = value);
                seconds("jump_every", settings.jumpIntervalTicks, value -> settings.jumpIntervalTicks = value);
                toggle("show_hud", config.showHud, value -> config.showHud = value);
            }
            case AFK -> {
                toggle("anti_afk", config.antiAfkEnabled, value -> config.antiAfkEnabled = value);
                toggle("camera", config.antiAfkCamera, value -> config.antiAfkCamera = value);
                toggle("character", config.antiAfkMovement, value -> config.antiAfkMovement = value);
                toggle("jump", config.antiAfkJump, value -> config.antiAfkJump = value);
                toggle("sneak", config.antiAfkSneak, value -> config.antiAfkSneak = value);
                decimal("anti_min", config.antiAfkMinTicks / 20.0,
                        () -> 1.0, () -> config.antiAfkMaxTicks / 20.0,
                        value -> config.antiAfkMinTicks = (int) Math.round(value * 20.0));
                decimal("anti_max", config.antiAfkMaxTicks / 20.0,
                        () -> config.antiAfkMinTicks / 20.0, () -> 86400.0,
                        value -> config.antiAfkMaxTicks = (int) Math.round(value * 20.0));
            }
            case ITEMS -> {
                toggle("auto_eat", config.autoEatEnabled, value -> config.autoEatEnabled = value);
                choice("food_slot", config.foodSlot, slot -> Component.literal(String.valueOf(slot)),
                        value -> config.foodSlot = value, 1, 2, 3, 4, 5, 6, 7, 8, 9);
                choice("eat_at", config.eatAtHunger, points -> Lang.tr("eat_value", points / 2),
                        value -> config.eatAtHunger = value, 6, 8, 10, 12, 14, 16, 18);
                toggle("mend", config.autoMendEnabled, value -> config.autoMendEnabled = value);
                toggle("inventory_alert", config.inventoryAlert, value -> config.inventoryAlert = value);
                number("inventory_free", config.inventoryFreeSlots, 0, 35,
                        value -> config.inventoryFreeSlots = value);
                toggle("inventory_stop", config.inventoryStop, value -> config.inventoryStop = value);
            }
            case REJOIN -> {
                toggle("rejoin", config.rejoinEnabled, value -> config.rejoinEnabled = value);
                line("rejoin_ip", config.rejoinAddress, 128, value -> true,
                        value -> config.rejoinAddress = value);
                number("rejoin_delay", config.rejoinDelaySeconds, 5, 3600,
                        value -> config.rejoinDelaySeconds = value);
                number("rejoin_attempts", config.rejoinAttempts, 0, 100000,
                        value -> config.rejoinAttempts = value);
                toggle("rejoin_same_spot", config.rejoinSameSpot, value -> config.rejoinSameSpot = value);
            }
            case ALERTS -> {
                toggles("alert_sound", config.alertSound, value -> config.alertSound = value,
                        "alert_mention", config.alertMention, value -> config.alertMention = value);
                line("mention_words", config.mentionWords, 120, value -> true,
                        value -> config.mentionWords = value);
                toggles("alert_webhook", config.alertWebhookEnabled, value -> config.alertWebhookEnabled = value,
                        "alert_summary", config.alertSummary, value -> config.alertSummary = value);
                webhookRow(config);
                toggles("nearby", config.stopOnNearbyPlayer, value -> config.stopOnNearbyPlayer = value,
                        "nearby_disconnect", config.nearbyDisconnect, value -> config.nearbyDisconnect = value);
                decimal("nearby_radius", config.nearbyPlayerRadius, 2.0, 128.0,
                        value -> config.nearbyPlayerRadius = value);
                line("nearby_ignored", config.nearbyIgnored, 120, value -> true,
                        value -> config.nearbyIgnored = value);
            }
            case SAFETY -> {
                toggle("low_health", config.stopOnLowHealth, value -> config.stopOnLowHealth = value);
                decimal("min_health", config.healthThreshold, 0.5, 20.0,
                        value -> config.healthThreshold = value);
                toggle("low_durability", config.stopOnLowDurability, value -> config.stopOnLowDurability = value);
                toggle("stop_disconnect", config.stopOnDisconnect, value -> config.stopOnDisconnect = value);
                toggle("dimension", config.stopOnDimensionChange, value -> config.stopOnDimensionChange = value);
                toggle("drift", config.stopOnDrift, value -> config.stopOnDrift = value);
                toggle("respawn", config.respawnAndBack, value -> config.respawnAndBack = value);
            }
        }

        int footerY = height - 24;
        addRenderableWidget(Button.builder(Lang.tr("start"), button -> {
            engine.start(minecraft);
            if (engine.state() == BotEngine.State.RUNNING) {
                Compat.setScreen(minecraft, null);
            }
        }).bounds(left, footerY, (panelWidth - 4) / 2, 20).build());
        addRenderableWidget(Button.builder(Lang.tr("stop"), button -> engine.stopManually(minecraft))
                .bounds(left + (panelWidth - 4) / 2 + 4, footerY, (panelWidth - 4) / 2, 20).build());
        addRenderableWidget(profileDropdown);
    }

    @Override
    public Optional<GuiEventListener> getChildAt(double mouseX, double mouseY) {
        if (profileDropdown.isOpen() && profileDropdown.isMouseOver(mouseX, mouseY)) {
            return Optional.of(profileDropdown);
        }
        return super.getChildAt(mouseX, mouseY);
    }

    private void label(String key, int y) {
        StringWidget text = new StringWidget(Lang.tr("option." + key), font);
        text.setPosition(left + 4, y + 6);
        addRenderableWidget(text);
    }

    private int nextY() {
        return page == Page.ACTIONS || page == Page.MOVEMENT || page == Page.EXTRA ? 79 + row++ * 21 : 75 + row++ * 20;
    }

    private void toggle(String label, boolean initial, Consumer<Boolean> update) {
        toggleAt(left, nextY(), width - left * 2, label, initial, update);
    }

    private void toggles(String firstLabel, boolean firstInitial, Consumer<Boolean> firstUpdate,
                         String secondLabel, boolean secondInitial, Consumer<Boolean> secondUpdate) {
        int y = nextY();
        int panelWidth = width - left * 2;
        int half = (panelWidth - 4) / 2;
        toggleAt(left, y, half, firstLabel, firstInitial, firstUpdate);
        toggleAt(left + half + 4, y, panelWidth - half - 4, secondLabel, secondInitial, secondUpdate);
    }

    private void toggleAt(int x, int y, int buttonWidth, String label, boolean initial, Consumer<Boolean> update) {
        addRenderableWidget(CycleButton.onOffBuilder(initial)
                .create(x, y, buttonWidth, 20, Lang.tr("option." + label), (button, value) -> {
                    update.accept(value);
                    store.save();
                }));
    }

    private void webhookRow(BotConfig config) {
        int y = nextY();
        label("alert_webhook_url", y);
        int panelWidth = width - left * 2;
        int testWidth = 48;
        int fieldLeft = left + panelWidth / 3;
        EditBox field = new EditBox(font, fieldLeft, y, left + panelWidth - testWidth - 4 - fieldLeft, 20,
                Lang.tr("option.alert_webhook_url"));
        field.setMaxLength(200);
        field.setValue(config.alertWebhookUrl);
        field.setResponder(text -> {
            boolean accepted = Alerts.validWebhook(text.strip());
            field.setTextColor(accepted ? 0xFFE0E0E0 : 0xFFFF7777);
            if (accepted) {
                config.alertWebhookUrl = text.strip();
                store.save();
            }
        });
        addRenderableWidget(field);
        addRenderableWidget(Button.builder(Lang.tr("alert.test"),
                button -> engine.alerts().test(minecraft, config))
                .bounds(left + panelWidth - testWidth, y, testWidth, 20).build());
    }

    private void choice(String label, int initial, IntFunction<Component> text, Consumer<Integer> update,
                        Integer... values) {
        int panelWidth = width - left * 2;
        addRenderableWidget(Compat.<Integer>cycle(value -> text.apply(value), initial)
                .withValues(values)
                .create(left, nextY(), panelWidth, 20, Lang.tr("option." + label), (button, value) -> {
                    update.accept(value);
                    store.save();
                }));
    }

    private void number(String label, int initial, int min, int max, Consumer<Integer> update) {
        line(label, String.valueOf(initial), 6, value -> {
            try {
                int parsed = Integer.parseInt(value.strip());
                return parsed >= min && parsed <= max;
            } catch (NumberFormatException exception) {
                return false;
            }
        }, value -> update.accept(Integer.parseInt(value.strip())));
    }

    private void line(String label, String initial, int maxLength, Predicate<String> valid, Consumer<String> update) {
        int y = nextY();
        label(label, y);
        int panelWidth = width - left * 2;
        int fieldWidth = maxLength > 12 ? panelWidth / 2 : 86;
        EditBox field = new EditBox(font, left + panelWidth - fieldWidth, y, fieldWidth, 20, Lang.tr("option." + label));
        field.setMaxLength(maxLength);
        field.setValue(initial);
        field.setResponder(text -> {
            boolean accepted = valid.test(text);
            field.setTextColor(accepted ? 0xFFE0E0E0 : 0xFFFF7777);
            if (accepted) {
                update.accept(text);
                store.save();
            }
        });
        addRenderableWidget(field);
    }

    private void seconds(String label, int ticks, Consumer<Integer> update) {
        decimal(label, ticks / 20.0, 0.05, 86400.0, value -> update.accept((int) Math.round(value * 20.0)));
    }

    private void decimal(String label, double initial, double min, double max, Consumer<Double> update) {
        decimal(label, initial, () -> min, () -> max, update);
    }

    private void decimal(String label, double initial, DoubleSupplier min, DoubleSupplier max, Consumer<Double> update) {
        int y = nextY();
        label(label, y);
        int panelWidth = width - left * 2;
        EditBox field = new EditBox(font, left + panelWidth - 86, y, 86, 20, Lang.tr("option." + label));
        field.setMaxLength(12);
        field.setValue(String.format(Locale.ROOT, "%.2f", initial));
        field.setResponder(text -> {
            try {
                double value = Double.parseDouble(text.replace(',', '.'));
                boolean valid = Double.isFinite(value) && value >= min.getAsDouble() && value <= max.getAsDouble();
                field.setTextColor(valid ? 0xFFE0E0E0 : 0xFFFF7777);
                if (valid) {
                    update.accept(value);
                    store.save();
                }
            } catch (NumberFormatException exception) {
                field.setTextColor(0xFFFF7777);
            }
        });
        addRenderableWidget(field);
    }

    @Override
    public void onClose() {
        Compat.setScreen(minecraft, parent);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !profileDropdown.isOpen();
    }

    private enum Page {
        ACTIONS("actions"), MOVEMENT("movement"), EXTRA("extra"), ITEMS("items"), AFK("antiafk"), REJOIN("rejoin"), ALERTS("alerts"), SAFETY("safety");

        private final String key;

        Page(String key) {
            this.key = key;
        }
    }
}
