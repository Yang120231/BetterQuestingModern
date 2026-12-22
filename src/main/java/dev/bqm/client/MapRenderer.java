package dev.bqm.client;

import static dev.bqm.client.Paint.*;
import static org.lwjgl.opengl.GL11.*;

import java.util.Set;
import java.util.UUID;

import dev.bqm.client.QuestModel.Chapter;
import dev.bqm.client.QuestModel.Node;
import dev.bqm.client.QuestModel.State;

final class MapRenderer {

    final Camera camera = new Camera(Preferences.current.minZoom, Preferences.current.maxZoom);
    int dx, dy;
    Decoration moving;

    Node hit(Chapter chapter, int mx, int my) {
        double x = camera.worldX(mx), y = camera.worldY(my);
        Node hit = null;
        for (Node node : chapter.nodes.values()) {
            if (node.contains(x, y)) {
                hit = node;
            }
        }
        return hit;
    }

    void render(Chapter chapter, Theme theme, Set<UUID> selection, Node hover, UUID focus, boolean editing) {
        Camera c = camera;
        float opacity = Preferences.current.backgroundOpacity();
        if (chapter.background != null && chapter.bgSize > 0 && opacity > 0) {
            double size = chapter.bgSize * c.zoom;
            image(chapter.background, c.screenX(0), c.screenY(0), size, size, alpha(-1, opacity * .73f / .64f));
        }
        if (editing && Preferences.current.snap) {
            double grid = 8 * c.zoom;
            while (grid < 8) {
                grid *= 2;
            }
            glDisable(GL_TEXTURE_2D);
            tint(alpha(theme.muted, .48f));
            glBegin(GL_POINTS);
            for (double x = c.screenX(0) % grid; x < c.width + c.cx; x += grid) {
                for (double y = c.screenY(0) % grid; y < c.height + c.cy; y += grid) {
                    glVertex2d(x, y);
                }
            }
            glEnd();
            glEnable(GL_TEXTURE_2D);
            tint(-1);
        }
        for (Decoration art : chapter.art) {
            int x = (int) c.screenX(art.x + (art == moving ? dx : 0));
            int y = (int) c.screenY(art.y + (art == moving ? dy : 0));
            int w = (int) (art.w * c.zoom);
            int h = (int) (art.h * c.zoom);
            if (art.texture != null) {
                image(art.texture, x, y, w, h, art.color);
            } else if (art.kind.equals("TEXT")) {
                label(art.value, x, y, w, art.color, Math.max(.2f, h / 9f));
            } else {
                box(x, y, w, h, alpha(art.color, .16f));
                frame(x, y, w, h, art.color);
                text(art.value, x + 4, y + 4, w - 8, art.color);
            }
            if (editing) {
                frame(x, y, w, h, alpha(theme.accent, .55f));
            }
        }
        glShadeModel(GL_SMOOTH);
        double phase = Preferences.current.animate ? System.currentTimeMillis() % 768 / 768.0 : 0;
        if (chapter.route != null) {
            chapter.route.draw(c, theme, hover, phase);
        }
        for (Wire edge : chapter.edges) {
            edge.draw(c, theme, hover, phase);
        }
        glShadeModel(GL_FLAT);
        glEnable(GL_TEXTURE_2D);
        tint(-1);
        for (Node node : chapter.nodes.values()) {
            boolean selected = selection.contains(node.id);
            boolean drag = selected && moving == null;
            double x = c.screenX(node.x + (drag ? dx : 0));
            double y = c.screenY(node.y + (drag ? dy : 0));
            double w = node.w * c.zoom / 2, h = node.h * c.zoom / 2;
            if (Math.abs(x - c.cx) > c.width / 2 + w + 48 || Math.abs(y - c.cy) > c.height / 2 + h + 16) {
                continue;
            }
            drawNode(node, theme, x, y, w, h, selected || node.id.equals(focus), node == hover);
        }
    }

    private void drawNode(Node n, Theme t, double x, double y, double w, double h, boolean selected, boolean hot) {
        boolean locked = n.state == State.LOCKED;
        double side = Math.min(w, h);
        if (selected) {
            corners(x, y, w, h, selected ? t.accent : 0xffefefef);
        }
        fill(n.shape, x, y + Math.min(1, side / 10), w, h, 0x77000000);
        int tint = locked && !hot ? 0xffadadad : -1;
        shapeBackground(n.shape, x, y, w, h, tint);
        int edge = hot ? 0xffffffbe : t.color(n.state);
        if (locked && !hot) {
            edge = mix(edge, 0xff000000, .21f);
        }
        if (n.milestone && n.shape == Shape.DIAMOND && !n.complete()) {
            image(GOLD, x - w, y - h, w * 2, h * 2, tint);
        } else {
            shapeOutline(n.shape, x, y, w, h, edge);
        }
        if (side < 2) {
            return;
        }
        int iconColor = locked && !hot ? 0xffdcdcdc : -1;
        double size = side * (n.shape == Shape.DIAMOND ? 1.04 : n.shape == Shape.HEX ? 1.28 : 1.42);
        if (hot) {
            fill(n.shape, x, y, w, h, 0x31ffffff);
        }
        questIcon(n, x - size / 2, y - size / 2, size, iconColor, false);
        if (side < 5) {
            return;
        }
        double badge = Math.min(16, Math.max(6, side * .69));
        double bx = x + w - badge * .76;
        double by = y - h - badge * .18;
        if (n.hidden) {
            symbol(CROSS, x - w - badge * .2, by, badge);
        }
        if (n.state == State.PENDING || n.pendingRewards) {
            pendingBadge(bx, by, badge);
        } else if (Preferences.session.tracked.contains(n.id)) {
            symbol(TRACK, bx, by, badge);
        } else if (n.complete()) {
            symbol(TICK, bx, by, badge);
        } else if (locked) {
            lockBadge(x + w, y + h, w * 2);
        } else if (n.cross && n.sprite < 0) {
            symbol(ARROW, bx, by, badge);
        }
        if (n.count > 1 && n.done > 0 && !n.complete()) {
            int px = (int) (x - w * .55), py = (int) (y + h) - 2, pw = (int) (w * 1.1);
            chromeInset(px, py, pw, 3, t);
            box(px + 1, py + 1, (pw - 2) * n.done / n.count, 1, t.accent);
        }
    }

    private void corners(double x, double y, double w, double h, int color) {
        int gap = Math.max(2, (int) Math.round(w * .15));
        int length = Math.max(3, (int) Math.round(w * .42));
        int stroke = Math.max(1, (int) Math.round(w * .12));
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                int cx = (int) Math.round(x + sx * (w + gap));
                int cy = (int) Math.round(y + sy * (h + gap));
                box(cx - (sx > 0 ? length : 0), cy - (sy > 0 ? stroke : 0), length, stroke, color);
                box(cx - (sx > 0 ? stroke : 0), cy - (sy > 0 ? length : 0), stroke, length, color);
            }
        }
    }
}
