package io.github.santiagocst.afkbot;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntFunction;
import java.util.function.Predicate;

public final class AfkScreen extends Screen {
    private final ConfigStore store;
    private final BotEngine engine;
    private Page page = Page.ACTIONS;
    private final List<NumericLabel> numericLabels = new ArrayList<>();
    private int left;
    private int row;

    public AfkScreen(ConfigStore store, BotEngine engine) {
        super(Component.literal("AFK Bot"));
        this.store = store;
        this.engine = engine;
    }

    @Override
    protected void init() {
        numericLabels.clear();
        left = (width - Math.min(420, width - 16)) / 2;
        int panelWidth = width - left * 2;
        BotConfig config = store.config();
        ProfileSettings settings = config.selectedSettings();

        addRenderableWidget(CycleButton.<Profile>builder(profile -> Component.literal(profile.name()), config.selected())
                .withValues(config.profiles)
                .create(left, 27, panelWidth - 84, 20, Component.literal("Perfil"), (button, profile) -> {
                    config.selectedProfile = config.profiles.indexOf(profile);
                    store.save();
                    rebuildWidgets();
                }));
        addRenderableWidget(Button.builder(Component.literal("Editar"),
                button -> minecraft.gui.setScreen(new ProfileScreen(store, this)))
                .bounds(left + panelWidth - 80, 27, 80, 20).build());

        int tabWidth = panelWidth / Page.values().length;
        for (int index = 0; index < Page.values().length; index++) {
            Page tab = Page.values()[index];
            int x = left + index * tabWidth;
            int buttonWidth = index == Page.values().length - 1 ? panelWidth - index * tabWidth : tabWidth;
            Button button = addRenderableWidget(Button.builder(Component.literal(tab.label), ignored -> {
                page = tab;
                rebuildWidgets();
            }).bounds(x, 52, buttonWidth, 20).build());
            button.active = tab != page;
        }

        row = 0;
        switch (page) {
            case ACTIONS -> {
                toggle("Atacar", settings.attackEnabled, value -> settings.attackEnabled = value);
                toggle("Usar", settings.useEnabled, value -> settings.useEnabled = value);
                toggle("Mantener uso", settings.holdUse, value -> settings.holdUse = value);
                seconds("Intervalo de acción (s)", settings.actionIntervalTicks, value -> settings.actionIntervalTicks = value);
                toggle("Apagado automático", settings.shutdownEnabled, value -> settings.shutdownEnabled = value);
                seconds("Apagar tras (s)", settings.shutdownAfterTicks, value -> settings.shutdownAfterTicks = value);
            }
            case MOVEMENT -> {
                toggle("Mover", settings.movementEnabled, value -> settings.movementEnabled = value);
                addRenderableWidget(CycleButton.<MovementPattern>builder(
                        pattern -> Component.literal(pattern.label()), settings.movementPattern)
                        .withValues(MovementPattern.values())
                        .create(left, nextY(), panelWidth, 20, Component.literal("Patrón"), (button, pattern) -> {
                            settings.movementPattern = pattern;
                            store.save();
                        }));
                seconds("Duración del paso (s)", settings.stepTicks, value -> settings.stepTicks = value);
                seconds("Cuadrado cada (s)", settings.movementIntervalTicks, value -> settings.movementIntervalTicks = value);
                toggle("Agacharse al mover", settings.sneakWhileMoving, value -> settings.sneakWhileMoving = value);
                decimal("Desvío máximo (bloques)", config.maxDriftBlocks, 0.1, 16.0,
                        value -> config.maxDriftBlocks = value);
            }
            case EXTRA -> {
                toggle("Saltar", settings.jumpEnabled, value -> settings.jumpEnabled = value);
                seconds("Saltar cada (s)", settings.jumpIntervalTicks, value -> settings.jumpIntervalTicks = value);
                toggle("Mostrar recuadro", config.showHud, value -> config.showHud = value);
            }
            case AFK -> {
                toggle("Maniobras anti-AFK", config.antiAfkEnabled, value -> config.antiAfkEnabled = value);
                toggle("Mover la cámara", config.antiAfkCamera, value -> config.antiAfkCamera = value);
                toggle("Mover el personaje", config.antiAfkMovement, value -> config.antiAfkMovement = value);
                toggle("Saltar", config.antiAfkJump, value -> config.antiAfkJump = value);
                toggle("Agacharse", config.antiAfkSneak, value -> config.antiAfkSneak = value);
                decimal("Maniobras mínimo (s)", config.antiAfkMinTicks / 20.0,
                        () -> 1.0, () -> config.antiAfkMaxTicks / 20.0,
                        value -> config.antiAfkMinTicks = (int) Math.round(value * 20.0));
                decimal("Maniobras máximo (s)", config.antiAfkMaxTicks / 20.0,
                        () -> config.antiAfkMinTicks / 20.0, () -> 86400.0,
                        value -> config.antiAfkMaxTicks = (int) Math.round(value * 20.0));
            }
            case ITEMS -> {
                toggle("Comer automáticamente", config.autoEatEnabled, value -> config.autoEatEnabled = value);
                choice("Ranura de la comida", config.foodSlot, slot -> String.valueOf(slot),
                        value -> config.foodSlot = value, 1, 2, 3, 4, 5, 6, 7, 8, 9);
                choice("Comer al bajar a", config.eatAtHunger, points -> points / 2 + " muslos",
                        value -> config.eatAtHunger = value, 6, 8, 10, 12, 14, 16, 18);
                toggle("Reparar con Mending", config.autoMendEnabled, value -> config.autoMendEnabled = value);
            }
            case REJOIN -> {
                toggle("Reingresar automáticamente", config.rejoinEnabled, value -> config.rejoinEnabled = value);
                line("IP del servidor", config.rejoinAddress, 128, value -> true,
                        value -> config.rejoinAddress = value);
                line("Reinicio del servidor (HH:MM)", config.rejoinRestartTime, 5,
                        value -> value.isBlank() || Reconnector.parseRestartTime(value).isPresent(),
                        value -> config.rejoinRestartTime = value);
                number("Entrar tras el reinicio (min)", config.rejoinRestartWaitMinutes, 0, 720,
                        value -> config.rejoinRestartWaitMinutes = value);
                number("Espera tras expulsión (s)", config.rejoinDelaySeconds, 5, 3600,
                        value -> config.rejoinDelaySeconds = value);
                number("Intentos (0 = sin límite)", config.rejoinAttempts, 0, 100000,
                        value -> config.rejoinAttempts = value);
                toggle("Activar solo en el mismo sitio", config.rejoinSameSpot, value -> config.rejoinSameSpot = value);
            }
            case SAFETY -> {
                toggle("Vida baja", config.stopOnLowHealth, value -> config.stopOnLowHealth = value);
                decimal("Vida mínima (puntos)", config.healthThreshold, 0.5, 20.0,
                        value -> config.healthThreshold = value);
                toggle("Durabilidad baja", config.stopOnLowDurability, value -> config.stopOnLowDurability = value);
                toggle("Detener al desconectar", config.stopOnDisconnect, value -> config.stopOnDisconnect = value);
                toggle("Cambio de dimensión", config.stopOnDimensionChange, value -> config.stopOnDimensionChange = value);
                toggle("Desvío de posición", config.stopOnDrift, value -> config.stopOnDrift = value);
                toggle("Reaparecer y volver", config.respawnAndBack, value -> config.respawnAndBack = value);
            }
        }

        int footerY = height - 24;
        addRenderableWidget(Button.builder(Component.literal("Iniciar"), button -> {
            engine.start(minecraft);
            if (engine.state() == BotEngine.State.RUNNING) {
                minecraft.gui.setScreen(null);
            }
        }).bounds(left, footerY, (panelWidth - 4) / 2, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Detener"), button -> engine.stopManually(minecraft))
                .bounds(left + (panelWidth - 4) / 2 + 4, footerY, (panelWidth - 4) / 2, 20).build());
    }

    private int nextY() {
        return page == Page.SAFETY || page == Page.AFK || page == Page.REJOIN ? 75 + row++ * 20 : 79 + row++ * 21;
    }

    private void toggle(String label, boolean initial, Consumer<Boolean> update) {
        int panelWidth = width - left * 2;
        addRenderableWidget(CycleButton.onOffBuilder(initial)
                .create(left, nextY(), panelWidth, 20, Component.literal(label), (button, value) -> {
                    update.accept(value);
                    store.save();
                }));
    }

    private void choice(String label, int initial, IntFunction<String> text, Consumer<Integer> update,
                        Integer... values) {
        int panelWidth = width - left * 2;
        addRenderableWidget(CycleButton.<Integer>builder(value -> Component.literal(text.apply(value)), initial)
                .withValues(values)
                .create(left, nextY(), panelWidth, 20, Component.literal(label), (button, value) -> {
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
        numericLabels.add(new NumericLabel(label, y + 6));
        int panelWidth = width - left * 2;
        int fieldWidth = maxLength > 12 ? panelWidth / 2 : 86;
        EditBox field = new EditBox(font, left + panelWidth - fieldWidth, y, fieldWidth, 20, Component.literal(label));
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
        numericLabels.add(new NumericLabel(label, y + 6));
        int panelWidth = width - left * 2;
        EditBox field = new EditBox(font, left + panelWidth - 86, y, 86, 20, Component.literal(label));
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
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 9, 0xFFFFFFFF);
        for (NumericLabel label : numericLabels) {
            graphics.text(font, label.text(), left + 4, label.y(), 0xFFE0E0E0);
        }
    }

    private record NumericLabel(String text, int y) { }

    private enum Page {
        ACTIONS("Acciones"), MOVEMENT("Mover"), EXTRA("Extra"), ITEMS("Objetos"), AFK("Anti-AFK"), REJOIN("Reingreso"), SAFETY("Seguridad");

        private final String label;

        Page(String label) {
            this.label = label;
        }
    }
}
