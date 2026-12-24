package dev.bqm.client;

import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;

import dev.bqm.client.QuestModel.Chapter;
import dev.bqm.client.QuestModel.Node;

/** Immutable layout, queried in world coordinates. Bit positions preserve the authored draw order. */
final class MapIndex {

    final Node[] nodes;
    final Wire[] wires;
    final Research.Layout research;
    final BitSet visible = new BitSet();
    final BitSet lines = new BitSet();
    final BitSet overlap = new BitSet();
    private final BitSet dragged = new BitSet();
    private final BitSet hits = new BitSet();
    private final Bounds tasks, edges;
    private double left = Double.NaN, right, top, bottom;

    MapIndex(Chapter chapter) {
        // Blueprints participate in drawing and picking only. BQ owns the chapter's quest counts.
        research = chapter.research;
        int extra = research == null ? 0 : research.nodes.size();
        nodes = chapter.nodes.values()
            .toArray(new Node[chapter.nodes.size() + extra]);
        wires = (research == null ? chapter.edges : research.edges).toArray(new Wire[0]);
        if (research != null) {
            int next = chapter.nodes.size();
            for (Node node : research.nodes.values()) {
                nodes[next++] = node;
            }
        }
        Bounds[] boxes = new Bounds[nodes.length];
        for (int i = 0; i < nodes.length; i++) {
            Node n = nodes[i];
            // Allow for badges, shadows and progress bars extending outside the node.
            double w = n.w * .7, h = n.h * .7;
            boxes[i] = new Bounds(i, n.x - w, n.y - h, n.x + w, n.y + h);
        }
        tasks = Bounds.build(boxes, 0, boxes.length);
        for (Bounds box : boxes) {
            if (tasks.overlapsEarlier(box)) {
                overlap.set(box.index);
            }
        }
        boxes = new Bounds[wires.length];
        for (int i = 0; i < wires.length; i++) {
            Wire edge = wires[i];
            boxes[i] = new Bounds(i, edge.minX, edge.minY, edge.maxX, edge.maxY);
        }
        edges = Bounds.build(boxes, 0, boxes.length);
    }

    Node hit(double x, double y) {
        if (tasks == null) {
            return null;
        }
        hits.clear();
        tasks.find(x, y, x, y, hits);
        for (int i = hits.length() - 1; i >= 0; i = hits.previousSetBit(i - 1)) {
            if (nodes[i].contains(x, y)) {
                return nodes[i];
            }
        }
        return null;
    }

    BitSet candidates(int dx, int dy) {
        if (tasks == null || dx == 0 && dy == 0) {
            return visible;
        }
        dragged.clear();
        tasks.find(left - dx, top - dy, right - dx, bottom - dy, dragged);
        dragged.or(visible);
        return dragged;
    }

    void view(Camera c) {
        double w = (c.width / 2 + 8) / c.zoom;
        double h = (c.height / 2 + 8) / c.zoom;
        if (left == c.x - w && right == c.x + w && top == c.y - h && bottom == c.y + h) {
            return;
        }
        left = c.x - w;
        right = c.x + w;
        top = c.y - h;
        bottom = c.y + h;
        visible.clear();
        lines.clear();
        if (tasks != null) {
            tasks.find(left, top, right, bottom, visible);
        }
        if (edges != null) {
            edges.find(left, top, right, bottom, lines);
        }
    }

    private static final class Bounds {

        private static final Comparator<Bounds> X = Comparator.comparingDouble(b -> b.left + b.right);
        private static final Comparator<Bounds> Y = Comparator.comparingDouble(b -> b.top + b.bottom);
        final int index;
        final double left, top, right, bottom;
        Bounds first, second;

        Bounds(int index, double left, double top, double right, double bottom) {
            this.index = index;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        static Bounds build(Bounds[] boxes, int start, int end) {
            if (start == end) {
                return null;
            }
            Bounds box = boxes[start];
            if (end == start + 1) {
                return box;
            }
            double l = box.left, t = box.top, r = box.right, b = box.bottom;
            for (int i = start + 1; i < end; i++) {
                l = Math.min(l, boxes[i].left);
                t = Math.min(t, boxes[i].top);
                r = Math.max(r, boxes[i].right);
                b = Math.max(b, boxes[i].bottom);
            }
            Arrays.sort(boxes, start, end, r - l > b - t ? X : Y);
            int mid = (start + end) >>> 1;
            Bounds parent = new Bounds(-1, l, t, r, b);
            parent.first = build(boxes, start, mid);
            parent.second = build(boxes, mid, end);
            return parent;
        }

        private boolean overlapsEarlier(Bounds box) {
            if (box.right < left || box.left > right || box.bottom < top || box.top > bottom) {
                return false;
            }
            if (index >= 0) {
                return index < box.index;
            }
            return first.overlapsEarlier(box) || second.overlapsEarlier(box);
        }

        void find(double l, double t, double r, double b, BitSet results) {
            if (r < left || l > right || b < top || t > bottom) {
                return;
            }
            if (index >= 0) {
                results.set(index);
                return;
            }
            first.find(l, t, r, b, results);
            second.find(l, t, r, b, results);
        }
    }
}
