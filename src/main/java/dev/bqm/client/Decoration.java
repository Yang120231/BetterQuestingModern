package dev.bqm.client;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

final class Decoration {

    final String id;
    String kind, value;
    ResourceLocation texture;
    int x, y, w, h, color;

    Decoration(String id, NBTTagCompound tag) {
        this.id = id;
        kind = tag.getString("kind");
        value = tag.getString("value");
        if (kind.equals("IMAGE")) {
            texture = new ResourceLocation(value);
        }
        x = tag.getInteger("x");
        y = tag.getInteger("y");
        w = tag.getInteger("w");
        h = tag.getInteger("h");
        color = tag.getInteger("color");
    }

    void write(NBTTagCompound tag, int dx, int dy) {
        tag.setString("artId", id);
        tag.setString("kind", kind);
        tag.setString("value", value);
        tag.setInteger("x", x + dx);
        tag.setInteger("y", y + dy);
        tag.setInteger("w", w);
        tag.setInteger("h", h);
        tag.setInteger("color", color);
    }

    boolean hit(double px, double py) {
        return px >= x && py >= y && px < x + w && py < y + h;
    }
}
