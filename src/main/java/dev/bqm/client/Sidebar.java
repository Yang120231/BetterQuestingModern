package dev.bqm.client;

import static dev.bqm.client.Paint.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import dev.bqm.Modern;
import dev.bqm.client.QuestModel.Chapter;

final class Sidebar {

    private final ModernScreen screen;
    private static final Map<UUID, String> CHAPTER_GROUPS = loadGroups();
    private final List<Chapter> rows = new ArrayList<>();
    private final Map<Integer, String> groups = new HashMap<>();
    private final Preferences prefs = Preferences.current;
    private int first, visible, rowHeight, top;
    int width;
    boolean expanded;

    Sidebar(ModernScreen screen) {
        this.screen = screen;
    }

    void resize(int w, int h) {
        width = prefs.pinned || expanded ? Math.min(132, Math.max(106, w / 4)) : 20;
        rowHeight = 14;
        top = 20 + (Research.HAS_RESEARCH ? rowHeight * 3 : 0);
        visible = Math.max(1, (h - top - 1) / rowHeight);
    }

    private static Map<UUID, String> loadGroups() {
        var groups = new HashMap<UUID, String>();
        try (var stream = Sidebar.class.getResourceAsStream("/assets/" + Modern.ID + "/chapter_groups.properties")) {
            if (stream != null) {
                var mapping = new Properties();
                mapping.load(stream);
                for (String key : mapping.stringPropertyNames()) {
                    var id = UUID.fromString(key);
                    String group = mapping.getProperty(key);
                    groups.put(id, group);
                    groups.putIfAbsent(roundedGroupKey(id), group);
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            Modern.LOG.warn("Cannot load chapter groups", e);
        }
        return groups;
    }

    // Some quest JSON exports rounded both 64-bit halves through double. Only use this key for sidebar grouping.
    private static UUID roundedGroupKey(UUID id) {
        long high = (long) (double) id.getMostSignificantBits();
        long low = (long) (double) id.getLeastSignificantBits();
        return new UUID(high, low);
    }

    private static String groupOf(Chapter chapter) {
        if (chapter.stage >= 0) {
            return Integer.toString(chapter.stage / 4);
        }
        String group = CHAPTER_GROUPS.get(chapter.id);
        return group != null ? group : CHAPTER_GROUPS.get(roundedGroupKey(chapter.id));
    }

    void update(Chapter reveal) {
        rows.clear();
        groups.clear();
        var sections = new LinkedHashMap<String, List<Chapter>>();
        for (Chapter chapter : screen.book().chapters.values()) {
            String key = groupOf(chapter);
            sections.computeIfAbsent(key, ignored -> new ArrayList<>())
                .add(chapter);
        }

        for (var section : sections.entrySet()) {
            String key = section.getKey();
            if (key != null) {
                groups.put(rows.size(), key);
                rows.add(null);
                if (section.getValue()
                    .contains(reveal)) {
                    Preferences.session.collapsedGroups.remove(key);
                }
                if (Preferences.session.collapsedGroups.contains(key)) {
                    continue;
                }
            }
            rows.addAll(section.getValue());
        }
        if (reveal != null) {
            int index = rows.indexOf(reveal);
            if (index >= 0) {
                first = Math.max(index - visible + 1, Math.min(first, index));
            }
        }
        scroll(0);
    }

    void scroll(int delta) {
        first = Math.max(0, Math.min(first + delta, rows.size() - visible));
    }

    private void toggle(String group) {
        var collapsed = Preferences.session.collapsedGroups;
        if (!collapsed.add(group)) {
            collapsed.remove(group);
        }
        update(null);
    }

    void draw(Widgets ui) {
        Theme t = ui.theme;
        int height = ui.height;
        int end = width - 1;
        box(0, 0, end, height, alpha(t.panel, prefs.panelOpacity));
        paper(0, 0, end, height);
        box(end, 0, 1, height, t.border);
        if (!prefs.pinned && !expanded) {
            ui.icon(0, 0, end, height, ARROW, 10, tr("pin"), false, screen::pin);
            return;
        }

        QuestModel book = screen.book();
        box(0, 0, end, 20, 0x242c3036);
        box(0, 20, end, 1, t.border);
        symbol(BRAND, 4, 4, 13);
        String title = book.title.isEmpty() ? tr("book") : book.title.split(" · ", 2)[0];
        text(title, 19, 6, end - 40, t.muted);
        if (ui.mx < end - 20 && ui.my < 20) {
            ui.tooltip = title + "  " + book.done + "/" + book.nodes.size();
            if (!book.party.isEmpty()) {
                ui.tooltip += "\n" + book.party;
            }
        }
        ui.icon(end - 20, 0, 20, 20, prefs.pinned ? FIXED : PIN, 12, tr("pin"), false, screen::pin);
        if (Research.HAS_RESEARCH) {
            navigation(ui, 0, BOOK, "handbook", !screen.overview() && !screen.researching(), screen::manual);
            navigation(ui, 1, PLAN, "overview", screen.overview(), screen::showOverview);
            navigation(ui, 2, LAB, "lab", screen.researching(), screen::showResearch);
            box(0, top - 1, end, 1, t.border);
        }

        for (int index = first; index < Math.min(rows.size(), first + visible); index++) {
            Chapter chapter = rows.get(index);
            int y = top + (index - first) * rowHeight;
            if (chapter == null) {
                String key = groups.get(index);
                boolean hot = ui.hit(0, y, end, rowHeight, () -> toggle(key));
                boolean folded = Preferences.session.collapsedGroups.contains(key);
                box(0, y, end, rowHeight, hot ? 0x35ffffff : 0x1cffffff);
                int color = hot ? 0xffffffaa : t.text;
                for (int i = 0; i < 4; i++) {
                    if (folded) {
                        box(4 + i, y + 4 + i, 1, 7 - 2 * i, color);
                    } else {
                        box(3 + i, y + 5 + i, 7 - 2 * i, 1, color);
                    }
                }
                text(tr("group." + key), 14, y + 3, end - 17, color);
            } else {
                chapterRow(ui, chapter, y);
            }
        }
        if (rows.size() > visible) {
            int thumb = Math.max(6, visible * visible * rowHeight / rows.size());
            int offset = (visible * rowHeight - thumb) * first / (rows.size() - visible);
            box(end - 2, top + offset, 2, thumb, 0x99969da3);
        }
    }

    private void navigation(Widgets ui, int index, int icon, String key, boolean active, Runnable action) {
        int y = 20 + index * rowHeight;
        boolean hot = ui.hit(0, y, width - 1, rowHeight, action);
        if (hot) {
            box(0, y, width - 1, rowHeight, 0x18ffffff);
        }
        symbol(icon, 6, y + (rowHeight - 11) / 2, 11);
        int color = active ? ui.theme.accent : hot ? 0xffffffaa : ui.theme.text;
        text(tr(key), 21, y + 3, width - 24, color);
    }

    private void chapterRow(Widgets ui, Chapter chapter, int y) {
        boolean current = chapter == screen.chapter && !screen.overview() && !screen.researching();
        boolean hot = ui.hit(0, y, width - 1, rowHeight, () -> screen.select(chapter));
        if (current || hot) {
            box(0, y, width - 1, rowHeight, current ? 0x21ffffff : 0x18ffffff);
        }
        if (current) {
            frame(1, y, width - 3, rowHeight, 0x8cffffff);
        }
        int size = Math.min(11, rowHeight - 2);
        int iconY = y + (rowHeight - size) / 2;
        if (chapter.stage >= 0) {
            symbol(16 + chapter.stage, 10, iconY, size);
        } else {
            item(chapter.icon, 10, iconY, size);
        }
        int color = current ? ui.theme.text : ui.theme.muted;
        if (chapter.done > 0) {
            color = chapter.done == chapter.nodes.size() ? ui.theme.complete : ui.theme.accent;
        }
        int space = width - (chapter.pending > 0 ? 40 : 29);
        String caption = chapter.caption();
        if ("main".equals(groupOf(chapter)) && caption.startsWith("主线 ")) {
            caption = caption.substring(3);
        }
        int length = MC.fontRenderer.getStringWidth(caption);
        float scale = Math.min(prefs.fontScale, Math.max(.5f, (space - 1f) / Math.max(1, length)));
        int textY = y + Math.max(0, Math.round((rowHeight - 8 * scale) / 2));
        label(caption, 25, textY, space, hot ? 0xffffffaa : color, scale);
        if (chapter.pending > 0) {
            pendingBadge(width - 13, y + 2, 9);
        }
        if (hot) {
            ui.tooltip = chapter.caption() + "  " + chapter.done + "/" + chapter.nodes.size();
        }
    }
}
