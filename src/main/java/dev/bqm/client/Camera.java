package dev.bqm.client;

final class Camera {

    static final class Pose {

        double x, y, zoom;
        boolean route;
        int viewWidth, viewHeight;

        Pose(double x, double y, double zoom) {
            this.x = x;
            this.y = y;
            this.zoom = zoom;
        }
    }

    double cx, cy, width, height;
    double x, y, zoom = 1;
    private double tx, ty, target = 1;
    private double low, high;
    private long last;

    Camera(double low, double high) {
        this.low = low;
        this.high = high;
    }

    void resize(int left, int top, int w, int h) {
        cx = left + w / 2.0;
        cy = top + h / 2.0;
        width = w;
        height = h;
    }

    void aim(double x, double y, double scale) {
        tx = x;
        ty = y;
        target = Math.max(low, Math.min(high, scale));
    }

    void fit(double left, double top, double right, double bottom) {
        double sx = (width - 36) / Math.max(1, right - left);
        double sy = (height - 42) / Math.max(1, bottom - top);
        aim((left + right) / 2, (top + bottom) / 2, Math.min(2, Math.min(sx, sy)));
    }

    void pan(double dx, double dy) {
        tx -= dx / target;
        ty -= dy / target;
    }

    void wheel(int mx, int my, int direction) {
        double next = Math.max(low, Math.min(high, target * Math.pow(1.2, direction)));
        double delta = 1 / target - 1 / next;
        tx += (mx - cx) * delta;
        ty += (my - cy) * delta;
        target = next;
    }

    void tick(boolean animate, double speed) {
        long now = System.nanoTime();
        double amount = animate ? 1 - Math.exp(-speed * (now - last) / 1e9) : 1;
        last = now;
        x += (tx - x) * amount;
        y += (ty - y) * amount;
        // Interpolate reciprocal zoom so the cursor anchor stays fixed during animation.
        zoom = 1 / ((1 - amount) / zoom + amount / target);
    }

    Pose pose(boolean route) {
        Pose pose = new Pose(tx, ty, target);
        pose.route = route;
        pose.viewWidth = (int) width;
        pose.viewHeight = (int) height;
        return pose;
    }

    double screenX(double wx) {
        return cx + (wx - x) * zoom;
    }

    double screenY(double wy) {
        return cy + (wy - y) * zoom;
    }

    double worldX(double sx) {
        return x + (sx - cx) / zoom;
    }

    double worldY(double sy) {
        return y + (sy - cy) / zoom;
    }
}
