package dev.bqm.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

final class QuestModel {

    enum State {
        LOCKED,
        AVAILABLE,
        ACTIVE,
        COMPLETE,
        PENDING,
        CLAIMED,
        REPEAT
    }

    static final class Row {

        final int index;
        final String title;
        final ItemStack item;
        final boolean check;
        final boolean done;
        final int sprite;
        final String amount;

        Row(int index, String title, ItemStack item, boolean check, boolean done) {
            this.index = index;
            this.title = title;
            this.item = item;
            this.check = check;
            this.done = done;
            this.sprite = -1;
            this.amount = "";
        }

        Row(int index, String title, int sprite, String amount) {
            this.index = index;
            this.title = title + "  " + amount;
            this.sprite = sprite;
            this.amount = amount;
            this.item = null;
            this.check = false;
            this.done = false;
        }
    }

    static final class Choice {

        final int index;
        final int selected;
        final List<Row> options = new ArrayList<>();

        Choice(int index, int selected) {
            this.index = index;
            this.selected = selected;
        }

        boolean ready() {
            return selected >= 0 && selected < options.size() && options.get(selected).item != null;
        }
    }

    static final class Node {

        UUID id, chapter;
        QuestAdapter.Inputs inputs;
        String name, description, hint, search;
        ItemStack icon;
        ResourceLocation texture;
        Shape shape;
        int sprite = -1;
        boolean styled, entry, milestone, pendingRewards;
        boolean blueprint;
        Research.Topic topic;
        IIcon flatItem;
        int flatItemColor;
        boolean flatItemResolved;
        double x, y, w, h;
        int count, done;
        State state;
        boolean cross, hidden, repeatable;
        final List<UUID> parents = new ArrayList<>();
        final List<UUID> children = new ArrayList<>();
        final List<UUID> wires = new ArrayList<>();
        final List<Row> tasks = new ArrayList<>();
        final List<Row> rewards = new ArrayList<>();
        final List<Choice> choices = new ArrayList<>();

        boolean hasOnlyCheckboxes() {
            for (Row task : tasks) {
                if (!task.check) {
                    return false;
                }
            }
            return !tasks.isEmpty();
        }

        boolean needsChoice() {
            for (Choice choice : choices) {
                if (!choice.ready()) {
                    return true;
                }
            }
            return false;
        }

        boolean complete() {
            return state == State.COMPLETE || state == State.CLAIMED || state == State.PENDING;
        }

        boolean contains(double px, double py) {
            double dx = 2 * (px - x) / w;
            double dy = 2 * (py - y) / h;
            return Math.abs(dx) <= 1 && Math.abs(dy) <= 1 && (dx == 0 && dy == 0 || shape.edge(dx, dy) >= .999);
        }
    }

    static final class Chapter {

        UUID id;
        String name;
        ItemStack icon;
        ResourceLocation background;
        int bgSize, done, pending;
        int stage = -1;
        Expedition route;
        Research.Layout research;
        final Map<UUID, Node> nodes = new LinkedHashMap<>();
        final List<Decoration> art = new ArrayList<>();
        final List<Wire> edges = new ArrayList<>();
        double left = Double.POSITIVE_INFINITY, top = Double.POSITIVE_INFINITY;
        double right = Double.NEGATIVE_INFINITY, bottom = Double.NEGATIVE_INFINITY;

        private MapIndex index;

        MapIndex index() {
            if (index == null || index.research != research) {
                index = new MapIndex(this);
            }
            return index;
        }

        void include(double x, double y, double w, double h) {
            left = Math.min(left, x);
            top = Math.min(top, y);
            right = Math.max(right, x + w);
            bottom = Math.max(bottom, y + h);
        }

        void fit(Camera camera) {
            if (route != null) {
                route.fit(camera);
            } else if (research != null) {
                camera.fit(
                    Math.min(left, research.left),
                    Math.min(top, research.top),
                    Math.max(right, research.right),
                    Math.max(bottom, research.bottom));
            } else if (left <= right) {
                camera.fit(left, top, right, bottom);
            } else {
                camera.aim(0, 0, 1);
            }
        }

        String caption() {
            return stage < 0 ? name : (stage + 1) + ". " + name;
        }
    }

    final Map<UUID, Chapter> chapters = new LinkedHashMap<>();
    final Map<UUID, Node> nodes;
    boolean editor, editing;
    String party = "", title = "";
    int pending, done;

    QuestModel() {
        this(null);
    }

    QuestModel(QuestModel previous) {
        // A new model identity refreshes open panels. Only full reads change the canonical UUID map.
        nodes = previous == null ? new LinkedHashMap<>() : previous.nodes;
        if (previous != null) {
            done = previous.done;
            pending = previous.pending;
        }
    }

    void applyProgress(Node update) {
        Chapter chapter = chapters.get(update.chapter);
        Node node = chapter.nodes.get(update.id);
        int completed = Boolean.compare(update.complete(), node.complete());
        int unclaimed = Boolean.compare(update.state == State.PENDING, node.state == State.PENDING);
        chapter.done += completed;
        chapter.pending += unclaimed;
        // A quest may be placed in several chapters but counts only once in the book.
        if (nodes.get(update.id) == node) {
            done += completed;
            pending += unclaimed;
        }
        node.inputs = update.inputs;
        node.state = update.state;
        node.count = update.count;
        node.done = update.done;
        node.search = update.search;
        node.tasks.clear();
        node.tasks.addAll(update.tasks);
        node.rewards.clear();
        node.rewards.addAll(update.rewards);
        node.choices.clear();
        node.choices.addAll(update.choices);
    }

    List<Node> search(String query) {
        String text = query.toLowerCase(Locale.ROOT)
            .trim();
        List<Node> matches = new ArrayList<>();
        for (Chapter chapter : chapters.values()) {
            for (Node node : chapter.nodes.values()) {
                if (node.search.contains(text)) {
                    matches.add(node);
                }
            }
        }
        return matches;
    }
}
