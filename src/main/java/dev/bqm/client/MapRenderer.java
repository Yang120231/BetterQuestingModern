package dev.bqm.client;

import static dev.bqm.client.Paint.*;
import static org.lwjgl.opengl.GL11.*;

import java.util.BitSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.IIcon;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import dev.bqm.client.QuestModel.Chapter;
import dev.bqm.client.QuestModel.Node;
import dev.bqm.client.QuestModel.State;

final class MapRenderer {

    final Camera camera = new Camera(Preferences.current.minZoom, Preferences.current.maxZoom);
    int dx, dy;
    Decoration moving;
    private final BitSet flat = new BitSet();
    private IIcon[] sprites = new IIcon[0];
    private int[] colors = new int[0];

    Node hit(Chapter chapter, int mx, int my) {
        return chapter.index()
            .hit(camera.worldX(mx), camera.worldY(my));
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
        MapIndex index = chapter.index();
        index.view(c);
        double phase = Preferences.current.animate ? System.currentTimeMillis() % 768 / 768.0 : 0;
        if (chapter.route != null || !index.lines.isEmpty()) {
            beginBatch(DEPENDENCY_TEXTURE);
            try {
                if (chapter.route != null) {
                    chapter.route.draw(c, theme, hover, phase);
                }
                for (int i = index.lines.nextSetBit(0); i >= 0; i = index.lines.nextSetBit(i + 1)) {
                    index.wires[i].draw(c, theme, hover, phase);
                }
            } finally {
                endBatch();
            }
        }

        if (chapter.route != null) {
            chapter.route.drawJoints(c);
        }

        boolean dragging = moving == null && (dx != 0 || dy != 0) && !selection.isEmpty();
        BitSet candidates = dragging ? index.candidates(dx, dy) : index.visible;
        int first = -1;
        for (int i = candidates.nextSetBit(0); i >= 0; i = candidates.nextSetBit(i + 1)) {
            Node node = index.nodes[i];
            boolean inSelection = !node.blueprint && selection.contains(node.id);
            boolean selected = inSelection || focus != null && focus.equals(node.id);
            boolean drag = dragging && inSelection;
            double x = c.screenX(node.x + (drag ? dx : 0));
            double y = c.screenY(node.y + (drag ? dy : 0));
            double w = node.w * c.zoom / 2, h = node.h * c.zoom / 2;
            if (!drag && !index.visible.get(i)) {
                continue;
            }
            if (first >= 0 && (selected || index.overlap.get(i))) {
                finishNodes(index, first, i, theme, hover);
                first = -1;
            }
            if (drag && (Math.abs(x - c.cx) > c.width / 2 + w * 1.4 + 8
                || Math.abs(y - c.cy) > c.height / 2 + h * 1.4 + 8)) {
                continue;
            }
            if (selected) {
                corners(x, y, w, h, theme.accent);
            }
            if (first < 0) {
                ShapeAtlas.begin();
                first = i;
            }
            background(node, theme, x, y, w, h, node == hover);
            if (selected) {
                endBatch();
                details(node, theme, x, y, w, h, node == hover, false);
                first = -1;
            }
        }
        if (first >= 0) {
            finishNodes(index, first, index.nodes.length, theme, hover);
        }
    }

    private void finishNodes(MapIndex index, int first, int end, Theme theme, Node hover) {
        endBatch();
        flat.clear();
        if (sprites.length < index.nodes.length) {
            sprites = new IIcon[index.nodes.length];
            colors = new int[index.nodes.length];
        }
        // Consult mod hooks before starting the shared Tessellator.
        for (int i = first; i >= 0 && i < end; i = index.visible.nextSetBit(i + 1)) {
            Node node = index.nodes[i];
            if (node.texture != null || node.sprite >= 0
                || node.icon == null
                || node != hover && Math.min(node.w, node.h) * camera.zoom < 8) {
                continue;
            }
            resolveFlatItem(node);
            if (node.flatItem != null) {
                sprites[i] = node.flatItem;
                colors[i] = node.flatItemColor;
                flat.set(i);
            }
        }
        if (!flat.isEmpty()) {
            drawItems(index);
        }
        for (int i = first; i >= 0 && i < end; i = index.visible.nextSetBit(i + 1)) {
            Node node = index.nodes[i];
            details(
                node,
                theme,
                camera.screenX(node.x),
                camera.screenY(node.y),
                node.w * camera.zoom / 2,
                node.h * camera.zoom / 2,
                node == hover,
                flat.get(i));
        }
    }

    private void drawItems(MapIndex index) {
        glPushAttrib(GL_COLOR_BUFFER_BIT | GL_ENABLE_BIT);
        glEnable(GL_ALPHA_TEST);
        glAlphaFunc(GL_GREATER, .1f);
        beginBatch(TextureMap.locationItemsTexture);
        try {
            for (int i = flat.nextSetBit(0); i >= 0; i = flat.nextSetBit(i + 1)) {
                Node node = index.nodes[i];
                double half = iconSize(node, Math.min(node.w, node.h) * camera.zoom / 2) / 2;
                IIcon sprite = sprites[i];
                Paint.quad(
                    camera.screenX(node.x),
                    camera.screenY(node.y),
                    half,
                    half,
                    colors[i] | 0xff000000,
                    sprite.getMinU(),
                    sprite.getMinV(),
                    sprite.getMaxU(),
                    sprite.getMaxV());
            }
        } finally {
            endBatch();
            glPopAttrib();
        }
    }

    private static void resolveFlatItem(Node node) {
        if (node.flatItemResolved) {
            return;
        }
        node.flatItemResolved = true;
        var stack = node.icon;
        if (stack.getItemSpriteNumber() != 1 || stack.getItem()
            .requiresMultipleRenderPasses()
            || stack.hasEffect(0)
            || MinecraftForgeClient.getItemRenderer(stack, IItemRenderer.ItemRenderType.INVENTORY) != null) {
            return;
        }
        node.flatItem = stack.getIconIndex();
        if (node.flatItem != null) {
            node.flatItemColor = stack.getItem()
                .getColorFromItemStack(stack, 0);
        }
    }

    private static double iconSize(Node node, double side) {
        if (node.blueprint) {
            return side;
        }
        return side * (node.shape == Shape.DIAMOND ? 1.04 : node.shape == Shape.HEX ? 1.28 : 1.42);
    }

    private void background(Node n, Theme t, double x, double y, double w, double h, boolean hot) {
        boolean locked = n.state == State.LOCKED;
        double side = Math.min(w, h);
        if (side >= 4 || hot) {
            ShapeAtlas.layer(n.shape, 0, x, y + Math.min(1, side / 10), w, h, 0x77000000);
        }
        if (n.blueprint) {
            ShapeAtlas.layer(n.shape, 0, x, y, w, h, hot ? t.blueprintHover : t.blueprint);
            ShapeAtlas.layer(n.shape, 0, x, y, w * .92, h * .92, locked ? 0xff152b45 : 0xff183e63);
            ShapeAtlas.layer(n.shape, 2, x, y, w * .83, h * .83, t.color(n.state));
            return;
        }
        int tint = locked && !hot ? 0xffadadad : -1;
        ShapeAtlas.layer(n.shape, 1, x, y, w, h, tint);
        int edge = hot ? 0xffffffbe : t.color(n.state);
        if (locked && !hot) {
            edge = mix(edge, 0xff000000, .21f);
        }
        if (n.milestone && n.shape == Shape.DIAMOND && !n.complete()) {
            ShapeAtlas.layer(n.shape, 3, x, y, w, h, tint);
        } else {
            ShapeAtlas.layer(n.shape, 2, x, y, w, h, edge);
        }
        if (hot) {
            ShapeAtlas.layer(n.shape, 0, x, y, w, h, 0x31ffffff);
        }
    }

    private void details(Node n, Theme t, double x, double y, double w, double h, boolean hot, boolean drawn) {
        double side = Math.min(w, h);
        boolean locked = n.state == State.LOCKED;
        if (side < 4 && !hot) {
            return;
        }
        if (!drawn) {
            int iconColor = locked && !hot ? 0xffdcdcdc : -1;
            double size = iconSize(n, side);
            questIcon(n, x - size / 2, y - size / 2, size, iconColor, false);
        }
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
        } else if (!n.blueprint && Preferences.session.tracked.contains(n.id)) {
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
