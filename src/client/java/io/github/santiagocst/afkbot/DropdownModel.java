package io.github.santiagocst.afkbot;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

public final class DropdownModel<T> {
    public interface Canvas {
        void fill(int left, int top, int right, int bottom, int color);

        void text(Component text, int x, int y, int color);

        void nextLayer();

        int lineHeight();
    }

    private static final int ROW_HEIGHT = 16;
    private static final int MAX_ROWS = 7;
    private static final int COLOR_BORDER = 0xFF000000;
    private static final int COLOR_BACKGROUND = 0xFF1E1E1E;
    private static final int COLOR_HIGHLIGHT = 0xFF4A4A4A;
    private static final int COLOR_TEXT = 0xFFE0E0E0;
    private static final int COLOR_SELECTED = 0xFFFFFFA0;
    private static final int COLOR_SCROLLBAR = 0xFF8A8A8A;

    private final List<T> values;
    private final int selected;
    private final Function<T, Component> label;
    private final Consumer<T> onSelect;
    private boolean open;
    private int scroll;
    private int highlighted;

    public DropdownModel(List<T> values, int selected, Function<T, Component> label, Consumer<T> onSelect) {
        this.values = values;
        this.selected = selected;
        this.label = label;
        this.onSelect = onSelect;
    }

    public boolean isOpen() {
        return open;
    }

    public void close() {
        open = false;
    }

    public void toggle() {
        open = !open;
        if (open) {
            scroll = 0;
            reveal(selected);
        }
    }

    private int visibleRows() {
        return Math.min(values.size(), MAX_ROWS);
    }

    private int listHeight() {
        return visibleRows() * ROW_HEIGHT + 2;
    }

    public boolean inList(int x, int y, int width, int height, double mouseX, double mouseY) {
        int top = y + height;
        return open && mouseX >= x && mouseX < x + width && mouseY >= top && mouseY < top + listHeight();
    }

    private int rowAt(int y, int height, double mouseY) {
        int row = scroll + (int) ((mouseY - y - height - 1) / ROW_HEIGHT);
        return Math.clamp(row, 0, values.size() - 1);
    }

    private void reveal(int index) {
        highlighted = Math.clamp(index, 0, values.size() - 1);
        if (highlighted < scroll) {
            scroll = highlighted;
        } else if (highlighted >= scroll + visibleRows()) {
            scroll = highlighted - visibleRows() + 1;
        }
    }

    private void choose(int index) {
        open = false;
        onSelect.accept(values.get(index));
    }

    public boolean click(int x, int y, int width, int height, double mouseX, double mouseY, int button) {
        if (!inList(x, y, width, height, mouseX, mouseY)) {
            return false;
        }
        if (button == 0) {
            choose(rowAt(y, height, mouseY));
        }
        return true;
    }

    public boolean scrolled(int x, int y, int width, int height, double mouseX, double mouseY, double amount) {
        if (!inList(x, y, width, height, mouseX, mouseY)) {
            return false;
        }
        int maxScroll = Math.max(0, values.size() - visibleRows());
        scroll = Math.clamp(scroll - (int) Math.signum(amount), 0, maxScroll);
        return true;
    }

    public boolean key(int key) {
        if (!open) {
            return false;
        }
        switch (key) {
            case InputConstants.KEY_ESCAPE -> open = false;
            case InputConstants.KEY_UP -> reveal(highlighted - 1);
            case InputConstants.KEY_DOWN -> reveal(highlighted + 1);
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> choose(highlighted);
            default -> {
                return false;
            }
        }
        return true;
    }

    public void paintArrow(Canvas canvas, int x, int y, int width, int height) {
        int arrowX = x + width - 14;
        int arrowY = y + height / 2 - 2;
        for (int line = 0; line < 4; line++) {
            int inset = open ? 3 - line : line;
            canvas.fill(arrowX + inset, arrowY + line, arrowX + 9 - inset, arrowY + line + 1, COLOR_TEXT);
        }
    }

    public void paintList(Canvas canvas, int x, int y, int width, int height, int mouseX, int mouseY) {
        if (!open) {
            return;
        }
        canvas.nextLayer();
        int top = y + height;
        canvas.fill(x, top, x + width, top + listHeight(), COLOR_BORDER);
        canvas.fill(x + 1, top + 1, x + width - 1, top + listHeight() - 1, COLOR_BACKGROUND);
        boolean hovering = inList(x, y, width, height, mouseX, mouseY);
        int hoveredRow = hovering ? rowAt(y, height, mouseY) : -1;
        for (int row = 0; row < visibleRows(); row++) {
            int index = scroll + row;
            int rowTop = top + 1 + row * ROW_HEIGHT;
            if (index == hoveredRow || !hovering && index == highlighted) {
                canvas.fill(x + 1, rowTop, x + width - 1, rowTop + ROW_HEIGHT, COLOR_HIGHLIGHT);
            }
            canvas.text(label.apply(values.get(index)), x + 6, rowTop + (ROW_HEIGHT - canvas.lineHeight()) / 2 + 1,
                    index == selected ? COLOR_SELECTED : COLOR_TEXT);
        }
        if (values.size() > visibleRows()) {
            int track = listHeight() - 2;
            int bar = Math.max(8, track * visibleRows() / values.size());
            int barTop = top + 1 + (track - bar) * scroll / (values.size() - visibleRows());
            canvas.fill(x + width - 4, barTop, x + width - 2, barTop + bar, COLOR_SCROLLBAR);
        }
    }
}
