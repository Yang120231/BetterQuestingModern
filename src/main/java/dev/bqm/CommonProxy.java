package dev.bqm;

import net.minecraft.util.ResourceLocation;

import betterquesting.network.PacketTypeRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import dev.bqm.edit.EditorServer;

public class CommonProxy {

    public static final ResourceLocation EDIT = new ResourceLocation(Modern.ID, "editor_v1");

    public void init() {
        PacketTypeRegistry.INSTANCE.registerServerHandler(
            EDIT,
            packet -> EditorServer.INSTANCE.receive(packet.getSecond(), packet.getFirst()));
        FMLCommonHandler.instance()
            .bus()
            .register(EditorServer.INSTANCE);
    }
}
