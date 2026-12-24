package dev.bqm.client;

import net.minecraft.client.renderer.Tessellator;

import dev.bqm.client.QuestModel.Node;

final class Wire {

    final Node from, to;
    private final double[] x, y, nx, ny, distance;
    private final boolean overview, hoverOnly;
    final double minX, maxX, minY, maxY;

    Wire(Node from, Node to, Theme.Path style) {
        this(from, to, style, false, null);
    }

    static Wire overview(Node from, Node to, int[] bends) {
        return new Wire(from, to, Theme.Path.STRAIGHT, true, bends);
    }

    static Wire research(Node from, Node to, int[] bends) {
        return new Wire(from, to, Theme.Path.STRAIGHT, false, bends);
    }

    private Wire(Node from, Node to, Theme.Path style, boolean overview, int[] bends) {
        this.from = from;
        this.to = to;
        this.overview = overview;
        hoverOnly = bends != null;
        double left = Math.min(from.x, to.x);
        double top = Math.min(from.y, to.y);
        double right = Math.max(from.x, to.x);
        double bottom = Math.max(from.y, to.y);
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        boolean horizontal = Math.abs(dx) > Math.abs(dy);
        if (dx == 0 || dy == 0) {
            style = Theme.Path.STRAIGHT;
        }
        int count = style == Theme.Path.STRAIGHT ? 2 : style == Theme.Path.ELBOW ? 4 : 21;
        if (bends != null) {
            count += bends.length / 2;
        }
        x = new double[count];
        y = new double[count];
        for (int i = 0; i < count; i++) {
            if (bends != null && i > 0 && i < count - 1) {
                x[i] = bends[2 * i - 2];
                y[i] = bends[2 * i - 1];
                left = Math.min(left, x[i]);
                top = Math.min(top, y[i]);
                right = Math.max(right, x[i]);
                bottom = Math.max(bottom, y[i]);
                continue;
            }
            double t = (double) i / (count - 1);
            double a = t;
            double b = t;
            if (style == Theme.Path.ELBOW) {
                a = i == 0 || i == 3 ? t : .5;
                b = i < 2 ? 0 : 1;
            } else if (style == Theme.Path.CURVE) {
                a = t * (1.5 - 1.5 * t + t * t);
                b = t * t * (3 - 2 * t);
            }
            x[i] = from.x + dx * (horizontal ? a : b);
            y[i] = from.y + dy * (horizontal ? b : a);
        }
        minX = left;
        minY = top;
        maxX = right;
        maxY = bottom;
        nx = new double[count];
        ny = new double[count];
        distance = new double[count];
        for (int i = 1; i < count; i++) {
            double length = Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]);
            if (length == 0) {
                continue;
            }
            distance[i] = distance[i - 1] + length;
            nx[i] = (y[i - 1] - y[i]) / length;
            ny[i] = (x[i] - x[i - 1]) / length;
            if (i == 1) {
                nx[0] = nx[i];
                ny[0] = ny[i];
                continue;
            }
            // Adjacent segments share both vertices at the bend, including right-angle elbows.
            double scale = 1 + nx[i - 1] * nx[i] + ny[i - 1] * ny[i];
            nx[i - 1] = (nx[i - 1] + nx[i]) / scale;
            ny[i - 1] = (ny[i - 1] + ny[i]) / scale;
        }
    }

    static double radius(Camera camera) {
        return Math.max(.65, 2.0 * camera.zoom);
    }

    static void segment(double ax, double ay, double bx, double by, double radius, Theme theme, Node from, Node to,
        Node focus, double phase) {
        int color = wireColor(theme, from, to, focus);
        float start = focus == from || focus == to ? (float) -phase : 0;
        double length = Math.hypot(bx - ax, by - ay);
        if (length < .001) {
            return;
        }
        double nx = (ay - by) * radius / length;
        double ny = (bx - ax) * radius / length;
        Tessellator.instance.setColorRGBA_I(color, color >>> 24);
        quad(ax, ay, nx, ny, start, bx, by, nx, ny, start + length / (2 * radius));
    }

    private static void quad(double ax, double ay, double anx, double any, double u, double bx, double by, double bnx,
        double bny, double v) {
        var batch = Tessellator.instance;
        batch.addVertexWithUV(ax + anx, ay + any, 0, u, 0);
        batch.addVertexWithUV(ax - anx, ay - any, 0, u, 1);
        batch.addVertexWithUV(bx - bnx, by - bny, 0, v, 1);
        batch.addVertexWithUV(bx + bnx, by + bny, 0, v, 0);
    }

    private static int wireColor(Theme theme, Node from, Node to, Node focus) {
        if (from.blueprint || to.blueprint) {
            return focus == from || focus == to ? theme.blueprintHover : theme.blueprint;
        }
        if (focus == from) {
            return theme.outgoing;
        }
        if (focus == to) {
            return theme.incoming;
        }
        if (to.complete()) {
            return 0xf764dc64;
        }
        return to.state == QuestModel.State.LOCKED ? 0xe0cca3a3 : 0xffcca3a3;
    }

    boolean visible(Node focus) {
        if (!overview) {
            return true;
        }
        return focus == null ? !hoverOnly : focus == from || focus == to;
    }

    void draw(Camera cam, Theme theme, Node focus, double phase) {
        if (!visible(focus)) {
            return;
        }
        double r = radius(cam);
        if (overview && focus == null && from.y != to.y) {
            r *= .7;
        }
        // Opposite arrows follow opposite normals so both directions stay readable on hover.
        double offset = overview && focus != null && from.parents.contains(to.id) ? r * 1.8 : 0;
        double start = focus == from || focus == to ? -phase : 0;
        double repeats = cam.zoom / (2 * r);
        // Draw through the centers. The opaque node backgrounds cover the ends of the strip.
        int color = wireColor(theme, from, to, focus);
        Tessellator.instance.setColorRGBA_I(color, color >>> 24);
        double ax = cam.screenX(x[0]) + offset * nx[0];
        double ay = cam.screenY(y[0]) + offset * ny[0];
        for (int i = 1; i < x.length; i++) {
            double bx = cam.screenX(x[i]) + offset * nx[i];
            double by = cam.screenY(y[i]) + offset * ny[i];
            quad(
                ax,
                ay,
                nx[i - 1] * r,
                ny[i - 1] * r,
                start + distance[i - 1] * repeats,
                bx,
                by,
                nx[i] * r,
                ny[i] * r,
                start + distance[i] * repeats);
            ax = bx;
            ay = by;
        }
    }
}
