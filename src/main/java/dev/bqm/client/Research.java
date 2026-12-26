package dev.bqm.client;

import static dev.bqm.client.Paint.*;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import cpw.mods.fml.common.Loader;
import dev.bqm.Modern;
import dev.bqm.api.ResearchHints;
import dev.bqm.client.QuestModel.Chapter;
import dev.bqm.client.QuestModel.Node;
import dev.bqm.client.QuestModel.State;

final class Research {

    static final class Topic {

        String subject;
        String question;
    }

    static final boolean HAS_RESEARCH = Loader.isModLoaded("betterquestingresearch");
    private static Map<?, ?> questTitles = Collections.emptyMap();

    static void registerHints() {
        if (!HAS_RESEARCH) {
            return;
        }
        try {
            var profile = Class.forName("dev.bqm.research.QuantumResearch");
            questTitles = (Map<?, ?>) profile.getMethod("questTitleKeys")
                .invoke(null);
        } catch (ClassNotFoundException | NoSuchMethodException olderResearch) {
            return;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Modern.LOG.warn("Cannot load quest research requirements", e);
            return;
        }
        if (!questTitles.isEmpty()) {
            ResearchHints.register((quest, research, viewer) -> {
                var key = questTitles.get(quest);
                return key instanceof String title ? StatCollector.translateToLocal(title) : null;
            });
        }
    }

    private static final class Entry {

        final List<ResourceLocation> prerequisites = new ArrayList<>();
        String category;
        String title;
        String description;
        ItemStack blueprint;
        String cost;
        State state;
    }

    // Resolve the optional API only when a project is visible in the book.
    private Method getRevision;
    private boolean unavailable;
    private long nextRevisionCheck;
    private static final long REVISION_CHECK_INTERVAL = 180;

    private void readRegistry() throws ReflectiveOperationException {
        var state = Class.forName("dev.bqm.research.client.ResearchClientState");
        var registry = Class.forName("dev.bqm.research.ResearchRegistry");
        var blueprint = Class.forName("dev.bqm.research.ResearchItems$ItemResearchBlueprint");
        getRevision = state.getMethod("getRevision");
        var completed = state.getMethod("hasCompleted", ResourceLocation.class);
        var active = state.getMethod("isActive", ResourceLocation.class);
        Method questAccess = null;
        try {
            questAccess = state.getMethod("hasQuestAccess", ResourceLocation.class);
            halfPoint = (boolean) state.getMethod("hasHalfPoint")
                .invoke(null);
        } catch (NoSuchMethodException olderResearch) {
            halfPoint = false;
        }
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
            for (Object required : (Iterable<?>) type.getMethod("getPrerequisites")
                .invoke(definition)) {
                entry.prerequisites.add((ResourceLocation) required);
            }
            entry.category = (String) type.getMethod("getCategory")
                .invoke(definition);
            entry.title = (String) type.getMethod("getTitle")
                .invoke(definition);
            entry.description = (String) type.getMethod("getDescription")
                .invoke(definition);
            entry.blueprint = (ItemStack) create.invoke(null, id);
            String duration = ticks % 1200 == 0 ? tr("researchMinutes", ticks / 1200) : (ticks / 20.0) + "s";
            entry.cost = price + " " + tr("researchPoints") + "  " + duration + "  " + energy + " RF/t";
            if ((boolean) completed.invoke(null, id)) {
                entry.state = State.COMPLETE;
            } else if ((boolean) active.invoke(null, id)) {
                entry.state = State.ACTIVE;
            } else {
                boolean ready = questAccess == null || (boolean) questAccess.invoke(null, id);
                entry.state = ready && points >= price ? State.AVAILABLE : State.LOCKED;
                for (var required : entry.prerequisites) {
                    if (!(boolean) completed.invoke(null, required)) {
                        entry.state = State.LOCKED;
                        break;
                    }
                }
            }
            registered.put(id, entry);
        }
    }

    private long revision;
    private long points;
    private boolean halfPoint;
    private static final int ROW = 86;
    private final List<String> filters = new ArrayList<>();
    private final List<Node> topics = new ArrayList<>();
    private final List<Node> visible = new ArrayList<>();
    private final Map<ResourceLocation, Entry> registered = new LinkedHashMap<>();
    private final List<Entry> visibleRegistered = new ArrayList<>();
    private QuestModel book;
    private int filter, first, max, done;

    private boolean refreshRegistry(boolean force) {
        if (!HAS_RESEARCH || unavailable) {
            return false;
        }
        try {
            long now = System.currentTimeMillis();
            if (!force && getRevision != null && now < nextRevisionCheck) {
                return false;
            }
            nextRevisionCheck = now + REVISION_CHECK_INTERVAL;
            if (!force && getRevision != null && revision == (long) getRevision.invoke(null)) {
                return false;
            }
            registered.clear();
            readRegistry();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            unavailable = true;
            registered.clear();
            Modern.LOG.warn("Cannot read BetterQuestingResearch data", e);
        }
        return true;
    }

    // Chapter-specific display coordinates, relative to the first prerequisite in the authored BQ layout.
    static final class Placement {

        String project;
        int dx, dy, size;
        UUID[] from;
        UUID[] to = new UUID[0];
        Map<UUID, int[]> via = Collections.emptyMap();
        int[] parentPath;
    }

    static final class Layout {

        final Map<ResourceLocation, Node> nodes = new LinkedHashMap<>();
        final List<Wire> edges;
        double left = Double.POSITIVE_INFINITY, top = Double.POSITIVE_INFINITY;
        double right = Double.NEGATIVE_INFINITY, bottom = Double.NEGATIVE_INFINITY;

        Layout(Chapter chapter, Placement[] placements, Map<ResourceLocation, Entry> projects) {
            edges = new ArrayList<>(chapter.edges);
            for (var placement : placements) {
                var id = new ResourceLocation(Modern.ID, placement.project);
                Entry entry = projects.get(id);
                Node anchor = chapter.nodes.get(placement.from[0]);
                if (anchor == null || entry == null || entry.blueprint == null) {
                    continue;
                }
                Node node = new Node();
                node.chapter = chapter.id;
                node.blueprint = true;
                node.shape = Shape.HEX;
                node.x = anchor.x + placement.dx;
                node.y = anchor.y + placement.dy;
                node.w = node.h = placement.size;
                node.parents.addAll(Arrays.asList(placement.from));
                node.children.addAll(Arrays.asList(placement.to));
                nodes.put(id, node);
                left = Math.min(left, node.x - node.w / 2);
                top = Math.min(top, node.y - node.h / 2);
                right = Math.max(right, node.x + node.w / 2);
                bottom = Math.max(bottom, node.y + node.h / 2);
            }
            for (var placement : placements) {
                var id = new ResourceLocation(Modern.ID, placement.project);
                Node node = nodes.get(id);
                if (node == null) {
                    continue;
                }
                // Draw shared requirements once, through the blueprint. The BQ dependency graph stays intact.
                edges.removeIf(wire -> node.parents.contains(wire.from.id) && node.children.contains(wire.to.id));
                for (UUID quest : node.parents) {
                    Node parent = chapter.nodes.get(quest);
                    if (parent != null) {
                        edges.add(Wire.research(parent, node, placement.via.get(quest)));
                    }
                }
                for (UUID quest : node.children) {
                    Node child = chapter.nodes.get(quest);
                    if (child != null) {
                        edges.add(Wire.research(node, child, placement.via.get(quest)));
                    }
                }
                for (var required : projects.get(id).prerequisites) {
                    Node parent = nodes.get(required);
                    if (parent != null) {
                        edges.add(Wire.research(parent, node, placement.parentPath));
                    }
                }
            }
        }
    }

    void updateMap(Chapter chapter) {
        if (!HAS_RESEARCH) {
            return;
        }
        Placement[] placements = Expedition.research(chapter);
        if (placements == null) {
            return;
        }
        boolean changed = refreshRegistry(false);
        if (unavailable) {
            chapter.research = null;
            return;
        }
        if (chapter.research == null) {
            chapter.research = new Layout(chapter, placements, registered);
            changed = true;
        }
        if (!changed) {
            return;
        }
        chapter.research.nodes.forEach((id, node) -> {
            Entry entry = registered.get(id);
            node.icon = entry.blueprint;
            node.state = entry.state;
        });
    }

    void open() {
        filter = first = 0;
        book = null;
    }

    private void update(QuestModel model) {
        book = model;
        filters.clear();
        filters.add(tr("allTopics"));
        filters.add(tr("availableTopics"));
        filters.add(tr("COMPLETE"));
        topics.clear();
        done = 0;
        for (var chapter : book.chapters.values()) {
            for (Node node : chapter.nodes.values()) {
                // A gated quest already links to its registered project. Don't list it as a second project.
                if (node.topic == null && (node.hint.isEmpty() || questTitles.containsKey(node.id))) {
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
        for (var entry : registered.values()) {
            if (entry.state == State.COMPLETE) {
                done++;
            }
            if (!filters.contains(entry.category)) {
                filters.add(entry.category);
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
        for (var entry : registered.values()) {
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
        boolean bookChanged = book != screen.book();
        boolean projectsChanged = refreshRegistry(bookChanged);
        if (bookChanged || projectsChanged) {
            update(screen.book());
        }
        box(left, 0, right - left, ui.height, 0x520d152a);
        int margin = Math.max(8, (right - left) / 25);
        int x = left + margin;
        int w = right - left - margin * 2;
        BookFont.draw(tr("lab"), x, 13, w - 64, ui.theme.pending, 12);
        String count = done + " / " + (topics.size() + registered.size());
        int countWidth = BookFont.width(count, 10);
        String balance = this.points + (halfPoint ? ".5" : "");
        String points = HAS_RESEARCH && !unavailable ? tr("researchPoints") + " " + balance : "";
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
            hoverBlueprint(ui, entry.blueprint);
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

    static void hoverBlueprint(Widgets ui, ItemStack blueprint) {
        ui.hovered = blueprint;
        ui.tooltip = String.join("\n", blueprint.getTooltip(MC.thePlayer, false));
    }
}
