package dev.bqm.client;

import static dev.bqm.client.Paint.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.GuiTextField;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.client.config.GuiSlider;

final class Menu {

    private final String title;
    private final List<String> names = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final Map<String, GuiTextField> fields = new LinkedHashMap<>();
    private GuiSlider slider;
    private int first, visible;

    Menu(String title) {
        this.title = title;
    }

    void add(String label, Runnable action) {
        names.add(label);
        actions.add(action);
    }

    void percentage(String key, int initial, GuiSlider.ISlider listener) {
        slider = new GuiSlider(0, 0, 0, 150, 20, tr(key) + "  ", "%", 0, 100, initial, false, true, listener);
    }

    void field(String key, String initial) {
        GuiTextField field = new GuiTextField(MC.fontRenderer, 0, 0, 140, 16);
        field.setMaxStringLength(12000);
        field.setText(initial);
        field.setFocused(fields.isEmpty());
        field.setEnableBackgroundDrawing(false);
        fields.put(key, field);
    }

    String value(String key) {
        return fields.get(key)
            .getText();
    }

    int number(String key) {
        return Integer.parseInt(value(key).trim());
    }

    void scroll(int amount) {
        int rows = (names.size() + 1) / 2;
        first = Math.max(0, Math.min(rows - visible, first + amount));
    }

    void type(char ch, int key) {
        List<GuiTextField> inputs = new ArrayList<>(fields.values());
        if (key == Keyboard.KEY_RETURN && !inputs.isEmpty()) {
            actions.get(0)
                .run();
            return;
        }
        for (int i = 0; i < inputs.size(); i++) {
            GuiTextField field = inputs.get(i);
            if (field.isFocused()) {
                if (key == Keyboard.KEY_TAB) {
                    field.setFocused(false);
                    inputs.get((i + 1) % inputs.size())
                        .setFocused(true);
                } else {
                    field.textboxKeyTyped(ch, key);
                }
                return;
            }
        }
    }

    void click(int x, int y, int button) {
        if (button == 0 && slider != null && slider.mousePressed(MC, x, y)) {
            return;
        }
        fields.values()
            .forEach(f -> f.mouseClicked(x, y, button));
    }

    void release(int x, int y) {
        if (slider != null && slider.dragging) {
            slider.mouseReleased(x, y);
        }
    }

    void draw(Widgets ui, Runnable close) {
        ui.modal(slider == null || !slider.dragging);
        int rows = (names.size() + 1) / 2;
        int w = Math.min(ui.width - 16, 316);
        int header = 30 + fields.size() * 20 + (slider == null ? 0 : 23);
        visible = Math.max(1, Math.min(rows, (ui.height - header - 18) / 20));
        scroll(0);
        int h = header + visible * 20 + 6;
        int left = (ui.width - w) / 2, top = (ui.height - h) / 2;
        ui.panel(left, top, w, h);
        text(title, left + 9, top + 9, w - 40, ui.theme.accent);
        ui.button(left + w - 23, top + 5, 17, "x", close);
        int y = top + 27;
        if (slider != null) {
            slider.xPosition = left + 8;
            slider.yPosition = y;
            slider.width = w - 18;
            slider.drawButton(MC, ui.mx, ui.my);
            y += 23;
        }
        for (Map.Entry<String, GuiTextField> entry : fields.entrySet()) {
            text(tr(entry.getKey()), left + 9, y + 4, 86, ui.theme.text);
            GuiTextField field = entry.getValue();
            field.xPosition = left + 98;
            field.yPosition = y;
            field.width = w - 108;
            chromeInset(field.xPosition, field.yPosition, field.width, 16, ui.theme);
            field.drawTextBox();
            y += 20;
        }
        int half = (w - 16) / 2;
        for (int i = first * 2; i < Math.min(names.size(), (first + visible) * 2); i++) {
            ui.button(left + 8 + i % 2 * half, y + (i / 2 - first) * 20, half - 2, names.get(i), actions.get(i));
        }
        ui.scroll(left + w - 5, y, visible * 20, first, rows, visible);
    }
}
