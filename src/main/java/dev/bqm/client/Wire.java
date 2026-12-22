package dev.bqm.client;

import dev.bqm.client.QuestModel.Node;

final class Wire {

    final Node from, to;
    private final double[] x, y, nx, ny, distance;
    private final double minX, maxX, minY, maxY;

    Wire(Node from, Node to, Theme.Path style) {
        this.from = from;
        this.to = to;
        minX = Math.min(from.x, to.x);
        minY = Math.min(from.y, to.y);
        maxX = Math.max(from.x, to.x);
        maxY = Math.max(from.y, to.y);
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        boolean horizontal = Math.abs(dx) > Math.abs(dy);
        if (dx == 0 || dy == 0) {
            style = Theme.Path.STRAIGHT;
        }
        int count = style == Theme.Path.STRAIGHT ? 2 : style == Theme.Path.ELBOW ? 4 : 21;
        x = new double[count];
        y = new double[count];
        for (int i = 0; i < count; i++) {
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
        Paint.beginDependency(color);
        Paint.dependencyPair(ax, ay, nx, ny, start);
        Paint.dependencyPair(bx, by, nx, ny, start + (float) (length / (2 * radius)));
        Paint.endDependency();
    }

    private static int wireColor(Theme theme, Node from, Node to, Node focus) {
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

    void draw(Camera cam, Theme theme, Node focus, double phase) {
        if (cam.screenX(maxX) < cam.cx - cam.width / 2 || cam.screenX(minX) > cam.cx + cam.width / 2
            || cam.screenY(maxY) < cam.cy - cam.height / 2
            || cam.screenY(minY) > cam.cy + cam.height / 2) {
            return;
        }
        double r = radius(cam);
        double start = focus == from || focus == to ? -phase : 0;
        double repeats = cam.zoom / (2 * r);
        // Draw through the centers. The opaque node backgrounds cover the ends of the strip.
        Paint.beginDependency(wireColor(theme, from, to, focus));
        for (int i = 0; i < x.length; i++) {
            float u = (float) (start + distance[i] * repeats);
            Paint.dependencyPair(cam.screenX(x[i]), cam.screenY(y[i]), nx[i] * r, ny[i] * r, u);
        }
        Paint.endDependency();
    }
}
