package io.github.santiagocst.afkbot;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

public final class Dropdown<T> extends AbstractButton {
    private final Font font;
    private final DropdownModel<T> model;

    public Dropdown(Font font, int x, int y, int width, int height, List<T> values, int selected,
                    Component message, Function<T, Component> label, Consumer<T> onSelect) {
        super(x, y, width, height, message);
        this.font = font;
        this.model = new DropdownModel<>(values, selected, label, onSelect);
    }

    public boolean isOpen() {
        return model.isOpen();
    }

    @Override
    public void setFocused(boolean focused) {
        super.setFocused(focused);
        if (!focused) {
            model.close();
        }
    }

    @Override
    public void onPress(InputWithModifiers input) {
        model.toggle();
    }

    @Override
    public boolean isMouseOver(double x, double y) {
        return super.isMouseOver(x, y) || model.inList(getX(), getY(), width, height, x, y);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (model.inList(getX(), getY(), width, height, event.x(), event.y())) {
            return model.click(getX(), getY(), width, height, event.x(), event.y(), event.button());
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return model.scrolled(getX(), getY(), width, height, x, y, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return model.key(event.key()) || super.keyPressed(event);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        extractDefaultLabel(graphics.textRendererForWidget(this, GuiGraphicsExtractor.HoveredTextEffects.NONE));
        DropdownModel.Canvas canvas = new DropdownModel.Canvas() {
            @Override
            public void fill(int left, int top, int right, int bottom, int color) {
                graphics.fill(left, top, right, bottom, color);
            }

            @Override
            public void text(Component text, int x, int y, int color) {
                graphics.text(font, text, x, y, color, false);
            }

            @Override
            public void nextLayer() {
                graphics.nextStratum();
            }

            @Override
            public int lineHeight() {
                return font.lineHeight;
            }
        };
        model.paintArrow(canvas, getX(), getY(), width, height);
        model.paintList(canvas, getX(), getY(), width, height, mouseX, mouseY);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
