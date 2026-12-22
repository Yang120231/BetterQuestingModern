package dev.bqm.client;

import net.minecraft.util.ResourceLocation;

import dev.bqm.Modern;

/** Outline vertices in normalized coordinates, also used for ray intersections. */
enum Shape {

    AUTO("circle", 0),
    SQUARE("square", 4),
    CIRCLE("circle", 40),
    DIAMOND("diamond", 4),
    HEX("hex", 6),
    ROUND("round", 28),
    GEAR("gear", 32);

    final String textureId;
    final ResourceLocation shapeTexture;
    final ResourceLocation backgroundTexture;
    final ResourceLocation outlineTexture;
    final double[] x;
    final double[] y;

    Shape(String textureId, int count) {
        this.textureId = textureId;
        shapeTexture = texture("shape");
        backgroundTexture = texture("background");
        outlineTexture = texture("outline");
        x = new double[count];
        y = new double[count];
        if (name().equals("GEAR")) {
            double[] px = { -.12, .12, .18, .40, .60, .80, .66, .76 };
            double[] py = { -1, -1, -.76, -.68, -.82, -.62, -.40, -.20 };
            for (int i = 0; i < count; i++) {
                x[i] = i < 8 ? px[i] : -y[i - 8];
                y[i] = i < 8 ? py[i] : x[i - 8];
            }
            return;
        }
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count;
            double radius = 1;
            if (name().equals("SQUARE")) {
                angle += Math.PI / 4;
                radius = Math.sqrt(2);
            } else if (name().equals("ROUND")) {
                int corner = i / 7;
                angle = Math.PI / 2 * (corner + (i % 7) / 6.0);
                x[i] = (corner == 0 || corner == 3 ? .67 : -.67) + .33 * Math.cos(angle);
                y[i] = (corner < 2 ? .67 : -.67) + .33 * Math.sin(angle);
                continue;
            } else if (name().equals("HEX")) {
                angle += Math.PI / 6;
            }
            x[i] = radius * Math.cos(angle);
            y[i] = radius * Math.sin(angle);
        }
    }

    private ResourceLocation texture(String layer) {
        return new ResourceLocation(Modern.ID, "textures/shapes/" + textureId + "/" + layer + ".png");
    }

    double edge(double dx, double dy) {
        if (dx == 0 && dy == 0) {
            return 0;
        }
        for (int i = 0; i < x.length; i++) {
            int j = (i + 1) % x.length;
            double crossA = dx * y[i] - dy * x[i];
            double crossB = dx * y[j] - dy * x[j];
            if (crossA <= 0 && crossB >= 0 && crossB > crossA) {
                return (x[i] * y[j] - y[i] * x[j]) / (crossB - crossA);
            }
        }
        return 0;
    }
}
