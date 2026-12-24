package dev.bqm.client;

import static dev.bqm.client.QuestModel.*;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.google.gson.Gson;

import dev.bqm.Modern;

/** Presentation of the Industrial Expedition book. All task actions still use the original BQ identifiers. */
final class Expedition {

    private static final String TITLE = "量子时代 · 工业远征";
    private static final Stage[] STAGES = load("expedition.json", Stage[].class, new Stage[0]);
    private static final Overview OVERVIEW = load("chapter_overview.json", Overview.class, new Overview());
    private static final int[] MAIN = { 0, 3, 4, 7, 8, 11, 12, 15 };
    private static final int[] MAIN_X = { 84, 244, 378, 538, 672, 832, 966, 1148 };
    private static final int[] PLAN = { 0, 1, 4, 7, 10, 13, 14, 15 };
    private static final int[] PLAN_X = { 84, 226, 413, 600, 787, 974, 1116, 1258 };
    private static final Shape[] ARMS = { Shape.CIRCLE, Shape.ROUND, Shape.CIRCLE, Shape.GEAR };
    private static final int[] PARENT = { -1, 0, 0, 0, 3, 3, 3, 3, 7, 7, 7, 7, 11, 11, 11, 11 };
    private static final int[] SOURCE_X = { 0, 120, 120, 240, 360, 360, 360, 480, 600, 600, 600, 720, 840, 840, 840,
        960 };
    private static final int[] SOURCE_Y = { 0, -100, 100, 0, -100, 100, 220, 0, -100, 100, 220, 0, -100, 100, 220, 0 };

    private static final class Stage {

        String name;
        String[] quests;
        Research.Topic[] topics;
    }

    private static final class Overview {

        Map<String, Position> chapters = Collections.emptyMap();
        Map<String, String> aliases = Collections.emptyMap();
        Map<UUID, Research.Placement[]> research = Collections.emptyMap();

        String key(Node node) {
            return aliases.getOrDefault(node.name, node.name);
        }
    }

    private static final class Position {

        int x, y;
        boolean main;
        // Additional links use the gaps between rows. Each pair is an intermediate (x, y) point.
        Map<String, int[]> onHover = Collections.emptyMap();
    }

    private final Node[] slots;
    private final int[] main;
    private final boolean overview;
    private final double[] jointX = new double[ARMS.length];
    private final int[] jointColor = new int[ARMS.length];
    private int joints;

    private static <T> T load(String file, Class<T> type, T fallback) {
        String path = "/assets/" + Modern.ID + "/" + file;
        try (var stream = Expedition.class.getResourceAsStream(path)) {
            if (stream != null) {
                T value = new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), type);
                if (value != null) {
                    return value;
                }
            }
        } catch (IOException | RuntimeException e) {
            Modern.LOG.warn("Cannot load Industrial Expedition layout", e);
        }
        return fallback;
    }

    static void arrange(String title, Chapter chapter, boolean editing) {
        if (!TITLE.equals(title)) {
            return;
        }
        for (int i = 0; i < STAGES.length; i++) {
            Stage stage = STAGES[i];
            String fullName = "主线 · 阶段 " + (i + 1) + " · " + stage.name;
            if (!chapter.name.equals(fullName) && !chapter.name.equals(stage.name)) {
                continue;
            }
            chapter.name = stage.name;
            chapter.stage = i;
            Node[] slots = new Node[16];
            var names = Arrays.asList(stage.quests);
            for (Node node : chapter.nodes.values()) {
                int index = names.indexOf(node.name);
                if (index >= 0) {
                    slots[index] = node;
                    if (index == 7 || index == 11) {
                        node.topic = stage.topics[index == 7 ? 0 : 1];
                    }
                    if (!editing) {
                        node.sprite = 32 + i * 16 + index;
                    }
                }
            }
            if (!editing && chapter.art.isEmpty()
                && chapter.background == null
                && Preferences.current.palette().line == Theme.Path.STRAIGHT
                && originalLayout(chapter, slots)) {
                chapter.route = new Expedition(slots, false);
            }
            return;
        }
    }

    static Research.Placement[] research(Chapter chapter) {
        return OVERVIEW.research.get(chapter.id);
    }

    // An edited, partial or re-wired chapter must render its authored geometry and visible dependencies.
    private static boolean originalLayout(Chapter chapter, Node[] slots) {
        if (chapter.nodes.size() != slots.length) {
            return false;
        }
        for (int i = 0; i < slots.length; i++) {
            Node node = slots[i];
            if (node == null || node.w != 32 || node.h != 32) {
                return false;
            }
            if (node.x != SOURCE_X[i] + 16 || node.y != SOURCE_Y[i] + 16) {
                return false;
            }
            int local = 0;
            for (UUID parent : node.wires) {
                if (chapter.nodes.containsKey(parent)) {
                    if (i == 0 || !parent.equals(slots[PARENT[i]].id)) {
                        return false;
                    }
                    local++;
                }
            }
            if (local != (i == 0 ? 0 : 1)) {
                return false;
            }
        }
        return true;
    }

    static Chapter overview(QuestModel book) {
        Chapter plan = new Chapter();
        plan.name = Paint.tr("overview");
        Node[] slots = new Node[16];
        for (Chapter chapter : book.chapters.values()) {
            Node node = new Node();
            node.id = node.chapter = chapter.id;
            node.name = chapter.name;
            node.hint = "";
            node.done = chapter.done;
            node.count = chapter.nodes.size();
            node.icon = chapter.icon;
            node.state = State.LOCKED;
            for (Node task : chapter.nodes.values()) {
                if (task.state != State.LOCKED) {
                    node.state = State.AVAILABLE;
                }
                for (UUID id : task.wires) {
                    Node parent = book.nodes.get(id);
                    if (parent != null && !parent.chapter.equals(chapter.id)
                        && !node.parents.contains(parent.chapter)) {
                        node.parents.add(parent.chapter);
                    }
                }
            }
            node.pendingRewards = chapter.pending > 0;
            if (chapter.done > 0) {
                node.state = chapter.done == node.count ? State.COMPLETE : State.ACTIVE;
            }
            if (chapter.done == node.count && node.count > 0) {
                plan.done++;
            }
            if (chapter.stage >= 0) {
                slots[chapter.stage] = node;
                node.sprite = 16 + chapter.stage;
            }
            plan.nodes.put(node.id, node);
        }
        if (plan.nodes.size() == slots.length && !Arrays.asList(slots)
            .contains(null)) {
            plan.route = new Expedition(slots, true);
        } else {
            arrangeOverview(plan, positions(book, plan));
        }
        return plan;
    }

    private static void arrangeOverview(Chapter plan, Map<UUID, Position> positions) {
        int columns = Math.max(1, (int) Math.ceil(Math.sqrt(plan.nodes.size() * 2)));
        int index = 0;
        for (Node node : plan.nodes.values()) {
            Position position = positions.get(node.id);
            if (position != null) {
                place(node, position.x, position.y, position.main ? 68 : 50, Shape.ROUND);
            } else {
                place(node, index % columns * 102, index / columns * 86, 48, Shape.ROUND);
            }
            plan.include(node.x - node.w / 2, node.y - node.h / 2, node.w, node.h);
            index++;
        }
        // Layout data only controls presentation. BQ decides which directed links actually exist.
        for (Node node : plan.nodes.values()) {
            for (UUID id : node.parents) {
                Node parent = plan.nodes.get(id);
                Position source = positions.get(id);
                if (source == null) {
                    plan.edges.add(new Wire(parent, node, Theme.Path.ELBOW));
                } else {
                    plan.edges.add(Wire.overview(parent, node, source.onHover.get(OVERVIEW.key(node))));
                }
            }
        }
    }

    private static Map<UUID, Position> positions(QuestModel book, Chapter plan) {
        if (!TITLE.equals(book.title) || plan.nodes.size() > OVERVIEW.chapters.size()) {
            return Collections.emptyMap();
        }
        var positions = new HashMap<UUID, Position>();
        for (Node node : plan.nodes.values()) {
            Position position = OVERVIEW.chapters.get(OVERVIEW.key(node));
            if (position == null || positions.containsValue(position)) {
                return Collections.emptyMap();
            }
            positions.put(node.id, position);
        }
        return positions;
    }

    private Expedition(Node[] slots, boolean overview) {
        this.slots = slots;
        this.overview = overview;
        main = overview ? PLAN : MAIN;
        int[] xs = overview ? PLAN_X : MAIN_X;
        int pair = 0;
        for (int i = 0; i < main.length; i++) {
            int index = main[i];
            Node node = slots[index];
            node.entry = i == 0;
            node.milestone = i == main.length - 1;
            if (node.entry) {
                place(node, xs[i], 258, 94, Shape.SQUARE);
            } else if (node.milestone) {
                place(node, xs[i], 258, 108, Shape.DIAMOND);
            } else if (node.topic != null) {
                place(node, xs[i], 258, 84, Shape.HEX);
            } else {
                place(node, xs[i], 258, 70, index % 4 == 0 ? Shape.SQUARE : Shape.CIRCLE);
            }
            if (i + 1 < main.length && main[i + 1] == index + 3) {
                int joint = (xs[i] + xs[i + 1]) / 2;
                place(slots[index + 1], joint, 86, 64, ARMS[pair]);
                place(slots[index + 2], joint, 430, 64, ARMS[pair]);
                pair++;
            }
        }
    }

    private static void place(Node node, int x, int y, int size, Shape shape) {
        node.x = x;
        node.y = y;
        node.w = node.h = size;
        if (!node.styled) {
            node.shape = shape;
        }
    }

    void fit(Camera camera) {
        int width = overview ? 1344 : 1230;
        double scale = Math.min((camera.width - 12) / width, (camera.height - 34) / 528);
        camera.aim(width / 2.0, 258, scale);
    }

    void draw(Camera camera, Theme theme, Node hover, double phase) {
        double y = camera.screenY(258);
        double radius = Wire.radius(camera);
        joints = 0;
        for (int i = 1; i < main.length; i++) {
            int index = main[i - 1];
            Node from = slots[index];
            Node to = slots[main[i]];
            double start = camera.screenX(from.x);
            double end = camera.screenX(to.x);
            if (main[i] == index + 1) {
                Wire.segment(start, y, end, y, radius, theme, from, to, hover, phase);
                continue;
            }
            Node top = slots[index + 1];
            Node bottom = slots[index + 2];
            double joint = camera.screenX(top.x);
            boolean armHot = hover == top || hover == bottom;
            Wire.segment(start, y, joint, y, radius, theme, from, armHot ? hover : to, hover, phase);
            Wire.segment(joint, y, end, y, radius, theme, from, to, hover, phase);
            Node source = overview ? from : slots[PARENT[index + 1]];
            Wire.segment(joint, y, joint, camera.screenY(top.y), radius, theme, source, top, hover, phase);
            Wire.segment(joint, y, joint, camera.screenY(bottom.y), radius, theme, source, bottom, hover, phase);
            int color = top.complete() && bottom.complete() ? theme.complete : 0xff726266;
            if (armHot || hover == from || hover == to) {
                color = 0xffdedeb8;
            }
            jointX[joints] = joint;
            jointColor[joints++] = color;
        }
    }

    // Draw untextured junctions after the dependency batch so the lines cannot cover them.
    void drawJoints(Camera camera) {
        double y = camera.screenY(258);
        double radius = Wire.radius(camera);
        for (int i = 0; i < joints; i++) {
            double joint = jointX[i];
            Paint.square(joint, y, radius, jointColor[i]);
            Paint.square(joint, y, radius * .53, 0xff30282b);
            Paint.square(joint, y, radius * .26, 0xffdec9af);
        }
    }
}
