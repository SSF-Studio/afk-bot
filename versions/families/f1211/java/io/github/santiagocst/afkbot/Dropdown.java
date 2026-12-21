package io.github.santiagocst.afkbot;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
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
    public void onPress() {
        model.toggle();
    }

    @Override
    public boolean isMouseOver(double x, double y) {
        return super.isMouseOver(x, y) || model.inList(getX(), getY(), width, height, x, y);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (model.inList(getX(), getY(), width, height, mouseX, mouseY)) {
            return model.click(getX(), getY(), width, height, mouseX, mouseY, button);
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return model.scrolled(getX(), getY(), width, height, x, y, vertical);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        return model.key(key) || super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        DropdownModel.Canvas canvas = new DropdownModel.Canvas() {
            @Override
            public void fill(int left, int top, int right, int bottom, int color) {
                graphics.fill(left, top, right, bottom, color);
            }

            @Override
            public void text(Component text, int x, int y, int color) {
                graphics.drawString(font, text, x, y, color, false);
            }

            @Override
            public void nextLayer() {
            }

            @Override
            public int lineHeight() {
                return font.lineHeight;
            }
        };
        model.paintArrow(canvas, getX(), getY(), width, height);
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 400.0F);
        model.paintList(canvas, getX(), getY(), width, height, mouseX, mouseY);
        graphics.pose().popPose();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
