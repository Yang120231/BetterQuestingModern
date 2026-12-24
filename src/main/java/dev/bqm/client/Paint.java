package dev.bqm.client;

import static org.lwjgl.opengl.GL11.*;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL12;

import dev.bqm.Modern;

final class Paint {

    static final Minecraft MC = Minecraft.getMinecraft();
    static final ResourceLocation GOLD = new ResourceLocation(Modern.ID, "textures/shapes/diamond/gold.png");
    private static final ResourceLocation PAPER = new ResourceLocation(Modern.ID, "textures/gui/paper.png");
    private static final ResourceLocation ATLAS = new ResourceLocation(Modern.ID, "textures/gui/expedition.png");
    static final int BRAND = 0, BOOK = 1, PLAN = 2, LAB = 3, PIN = 4, FIXED = 5, TRACK = 6, REWARD = 7;
    static final int INFO = 8, SEARCH = 9, PLUS = 11, FIT = 12, MINUS = 13, SETTINGS = 14;
    static final int TICK = 288, CROSS = 289, ARROW = 290, MERIT = 291, RESEARCH = 292;
    static final ResourceLocation DEPENDENCY_TEXTURE = new ResourceLocation(Modern.ID, "textures/gui/dependency.png");
    private static final ResourceLocation LOCK_TEXTURE = new ResourceLocation(Modern.ID, "textures/gui/lock.png");
    static final ResourceLocation QUEST_STATUS_TEXTURE = new ResourceLocation(
        Modern.ID,
        "textures/gui/quest_status.png");
    private static final RenderItem ITEMS = new RenderItem();

    private Paint() {}

    static String tr(String key, Object... args) {
        return I18n.format("bqm." + key, args);
    }

    static void begin() {
        glPushAttrib(GL_ALL_ATTRIB_BITS);
        glPushMatrix();
        glDisable(GL_LIGHTING);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_CULL_FACE);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glEnable(GL_TEXTURE_2D);
        tint(-1);
    }

    static void end() {
        glPopMatrix();
        glPopAttrib();
    }

    static void clip(int x, int y, int w, int h, int width, int height) {
        glPushAttrib(GL_SCISSOR_BIT);
        glEnable(GL_SCISSOR_TEST);
        glScissor(
            x * MC.displayWidth / width,
            (height - y - h) * MC.displayHeight / height,
            Math.max(0, w * MC.displayWidth / width),
            Math.max(0, h * MC.displayHeight / height));
    }

    static void unclip() {
        glPopAttrib();
    }

    static void tint(int color) {
        glColor4ub((byte) (color >>> 16), (byte) (color >>> 8), (byte) color, (byte) (color >>> 24));
    }

    static int alpha(int color, float opacity) {
        return color & 0xffffff | (int) (255 * Math.min(1, Math.max(0, opacity))) << 24;
    }

    static int mix(int first, int second, float amount) {
        float value = Math.min(1, Math.max(0, amount));
        int a = Math.round((first >>> 24) * (1 - value) + (second >>> 24) * value);
        int r = Math.round(((first >>> 16) & 0xff) * (1 - value) + ((second >>> 16) & 0xff) * value);
        int g = Math.round(((first >>> 8) & 0xff) * (1 - value) + ((second >>> 8) & 0xff) * value);
        int b = Math.round((first & 0xff) * (1 - value) + (second & 0xff) * value);
        return a << 24 | r << 16 | g << 8 | b;
    }

    static void box(int x, int y, int w, int h, int color) {
        if (w > 0 && h > 0) {
            Gui.drawRect(x, y, x + w, y + h, color);
        }
    }

    static void square(double x, double y, double radius, int color) {
        glDisable(GL_TEXTURE_2D);
        glEnable(GL_BLEND);
        tint(color);
        glBegin(GL_QUADS);
        glVertex2d(x - radius, y - radius);
        glVertex2d(x + radius, y - radius);
        glVertex2d(x + radius, y + radius);
        glVertex2d(x - radius, y + radius);
        glEnd();
        glEnable(GL_TEXTURE_2D);
        tint(-1);
    }

    static void paper(int x, int y, int w, int h) {
        glPushAttrib(GL_COLOR_BUFFER_BIT);
        glDisable(GL_ALPHA_TEST);
        tile(PAPER, x, y, w, h, 32, 32, 0xe0ffffff);
        glPopAttrib();
    }

    static void backdrop(int width, int height, Theme theme) {
        float opacity = Preferences.current.backgroundOpacity();
        if (opacity == 0) {
            return;
        }
        glPushAttrib(GL_COLOR_BUFFER_BIT);
        glDisable(GL_ALPHA_TEST);
        box(0, 0, width, height, alpha(theme.background, opacity));
        tile(PAPER, 0, 0, width, height, 32, 32, alpha(-1, opacity * .88f / .64f));
        glPopAttrib();
    }

    static void frame(int x, int y, int w, int h, int color) {
        box(x, y, w, 1, color);
        box(x, y + h - 1, w, 1, color);
        box(x, y, 1, h, color);
        box(x + w - 1, y, 1, h, color);
    }

    static void tile(ResourceLocation image, int x, int y, int w, int h, int tileWidth, int tileHeight, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        glEnable(GL_TEXTURE_2D);
        glEnable(GL_BLEND);
        MC.getTextureManager()
            .bindTexture(image);
        tint(color);
        glBegin(GL_QUADS);
        for (int top = y; top < y + h; top += tileHeight) {
            int tileH = Math.min(tileHeight, y + h - top);
            for (int left = x; left < x + w; left += tileWidth) {
                int tileW = Math.min(tileWidth, x + w - left);
                float u = tileW / (float) tileWidth;
                float v = tileH / (float) tileHeight;
                glTexCoord2f(0, 0);
                glVertex2d(left, top);
                glTexCoord2f(u, 0);
                glVertex2d(left + tileW, top);
                glTexCoord2f(u, v);
                glVertex2d(left + tileW, top + tileH);
                glTexCoord2f(0, v);
                glVertex2d(left, top + tileH);
            }
        }
        glEnd();
        tint(-1);
    }

    static void chromePanel(int x, int y, int w, int h, Theme theme) {
        box(x + 2, y + 3, w, h, 0x55000000);
        box(x, y, w, h, theme.border);
        box(x + 1, y + 1, w - 2, h - 2, theme.panel);
        box(x + 1, y + 1, w - 2, 1, mix(theme.panel, theme.text, .10f));
        box(x + 1, y + 2, 1, h - 4, mix(theme.panel, theme.text, .06f));
        box(x + 1, y + h - 2, w - 2, 1, mix(theme.background, theme.border, .72f));
        box(x + 2, y + h - 1, w - 4, 1, theme.background);
    }

    static void chromeStrip(int x, int y, int w, int h, Theme theme) {
        box(x, y, w, h, theme.panel);
        box(x, y, w, 1, mix(theme.panel, theme.text, .08f));
        box(x, y + 1, 1, h - 2, mix(theme.panel, theme.text, .04f));
        box(x, y + h - 1, w, 1, mix(theme.background, theme.border, .72f));
    }

    static void chromeInset(int x, int y, int w, int h, Theme theme) {
        if (w <= 0 || h <= 0) {
            return;
        }
        box(x, y, w, h, mix(theme.background, theme.border, .74f));
        box(x + 1, y + 1, w - 2, h - 2, theme.inset);
        if (w > 2 && h > 2) {
            box(x + 1, y + 1, w - 2, 1, mix(theme.inset, theme.text, .08f));
            box(x + 1, y + h - 2, w - 2, 1, mix(theme.background, theme.inset, .45f));
        }
    }

    static void chromeRow(int x, int y, int w, int h, Theme theme, boolean hot, int accent) {
        int face = hot ? mix(accent, theme.inset, .78f) : theme.inset;
        int border = hot ? mix(accent, theme.border, .35f) : mix(theme.background, theme.border, .74f);
        box(x, y, w, h, border);
        box(x + 1, y + 1, w - 2, h - 2, face);
        box(x + 1, y + 1, w - 2, 1, hot ? mix(accent, theme.text, .18f) : mix(face, theme.text, .07f));
        box(x + 1, y + h - 2, w - 2, 1, mix(theme.background, face, .5f));
        if (hot) {
            box(x, y, 2, h, accent);
        }
    }

    static void chromeSlot(int x, int y, int size, Theme theme) {
        box(x + 1, y + 2, size, size, 0x55000000);
        box(x, y, size, size, mix(theme.background, theme.border, .55f));
        box(x + 1, y + 1, size - 2, size - 2, mix(theme.background, 0xff000000, .22f));
        box(x + 1, y + 1, size - 2, 1, mix(theme.border, theme.text, .20f));
        box(x + 1, y + size - 2, size - 2, 1, theme.background);
    }

    static int width(String text) {
        return (int) Math.ceil(MC.fontRenderer.getStringWidth(text) * Preferences.current.fontScale);
    }

    static void text(String text, int x, int y, int max, int color) {
        label(text, x, y, max, color, Preferences.current.fontScale);
    }

    static void label(String text, int x, int y, int max, int color, float scale) {
        if (max < 1 || text.isEmpty()) {
            return;
        }
        FontRenderer font = MC.fontRenderer;
        int limit = (int) (max / scale);
        if (font.getStringWidth(text) > limit) {
            text = font.trimStringToWidth(text, Math.max(0, limit - 6)) + "..";
        }
        glPushMatrix();
        glTranslatef(x, y, 0);
        glScalef(scale, scale, 1);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        font.drawStringWithShadow(text, 0, 0, color);
        glPopMatrix();
        tint(-1);
    }

    static void center(String s, int x, int y, int w, int color) {
        text(s, x + Math.max(0, (w - width(s)) / 2), y, w, color);
    }

    static void image(ResourceLocation image, double x, double y, double w, double h, int color) {
        sprite(image, 0, 0, 1, 1, 1, 1, x, y, w, h, color);
    }

    static void sprite(ResourceLocation image, int u, int v, int sourceWidth, int sourceHeight, int textureWidth,
        int textureHeight, double x, double y, double w, double h, int color) {
        glEnable(GL_TEXTURE_2D);
        glEnable(GL_BLEND);
        MC.getTextureManager()
            .bindTexture(image);
        tint(color);
        glBegin(GL_QUADS);
        glTexCoord2f(u / (float) textureWidth, v / (float) textureHeight);
        glVertex2d(x, y);
        glTexCoord2f((u + sourceWidth) / (float) textureWidth, v / (float) textureHeight);
        glVertex2d(x + w, y);
        glTexCoord2f((u + sourceWidth) / (float) textureWidth, (v + sourceHeight) / (float) textureHeight);
        glVertex2d(x + w, y + h);
        glTexCoord2f(u / (float) textureWidth, (v + sourceHeight) / (float) textureHeight);
        glVertex2d(x, y + h);
        glEnd();
        tint(-1);
    }

    static void lockBadge(double right, double bottom, double nodeWidth) {
        double size = nodeWidth * .25;
        if (size < 5) {
            return;
        }
        image(LOCK_TEXTURE, right - size, bottom - size, size, size, -1);
    }

    static void pendingBadge(double x, double y, double size) {
        image(QUEST_STATUS_TEXTURE, x, y, size, size, -1);
    }

    static void symbol(int index, double x, double y, double size) {
        emblem(index, x, y, size, -1);
    }

    private static void emblem(int index, double x, double y, double size, int color) {
        int u = index % 16, v = index / 16;
        double shadow = Math.min(1, size / 12);
        sprite(ATLAS, u, v, 1, 1, 16, 19, x + shadow, y + shadow, size, size, 0x77000000);
        sprite(ATLAS, u, v, 1, 1, 16, 19, x, y, size, size, color);
    }

    static void questIcon(QuestModel.Node node, double x, double y, double size, int color) {
        questIcon(node, x, y, size, color, true);
    }

    static void questIcon(QuestModel.Node node, double x, double y, double size, int color, boolean overlay) {
        if (node.texture != null) {
            image(node.texture, x, y, size, size, color);
        } else if (node.sprite >= 0) {
            emblem(node.sprite, x, y, size, color);
        } else {
            item(node.icon, x, y, size, overlay);
        }
    }

    static void item(ItemStack item, double x, double y, double size) {
        item(item, x, y, size, true);
    }

    private static void item(ItemStack item, double x, double y, double size, boolean overlay) {
        if (item == null || size < 5 && overlay) {
            return;
        }
        float lightX = OpenGlHelper.lastBrightnessX;
        float lightY = OpenGlHelper.lastBrightnessY;
        glPushAttrib(GL_ALL_ATTRIB_BITS);
        glPushMatrix();
        try {
            glPushMatrix();
            glLoadIdentity();
            RenderHelper.enableGUIStandardItemLighting();
            glPopMatrix();
            OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            glEnable(GL_TEXTURE_2D);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            glEnable(GL12.GL_RESCALE_NORMAL);
            glTranslated(x, y, 0);
            glScaled(size / 16, size / 16, 1);
            tint(-1);
            glEnable(GL_ALPHA_TEST);
            glAlphaFunc(GL_GREATER, .1f);
            glDepthMask(true);
            glEnable(GL_DEPTH_TEST);
            glDepthFunc(GL_LEQUAL);
            ITEMS.renderItemAndEffectIntoGUI(MC.fontRenderer, MC.getTextureManager(), item, 0, 0);
            if (overlay) {
                ITEMS.renderItemOverlayIntoGUI(MC.fontRenderer, MC.getTextureManager(), item, 0, 0);
            }
        } finally {
            OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            glPopMatrix();
            glPopAttrib();
        }
    }

    static void shapeBackground(Shape shape, double x, double y, double w, double h, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        sprite(shape.backgroundTexture, 0, 0, 128, 128, 128, 128, x - w, y - h, w * 2, h * 2, color);
    }

    static void shapeOutline(Shape shape, double x, double y, double w, double h, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        sprite(shape.outlineTexture, 0, 0, 128, 128, 128, 128, x - w, y - h, w * 2, h * 2, color);
    }

    static void beginBatch(ResourceLocation texture) {
        glEnable(GL_TEXTURE_2D);
        glEnable(GL_BLEND);
        MC.getTextureManager()
            .bindTexture(texture);
        Tessellator.instance.startDrawingQuads();
    }

    static void endBatch() {
        Tessellator.instance.draw();
        tint(-1);
    }

    static void quad(double x, double y, double w, double h, int color, double u, double v, double right,
        double bottom) {
        var batch = Tessellator.instance;
        batch.setColorRGBA_I(color, color >>> 24);
        batch.addVertexWithUV(x - w, y - h, 0, u, v);
        batch.addVertexWithUV(x + w, y - h, 0, right, v);
        batch.addVertexWithUV(x + w, y + h, 0, right, bottom);
        batch.addVertexWithUV(x - w, y + h, 0, u, bottom);
    }
}
