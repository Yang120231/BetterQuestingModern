package dev.bqm.client;

import static dev.bqm.client.Paint.*;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import cpw.mods.fml.common.Loader;
import dev.bqm.client.QuestModel.Node;
import dev.bqm.client.QuestModel.State;

final class Research {

    static final class Topic {

        String subject;
        String question;
    }

    static final boolean HAS_RESEARCH = Loader.isModLoaded("betterquestingresearch");

    private static final class Entry {

        String category;
        String title;
        String description;
        ItemStack blueprint;
        String cost;
        State state;
    }

    // Resolve the optional API only when opening the research page.
    private Method getRevision;
    private boolean unavailable;

    private void readRegistry() throws ReflectiveOperationException {
        var state = Class.forName("dev.bqm.research.client.ResearchClientState");
        var registry = Class.forName("dev.bqm.research.ResearchRegistry");
        var blueprint = Class.forName("dev.bqm.research.ResearchItems$ItemResearchBlueprint");
        getRevision = state.getMethod("getRevision");
        var completed = state.getMethod("hasCompleted", ResourceLocation.class);
        var active = state.getMethod("isActive", ResourceLocation.class);
        var create = blueprint.getMethod("create", ResourceLocation.class);
        revision = (long) getRevision.invoke(null);
        points = (long) state.getMethod("getPoints")
            .invoke(null);

        for (Object definition : (Iterable<?>) registry.getMethod("values")
            .invoke(null)) {
            var type = definition.getClass();
            var id = (ResourceLocation) type.getMethod("getId")
                .invoke(definition);
            long price = (long) type.getMethod("getPoints")
                .invoke(definition);
            long ticks = (long) type.getMethod("getDurationTicks")
                .invoke(definition);
            long energy = (long) type.getMethod("getEnergyPerTick")
                .invoke(definition);
            var entry = new Entry();
            entry.category = (String) type.getMethod("getCategory")
                .invoke(definition);
            entry.title = (String) type.getMethod("getTitle")
                .invoke(definition);
            entry.description = (String) type.getMethod("getDescription")
                .invoke(definition);
            entry.blueprint = (ItemStack) create.invoke(null, id);
            entry.cost = price + " " + tr("researchPoints") + "  " + (ticks / 20.0) + "s  " + energy + " RF/t";
            if ((boolean) completed.invoke(null, id)) {
                entry.state = State.COMPLETE;
            } else if ((boolean) active.invoke(null, id)) {
                entry.state = State.ACTIVE;
            } else {
                entry.state = points >= price ? State.AVAILABLE : State.LOCKED;
                for (Object required : (Iterable<?>) type.getMethod("getPrerequisites")
                    .invoke(definition)) {
                    if (!(boolean) completed.invoke(null, required)) {
                        entry.state = State.LOCKED;
                        break;
                    }
                }
            }
            registered.add(entry);
        }
    }

    private boolean changed() {
        if (getRevision == null || unavailable) {
            return false;
        }
        try {
            return revision != (long) getRevision.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            disableRegistry(e);
            return true;
        }
    }

    private void disableRegistry(Throwable cause) {
        unavailable = true;
        dev.bqm.Modern.LOG.warn("Cannot read BetterQuestingResearch data", cause);
    }

    private long revision;
    private long points;
    private static final int ROW = 86;
    private final List<String> filters = new ArrayList<>();
    private final List<Node> topics = new ArrayList<>();
    private final List<Node> visible = new ArrayList<>();
    private final List<Entry> registered = new ArrayList<>();
    private final List<Entry> visibleRegistered = new ArrayList<>();
    private QuestModel book;
    private int filter, first, max, done;

    void update(QuestModel model) {
        book = model;
        filters.clear();
        filters.add(tr("allTopics"));
        filters.add(tr("availableTopics"));
        filters.add(tr("COMPLETE"));
        topics.clear();
        registered.clear();
        done = 0;
        for (var chapter : book.chapters.values()) {
            for (Node node : chapter.nodes.values()) {
                if (node.topic == null && node.hint.isEmpty()) {
                    continue;
                }
                topics.add(node);
                if (node.complete()) {
                    done++;
                }
                if (node.topic != null && !filters.contains(node.topic.subject)) {
                    filters.add(node.topic.subject);
                }
            }
        }
        if (HAS_RESEARCH && !unavailable) {
            try {
                readRegistry();
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                disableRegistry(e);
                registered.clear();
            }
            for (var entry : registered) {
                if (entry.state == State.COMPLETE) {
                    done++;
                }
                if (!filters.contains(entry.category)) {
                    filters.add(entry.category);
                }
            }
        }
        topics.sort((a, b) -> Integer.compare(a.sprite, b.sprite));
        select(filter < filters.size() ? filter : 0);
    }

    private void select(int index) {
        if (index != filter) {
            first = 0;
        }
        filter = index;
        visible.clear();
        visibleRegistered.clear();
        for (Node node : topics) {
            boolean available = !node.complete() && node.state != State.LOCKED;
            if (filter == 0 || filter == 1 && available
                || filter == 2 && node.complete()
                || filter >= 3 && node.topic != null
                    && filters.get(filter)
                        .equals(node.topic.subject)) {
                visible.add(node);
            }
        }
        for (var entry : registered) {
            if (filter == 0 || filter == 1 && entry.state == State.AVAILABLE
                || filter == 2 && entry.state == State.COMPLETE
                || filter >= 3 && filters.get(filter)
                    .equals(entry.category)) {
                visibleRegistered.add(entry);
            }
        }
    }

    void scroll(int rows) {
        first = Math.max(0, Math.min(first + rows, max));
    }

    void draw(Widgets ui, ModernScreen screen, int left, int right) {
        if (book != screen.book() || changed()) {
            update(screen.book());
        }
        box(left, 0, right - left, ui.height, 0x520d152a);
        int margin = Math.max(8, (right - left) / 25);
        int x = left + margin;
        int w = right - left - margin * 2;
        BookFont.draw(tr("lab"), x, 13, w - 64, ui.theme.pending, 12);
        String count = done + " / " + (topics.size() + registered.size());
        int countWidth = BookFont.width(count, 10);
        String points = HAS_RESEARCH && !unavailable ? tr("researchPoints") + " " + this.points : "";
        int pointsWidth = BookFont.width(points, 8);
        BookFont.draw(count, x + w - pointsWidth - countWidth - 8, 14, countWidth, ui.theme.accent, 10);
        BookFont.draw(points, x + w - pointsWidth, 15, pointsWidth, ui.theme.pending, 8);

        int y = 34;
        int next = x;
        for (int i = 0; i < filters.size(); i++) {
            int index = i;
            String name = filters.get(i);
            int length = Math.min(w, width(name) + 12);
            if (next + length > x + w) {
                next = x;
                y += 20;
            }
            ui.button(next, y, length, name, name, filter == index, () -> select(index));
            next += length + 3;
        }
        y += 25;
        int columns = Math.max(1, (w + 6) / 156);
        int rows = Math.max(1, (ui.height - y - 4) / ROW);
        int totalVisible = visible.size() + visibleRegistered.size();
        max = Math.max(0, (totalVisible + columns - 1) / columns - rows);
        scroll(0);
        int stride = (w + 6) / columns;
        if (totalVisible == 0) {
            center(tr("noResults"), x, y + 28, w, ui.theme.muted);
        }
        for (int i = 0; i < rows * columns && i + first * columns < totalVisible; i++) {
            int index = i + first * columns;
            int cardX = x + i % columns * stride;
            int cardY = y + i / columns * ROW;
            if (index >= visibleRegistered.size()) {
                card(ui, screen, visible.get(index - visibleRegistered.size()), cardX, cardY, stride - 6);
            } else {
                card(ui, visibleRegistered.get(index), cardX, cardY, stride - 6);
            }
        }
        ui.scroll(right - 9, y, rows * ROW - 6, first, max + rows, rows);
    }

    private void card(Widgets ui, ModernScreen screen, Node node, int x, int y, int w) {
        Theme t = ui.theme;
        boolean hot = ui.hit(x, y, w, ROW - 6, () -> screen.openTopic(node));
        ui.panel(x, y, w, ROW - 6);
        if (hot) {
            frame(x, y, w, ROW - 6, 0xffe2dcad);
        }
        shapeBackground(Shape.HEX, x + 21, y + 20, 14, 14, -1);
        shapeOutline(Shape.HEX, x + 21, y + 20, 14, 14, t.color(node.state));
        questIcon(node, x + 12, y + 11, 18, -1);
        String chapter = book.chapters.get(node.chapter)
            .caption();
        String title = node.topic == null ? chapter : chapter + " · " + node.topic.subject;
        BookFont.draw(title, x + 40, y + 9, w - 46, t.muted, 7);
        BookFont.draw(node.name, x + 40, y + 21, w - 46, t.pending, 9);
        String question = node.topic == null ? node.hint : node.topic.question;
        int length = (int) ((w - 14) / Preferences.current.fontScale);
        String firstLine = MC.fontRenderer.trimStringToWidth(question, length);
        text(firstLine, x + 7, y + 39, w - 14, t.text);
        text(question.substring(firstLine.length()), x + 7, y + 50, w - 14, t.text);
        box(x + 7, y + 62, w - 14, 1, t.border);
        text(tr(node.state.name()), x + 7, y + 66, w - 28, t.color(node.state));
        symbol(LAB, x + w - 18, y + 65, 10);
    }

    private void card(Widgets ui, Entry entry, int x, int y, int w) {
        Theme theme = ui.theme;
        boolean hot = ui.hit(x, y, w, ROW - 6, () -> Actions.recipe(entry.blueprint, false));
        ui.panel(x, y, w, ROW - 6);
        if (hot) {
            frame(x, y, w, ROW - 6, 0xffe2dcad);
            ui.hovered = entry.blueprint;
            ui.tooltip = String.join("\n", entry.blueprint.getTooltip(MC.thePlayer, false));
        }
        shapeBackground(Shape.HEX, x + 21, y + 20, 14, 14, -1);
        shapeOutline(Shape.HEX, x + 21, y + 20, 14, 14, theme.color(entry.state));
        item(entry.blueprint, x + 12, y + 11, 18);
        BookFont.draw(entry.category, x + 40, y + 9, w - 46, theme.muted, 7);
        BookFont.draw(entry.title, x + 40, y + 21, w - 46, theme.pending, 9);
        int length = (int) ((w - 14) / Preferences.current.fontScale);
        String firstLine = MC.fontRenderer.trimStringToWidth(entry.description, length);
        text(firstLine, x + 7, y + 39, w - 14, theme.text);
        text(entry.description.substring(firstLine.length()), x + 7, y + 50, w - 14, theme.text);
        box(x + 7, y + 62, w - 14, 1, theme.border);
        text(tr(entry.state.name()) + "  " + entry.cost, x + 7, y + 66, w - 14, theme.color(entry.state));
    }
}
