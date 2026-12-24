package dev.bqm.client;

import java.awt.image.BufferedImage;
import java.io.IOException;

import javax.imageio.ImageIO;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

import dev.bqm.Modern;

/** Built by the texture manager on first use and resource pack reload. */
final class ShapeAtlas extends AbstractTexture {

    private static final ResourceLocation ID = new ResourceLocation(Modern.ID, "dynamic/quest_shapes");
    private static final int SIZE = 128;
    private static final int STRIDE = SIZE + 2;
    private static final int WIDTH = 512;
    private static final int HEIGHT = 1024;

    @Override
    public void loadTexture(IResourceManager resources) throws IOException {
        var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        for (Shape shape : Shape.values()) {
            if (shape != Shape.AUTO) {
                int row = shape.ordinal() - 1;
                copy(resources, image, shape.shapeTexture, 0, row);
                copy(resources, image, shape.backgroundTexture, 1, row);
                copy(resources, image, shape.outlineTexture, 2, row);
            }
        }
        copy(resources, image, Paint.GOLD, 0, 6);
        TextureUtil.uploadTextureImageAllocate(getGlTextureId(), image, true, true);
    }

    private static void copy(IResourceManager resources, BufferedImage atlas, ResourceLocation source, int col, int row)
        throws IOException {
        try (var stream = resources.getResource(source)
            .getInputStream()) {
            var tile = ImageIO.read(stream);
            if (tile == null) {
                throw new IOException("Invalid shape " + source);
            }
            // Extend edge texels into the gutter so linear filtering cannot bleed between layers.
            for (int y = -1; y <= SIZE; y++) {
                int sy = Math.max(0, Math.min(SIZE - 1, y)) * tile.getHeight() / SIZE;
                for (int x = -1; x <= SIZE; x++) {
                    int sx = Math.max(0, Math.min(SIZE - 1, x)) * tile.getWidth() / SIZE;
                    atlas.setRGB(col * STRIDE + x + 1, row * STRIDE + y + 1, tile.getRGB(sx, sy));
                }
            }
        }
    }

    static void begin() {
        var textures = Paint.MC.getTextureManager();
        if (textures.getTexture(ID) == null) {
            textures.loadTexture(ID, new ShapeAtlas());
        }
        Paint.beginBatch(ID);
    }

    static void layer(Shape shape, int layer, double x, double y, double w, double h, int color) {
        int row = shape == Shape.AUTO ? 1 : shape.ordinal() - 1;
        if (layer == 3) {
            row = 6;
            layer = 0;
        }
        double u = (layer * STRIDE + 1.0) / WIDTH;
        double v = (row * STRIDE + 1.0) / HEIGHT;
        double right = u + (double) SIZE / WIDTH;
        double bottom = v + (double) SIZE / HEIGHT;
        Paint.quad(x, y, w, h, color, u, v, right, bottom);
    }
}
