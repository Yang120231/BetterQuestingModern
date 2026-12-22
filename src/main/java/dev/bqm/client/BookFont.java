package dev.bqm.client;

import static org.lwjgl.opengl.GL11.*;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import net.minecraft.util.ResourceLocation;

import com.google.gson.Gson;

import dev.bqm.Modern;

/** Bitmap type from the handbook with Minecraft fallback for unsupported text. */
final class BookFont {

    private static final ResourceLocation FONT = new ResourceLocation(Modern.ID, "textures/gui/font.png");
    private static final BookFont METRICS = load();
    private static final int COLUMNS = 40;
    private static final int ROWS = METRICS == null ? 0 : (METRICS.glyphs.length() + COLUMNS - 1) / COLUMNS;

    private String glyphs;
    private int[] widths;

    private static BookFont load() {
        try (var stream = BookFont.class.getResourceAsStream("/assets/" + Modern.ID + "/textures/gui/font.json")) {
            if (stream != null) {
                return new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), BookFont.class);
            }
        } catch (IOException | RuntimeException e) {
            Modern.LOG.warn("Cannot read handbook font metrics", e);
        }
        return null;
    }

    private static int advance(String text) {
        if (METRICS == null) {
            return -1;
        }
        int units = 0;
        for (int i = 0; i < text.length(); i++) {
            int index = METRICS.glyphs.indexOf(text.charAt(i));
            if (index < 0) {
                return -1;
            }
            units += METRICS.widths[index];
        }
        return units;
    }

    static int width(String text, float size) {
        int units = advance(text);
        if (units < 0) {
            return (int) Math.ceil(Paint.width(text) * size / 8);
        }
        return (int) Math.ceil(units * size * Preferences.current.fontScale / 16);
    }

    static void draw(String text, int x, int y, int limit, int color, float size) {
        float scale = size * Preferences.current.fontScale / 16;
        int units = advance(text);
        if (units < 0 || units * scale > limit) {
            Paint.label(text, x, y, limit, color, scale * 2);
            return;
        }
        glEnable(GL_TEXTURE_2D);
        glEnable(GL_BLEND);
        Paint.MC.getTextureManager()
            .bindTexture(FONT);
        glBegin(GL_QUADS);
        render(text, x + .75f, y + .75f, scale, 0xb00c0c0c);
        render(text, x, y, scale, color);
        glEnd();
        Paint.tint(-1);
    }

    private static void render(String text, float x, float y, float scale, int color) {
        Paint.tint(color);
        float side = 20 * scale;
        x -= 2 * scale;
        y -= 2 * scale;
        for (int i = 0; i < text.length(); i++) {
            int index = METRICS.glyphs.indexOf(text.charAt(i));
            float u = index % COLUMNS / (float) COLUMNS;
            float v = index / COLUMNS / (float) ROWS;
            glTexCoord2f(u, v);
            glVertex2f(x, y);
            glTexCoord2f(u + 1f / COLUMNS, v);
            glVertex2f(x + side, y);
            glTexCoord2f(u + 1f / COLUMNS, v + 1f / ROWS);
            glVertex2f(x + side, y + side);
            glTexCoord2f(u, v + 1f / ROWS);
            glVertex2f(x, y + side);
            x += METRICS.widths[index] * scale;
        }
    }
}
