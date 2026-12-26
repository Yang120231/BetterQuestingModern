package dev.bqm.client;

import static dev.bqm.client.Paint.*;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Keyboard;

import betterquesting.api.events.DatabaseEvent;
import betterquesting.client.gui2.GuiHome;
import betterquesting.client.gui2.GuiQuestLines;
import betterquesting.network.PacketTypeRegistry;
import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import dev.bqm.CommonProxy;
import dev.bqm.Modern;

public final class ClientProxy extends CommonProxy {

    static QuestModel model = new QuestModel();
    static boolean nativeMode;
    static String message = "";
    static long until;
    private static boolean dirty = true;
    private static boolean rebuild = true;
    private static boolean partyDirty;
    private EntityPlayer viewer;
    private static long nextRead;
    private KeyBinding open;
    private GuiButton inventory;

    @Override
    public void init() {
        super.init();
        Preferences.load();
        Research.registerHints();
        if (MC.getResourceManager() instanceof IReloadableResourceManager resources) {
            resources.registerReloadListener(manager -> invalidate());
        }
        PacketTypeRegistry.INSTANCE.registerClientHandler(EDIT, EditClient::receive);
        open = new KeyBinding("bqm.open", Keyboard.KEY_GRAVE, "bqm.category");
        ClientRegistry.registerKeyBinding(open);
        MinecraftForge.EVENT_BUS.register(this);
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    static void notice(String key) {
        message = tr(key);
        until = System.currentTimeMillis() + 3200;
    }

    static void requestProgress() {
        dirty = true;
    }

    static void invalidate() {
        dirty = true;
        rebuild = true;
    }

    @SubscribeEvent
    public void database(DatabaseEvent.Update event) {
        if (event.getType() == DatabaseEvent.DBType.PARTY) {
            partyDirty = true;
            return;
        }
        dirty = true;
        rebuild |= event.getType() != DatabaseEvent.DBType.QUEST;
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (viewer != MC.thePlayer) {
            viewer = MC.thePlayer;
            EditClient.reset();
            Actions.reset();
            model = new QuestModel();
            nativeMode = false;
            partyDirty = false;
            invalidate();
            nextRead = 0;
            if (viewer != null) {
                Preferences.enter(MC);
                EditClient.connect();
            }
        }
        if (viewer == null) {
            return;
        }
        if (partyDirty && (MC.currentScreen instanceof ModernScreen || !Preferences.session.tracked.isEmpty())) {
            refreshParty();
        }
        EditClient.tick();
        Actions.tick();
        if (dirty && System.currentTimeMillis() >= nextRead
            && (MC.currentScreen instanceof ModernScreen || !Preferences.session.tracked.isEmpty())) {
            reload(MC.currentScreen instanceof ModernScreen screen && screen.editing(), rebuild ? null : model);
        }
    }

    static boolean reload(boolean editing) {
        return reload(editing, null);
    }

    private static boolean reload(boolean editing, QuestModel previous) {
        dirty = false;
        rebuild = false;
        QuestModel snapshot = snapshot(editing, previous);
        if (snapshot == null) {
            invalidate();
            nextRead = System.currentTimeMillis() + 4000;
            return false;
        }
        model = snapshot;
        partyDirty = false;
        nextRead = System.currentTimeMillis() + 180;
        return true;
    }

    private static void refreshParty() {
        String party = QuestAdapter.partyName(MC.thePlayer);
        if (!model.party.equals(party)) {
            model.party = party;
        }
        partyDirty = false;
    }

    private static QuestModel snapshot(boolean editing, QuestModel previous) {
        try {
            long start = System.nanoTime();
            QuestModel result = new QuestAdapter().read(editing, previous);
            if (Boolean.getBoolean("bqm.profile")) {
                String mode = result == previous ? "unchanged" : "refresh";
                Modern.LOG
                    .info("Quest {} ({} quests) {} us", mode, result.nodes.size(), (System.nanoTime() - start) / 1000);
            }
            return result;
        } catch (RuntimeException | LinkageError ex) {
            Modern.LOG.error("Failed to refresh quest view", ex);
            notice("fallback");
            return null;
        }
    }

    @SubscribeEvent
    public void shortcut(InputEvent.KeyInputEvent event) {
        if (open.isPressed() && MC.currentScreen == null && MC.thePlayer != null) {
            MC.displayGuiScreen(new ModernScreen(null));
        }
    }

    @SubscribeEvent
    public void opening(GuiOpenEvent event) {
        if (event.gui == null || event.gui instanceof ModernScreen) {
            nativeMode = false;
            return;
        }
        if (nativeMode || !Preferences.current.replaceBook || MC.thePlayer == null) {
            return;
        }
        if (event.gui.getClass() == GuiQuestLines.class || event.gui.getClass() == GuiHome.class) {
            GuiScreen parent = event.gui instanceof GuiHome ? ((GuiHome) event.gui).parent
                : ((GuiQuestLines) event.gui).parent;
            event.gui = new ModernScreen(parent instanceof GuiHome ? null : parent);
        }
    }

    @SubscribeEvent
    public void inventory(GuiScreenEvent.InitGuiEvent.Post event) {
        if (event.gui instanceof GuiInventory) {
            inventory = new GuiButton(692401, 5, 5, 36, 18, tr("book"));
            event.buttonList.add(inventory);
        }
    }

    @SubscribeEvent
    public void inventoryClick(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (event.gui instanceof GuiInventory && event.button == inventory) {
            event.setCanceled(true);
            MC.displayGuiScreen(new ModernScreen(event.gui));
        }
    }

    @SubscribeEvent
    public void hud(RenderGameOverlayEvent.Post event) {
        if (event.type == RenderGameOverlayEvent.ElementType.ALL && MC.currentScreen == null
            && !MC.gameSettings.hideGUI
            && !Preferences.session.tracked.isEmpty()) {
            begin();
            try {
                Tracker.draw(event.resolution.getScaledWidth(), event.resolution.getScaledHeight(), false);
            } finally {
                end();
            }
        }
    }
}
