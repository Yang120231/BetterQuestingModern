package dev.bqm.client;

import static dev.bqm.client.Paint.*;
import static dev.bqm.client.QuestModel.*;

import java.util.ArrayList;
import java.util.List;

import betterquesting.api2.utils.TextFormattingUtils;

final class Claims {

    private static final int ROW = 26;
    private final List<Node> ordinary = new ArrayList<>();
    private final List<Node> choices = new ArrayList<>();
    private final List<Node> local = new ArrayList<>();
    private QuestModel model;
    private Chapter chapter;
    private boolean showChoices;
    private int first, visible;

    private void refresh(ModernScreen screen) {
        if (model == screen.book() && chapter == screen.chapter) {
            return;
        }
        boolean opening = model == null;
        model = screen.book();
        chapter = screen.chapter;
        ordinary.clear();
        choices.clear();
        local.clear();
        for (Node node : model.nodes.values()) {
            if (node.state != State.PENDING) {
                continue;
            }
            if (!node.choices.isEmpty()) {
                choices.add(node);
            } else {
                ordinary.add(node);
                if (chapter != null && chapter.nodes.containsKey(node.id)) {
                    local.add(node);
                }
            }
        }
        if (opening) {
            showChoices = ordinary.isEmpty() && !choices.isEmpty();
        }
    }

    private List<Node> entries() {
        return showChoices ? choices : ordinary;
    }

    void scroll(int delta) {
        first = Math.max(0, Math.min(entries().size() - visible, first + delta));
    }

    void draw(Widgets ui, ModernScreen screen) {
        refresh(screen);
        ui.modal();
        int width = Math.min(374, ui.width - 20);
        int header = 46;
        int footer = 30;
        int capacity = Math.max(1, (ui.height - 24 - header - footer) / ROW);
        visible = Math.min(capacity, Math.max(2, Math.max(ordinary.size(), choices.size())));
        scroll(0);
        int height = header + visible * ROW + footer;
        int left = (ui.width - width) / 2;
        int top = (ui.height - height) / 2;
        int x = left + 7;
        int w = width - 14;
        int half = (w - 2) / 2;
        ui.panel(left, top, width, height);
        text(tr("claims") + "  " + model.pending, x + 2, top + 7, w - 22, ui.theme.accent);
        ui.icon(x + w - 13, top + 3, 16, 16, CROSS, 9, tr("close"), false, screen::back);
        tab(ui, x, top + 21, half, false);
        tab(ui, x + half + 2, top + 21, half, true);

        List<Node> rows = entries();
        int y = top + header;
        int rowWidth = rows.size() > visible ? w - 10 : w;
        if (rows.isEmpty()) {
            center(tr("nothing"), x, y + (visible * ROW - 8) / 2, w, ui.theme.muted);
        }
        for (int i = first; i < Math.min(rows.size(), first + visible); i++) {
            drawRow(ui, screen, rows.get(i), x, y + (i - first) * ROW, rowWidth);
        }
        ui.scroll(x + w - 7, y, visible * ROW - 1, first, rows.size(), visible);
        int bottom = top + height - footer;
        if (showChoices) {
            center(tr("choiceHelp"), x, bottom + 9, w, ui.theme.muted);
        } else {
            claimButton(ui, x, bottom + 4, half, "claimChapter", local);
            claimButton(ui, x + half + 2, bottom + 4, half, "claimAll", ordinary);
        }
    }

    private void tab(Widgets ui, int x, int y, int w, boolean choice) {
        boolean active = showChoices == choice;
        boolean hot = ui.hit(x, y, w, 19, () -> {
            if (showChoices != choice) {
                showChoices = choice;
                first = 0;
            }
        });
        int color = choice ? ui.theme.pending : ui.theme.accent;
        String label = tr(choice ? "choiceRewards" : "ordinaryRewards") + "  " + (choice ? choices : ordinary).size();
        chromeRow(x, y, w, 19, ui.theme, hot || active, color);
        if (active) {
            box(x, y + 17, w, 2, color);
        }
        center(label, x, y + 5, w, active ? color : ui.theme.text);
    }

    private void claimButton(Widgets ui, int x, int y, int w, String key, List<Node> nodes) {
        String label = tr(key) + "  " + nodes.size();
        if (nodes.isEmpty()) {
            chromeInset(x, y, w, 17, ui.theme);
            center(label, x, y + 4, w, ui.theme.muted);
        } else {
            ui.button(x, y, w, label, () -> Actions.collectOrdinary(nodes));
        }
    }

    private void drawRow(Widgets ui, ModernScreen screen, Node node, int x, int y, int w) {
        boolean hot = ui.hit(x, y, w, ROW - 1, () -> {
            screen.jump(node);
            screen.openTopic(node);
        });
        Theme theme = ui.theme;
        chromeRow(x, y, w, ROW - 1, theme, hot, theme.accent);
        questIcon(node, x + 5, y + 4, 16, -1, false);
        String name = TextFormattingUtils.stripFormatting(node.name);
        String chapterName = TextFormattingUtils.stripFormatting(
            model.chapters.get(node.chapter)
                .caption());
        int end = x + w - 6;
        if (showChoices) {
            String status = node.needsChoice() ? tr("choose") : tr("claim");
            int size = width(status);
            text(status, end - size, y + 8, size, node.needsChoice() ? theme.pending : theme.complete);
            end -= size + 6;
        }
        List<Row> items = showChoices ? node.choices.get(0).options : node.rewards;
        int count = Math.min(items.size(), 3);
        if (items.size() > count) {
            String more = "+" + (items.size() - count);
            end -= width(more);
            text(more, end, y + 8, width(more), theme.muted);
        }
        for (int i = count - 1; i >= 0; i--) {
            Row row = items.get(i);
            end -= 19;
            if (row.item != null) {
                item(row.item, end, y + 5, 15);
            } else {
                symbol(row.sprite >= 0 ? row.sprite : REWARD, end, y + 5, 15);
            }
        }
        int limit = end - x - 30;
        text(name, x + 26, y + 3, limit, theme.text);
        text(chapterName, x + 26, y + 14, limit, theme.muted);
        if (hot && (width(name) > limit || width(chapterName) > limit)) {
            ui.tooltip = node.name + "\n" + chapterName;
        }
    }
}
