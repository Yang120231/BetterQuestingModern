package dev.bqm;

import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.network.NetworkCheckHandler;
import cpw.mods.fml.relauncher.Side;
import dev.bqm.edit.EditorServer;

@Mod(
    modid = Modern.ID,
    name = "Better Questing Modern",
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies = "required-after:betterquesting@[3.8.94-GTNH,);after:betterquestingresearch;after:NotEnoughItems")
public final class Modern {

    public static final String ID = "betterquestingmodern";
    public static final Logger LOG = LogManager.getLogger(ID);
    public static volatile boolean remoteEditor;

    @SidedProxy(clientSide = "dev.bqm.client.ClientProxy", serverSide = "dev.bqm.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init();
        LOG.info("Better Questing Modern {} ready on {}", Tags.VERSION, event.getSide());
    }

    @NetworkCheckHandler
    public boolean check(Map<String, String> mods, Side remote) {
        if (remote.isServer()) {
            remoteEditor = Tags.VERSION.equals(mods.get(ID));
        }
        return true;
    }

    @Mod.EventHandler
    public void stop(FMLServerStoppedEvent event) {
        EditorServer.INSTANCE.clear();
    }
}
