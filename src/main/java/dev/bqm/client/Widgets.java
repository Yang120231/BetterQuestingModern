package dev.bqm.client;

import static dev.bqm.client.Paint.*;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

final class Widgets {

    private final GuiButton face = new GuiButton(0, 0, 0, "");
    final List<Hit> hits = new ArrayList<>();
    Theme theme;
    int mx, my, width, height, tooltipX, tooltipY;
    String tooltip;
    ItemStack hovered;

    private static class Hit {

        int x, y, w, h;
        Runnable action;

        boolean contains(int px, int py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    void start(int mx, int my, int width, int height) {
        this.mx = mx;
        this.my = my;
        tooltipX = mx;
        tooltipY = my;
        this.width = width;
        this.height = height;
        theme = Preferences.current.palette();
        hits.clear();
        tooltip = null;
        hovered = null;
    }

    void modal() {
        modal(true);
    }

    void modal(boolean shade) {
        hits.clear();
        tooltip = null;
        hovered = null;
        // Map items write depth even though the 2D panel itself ignores it.
        GL11.glDepthMask(true);
        GL11.glClearDepth(1);
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        if (shade) {
            box(0, 0, width, height, 0x95060a12);
        }
    }

    void panel(int x, int y, int w, int h) {
        chromePanel(x, y, w, h, theme);
        box(x + 1, y + 1, w - 2, h - 2, alpha(theme.panel, Preferences.current.panelOpacity));
        paper(x + 1, y + 1, w - 2, h - 2);
    }

    void placeTooltipOutside(int left, int top, int right) {
        String[] lines = tooltip.split("\n");
        int length = 0;
        for (String line : lines) {
            length = Math.max(length, MC.fontRenderer.getStringWidth(line));
        }
        // GuiScreen positions the first line 12 pixels right and 12 pixels above the anchor.
        if (mx >= width / 2 && right + length + 14 <= width) {
            tooltipX = right - 4;
        } else if (mx < width / 2 && left >= length + 14) {
            tooltipX = left - length - 20;
        } else {
            tooltipY = Math.max(17, top - lines.length * 10 + 3);
        }
    }

    void icon(int x, int y, int w, int h, int symbol, int size, String tip, boolean active, Runnable action) {
        boolean hot = hit(x, y, w, h, action);
        if (hot || active) {
            box(x, y, w, h, hot ? 0x28ffffff : 0x35ffc248);
        }
        symbol(symbol, x + (w - size) / 2.0, y + (h - size) / 2.0, size);
        if (hot) {
            tooltip = tip;
        }
    }

    boolean hit(int x, int y, int w, int h, Runnable action) {
        Hit hit = new Hit();
        hit.x = x;
        hit.y = y;
        hit.w = w;
        hit.h = h;
        hit.action = action;
        hits.add(hit);
        return hit.contains(mx, my);
    }

    boolean click(int x, int y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (hit.contains(x, y)) {
                hits.clear();
                hit.action.run();
                return true;
            }
        }
        return false;
    }

    void button(int x, int y, int w, String label, Runnable action) {
        button(x, y, w, label, label, false, action);
    }

    void button(int x, int y, int w, String label, String tip, boolean selected, Runnable action) {
        button(x, y, w, 17, label, tip, selected, action);
    }

    void button(int x, int y, int w, int h, String label, Runnable action) {
        button(x, y, w, h, label, label, false, action);
    }

    void button(int x, int y, int w, int h, String label, String tip, boolean selected, Runnable action) {
        boolean hot = hit(x, y, w, h, action);
        // Vanilla draws two equal halves of a 200 x 20 sprite. Scale only the face, keeping text crisp.
        int sourceWidth = Math.min(200, (w + 1) & ~1);
        face.width = sourceWidth;
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0);
        GL11.glScalef((float) w / sourceWidth, h / 20f, 1);
        face.drawButton(MC, hot ? 0 : -1, 0);
        GL11.glPopMatrix();
        int color = hot ? 0xffffffa0 : theme.text;
        center(label, x + 1, y + Math.max(2, (h - 8) / 2), w - 2, selected ? theme.accent : color);
        if (hot && (!tip.equals(label) || Paint.width(label) > w - 2)) {
            tooltip = tip;
        }
    }

    void scroll(int x, int y, int h, int offset, int total, int visible) {
        if (total > visible) {
            int size = Math.max(8, h * visible / total);
            chromeInset(x, y, 7, h, theme);
            int top = y + (h - size) * offset / (total - visible);
            box(x + 1, top, 5, size, theme.accent);
        }
    }
}
