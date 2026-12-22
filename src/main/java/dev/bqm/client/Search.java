package dev.bqm.client;

import static dev.bqm.client.Paint.*;
import static dev.bqm.client.QuestModel.*;

import java.util.Collections;
import java.util.List;

import net.minecraft.client.gui.GuiTextField;

final class Search {

    enum Filter {
        ALL,
        TRACKED
    }

    private final Filter filter;
    GuiTextField field;
    private String query = "";
    private QuestModel model;
    private List<Node> results = Collections.emptyList();
    private int first, count, selected;

    Search(Filter filter) {
        this.filter = filter;
    }

    void init(int width) {
        int w = Math.min(360, width - 24);
        field = new GuiTextField(MC.fontRenderer, (width - w) / 2 + 9, 32, w - 18, 18);
        field.setMaxStringLength(256);
        field.setText(query);
        field.setFocused(true);
        field.setCanLoseFocus(false);
        field.setEnableBackgroundDrawing(false);
    }

    void move(int delta) {
        selected = Math.max(0, Math.min(results.size() - 1, selected + delta));
        first = Math.max(0, Math.min(selected, Math.max(first, selected - count + 1)));
    }

    void choose(ModernScreen screen) {
        if (!results.isEmpty()) {
            screen.jump(results.get(selected));
        }
    }

    void draw(Widgets ui, ModernScreen screen) {
        ui.modal();
        Theme t = ui.theme;
        int x = field.xPosition, w = field.width;
        int h = ui.height - 24;
        count = Math.max(1, (h - 48) / 26);
        if (model != screen.book() || !field.getText()
            .equals(query)) {
            model = screen.book();
            query = field.getText();
            results = model.search(query);
            if (filter == Filter.TRACKED) {
                results.removeIf(n -> !Preferences.session.tracked.contains(n.id));
            }
            first = selected = 0;
        }
        ui.panel(x - 9, 12, w + 18, h);
        String heading = filter == Filter.ALL ? "search" : "tracked";
        text(tr(heading) + "   " + results.size(), x, 19, w - 20, t.accent);
        if (results.isEmpty()) {
            center(tr("noResults"), x, 64, w, t.muted);
        }
        ui.button(x + w - 16, 14, 16, "x", screen::back);
        chromeInset(field.xPosition, field.yPosition, field.width, 18, t);
        field.drawTextBox();
        for (int i = first; i < Math.min(results.size(), first + count); i++) {
            int y = 55 + (i - first) * 26;
            Node n = results.get(i);
            boolean hot = ui.hit(x, y, w, 25, () -> screen.jump(n));
            chromeRow(x, y, w, 25, t, hot || selected == i, t.accent);
            box(x, y, 2, 25, t.color(n.state));
            questIcon(n, x + 5, y + 4, 16, -1);
            text(n.name, x + 27, y + 3, w - 31, t.text);
            text(model.chapters.get(n.chapter).name, x + 27, y + 14, w - 31, t.muted);
        }
        ui.scroll(x + w + 3, 54, count * 26, first, results.size(), count);
    }
}
