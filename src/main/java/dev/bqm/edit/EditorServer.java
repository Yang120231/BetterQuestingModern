package dev.bqm.edit;

import static dev.bqm.edit.Graph.require;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;

import betterquesting.api.api.QuestingAPI;
import betterquesting.api.network.QuestingPacket;
import betterquesting.api.properties.NativeProps;
import betterquesting.api.storage.BQ_Settings;
import betterquesting.api2.cache.QuestCache;
import betterquesting.handlers.SaveLoadHandler;
import betterquesting.network.PacketSender;
import betterquesting.network.handlers.NetCacheSync;
import betterquesting.network.handlers.NetChapterSync;
import betterquesting.network.handlers.NetQuestSync;
import betterquesting.storage.QuestSettings;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import dev.bqm.CommonProxy;
import dev.bqm.Modern;

public final class EditorServer {

    public static final EditorServer INSTANCE = new EditorServer();
    private final History history = new History();
    private final Map<UUID, NBTTagCompound> retired = new HashMap<>();
    private final Set<UUID> subscribers = new HashSet<>();
    private BookFiles files;
    private NBTTagCompound visuals;
    private long revision;

    public void clear() {
        history.clear();
        retired.clear();
        subscribers.clear();
        files = null;
        visuals = null;
        revision = 0;
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        subscribers.remove(QuestingAPI.getQuestingUUID(event.player));
    }

    public void receive(EntityPlayerMP sender, NBTTagCompound tag) {
        UUID user = QuestingAPI.getQuestingUUID(sender);
        try {
            require(BQ_Settings.curWorldDir != null, "world");
            Operation op = Operation.valueOf(tag.getString("op"));
            if (files == null) {
                BookFiles candidate = new BookFiles();
                visuals = candidate.visuals();
                files = candidate;
            }
            if (op == Operation.HELLO) {
                subscribers.add(user);
                reply(sender, "", null);
                return;
            }
            require(
                sender.mcServer.getConfigurationManager()
                    .func_152596_g(sender.getGameProfile())
                    && QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE),
                "permission");
            require(
                subscribers.contains(user) && tag.hasKey("revision", 4) && tag.getLong("revision") == revision,
                "conflict");

            BookData before = BookData.capture(visuals);
            if (!history.current(before)) {
                history.clear();
                revision++;
                throw new IllegalArgumentException("conflict");
            }
            if (op == Operation.BACKUP) {
                files.store("backup.dat", before.serialize());
                reply(sender, "backupOk", null);
                return;
            }

            BookData next;
            UUID focus = null;
            if (op == Operation.UNDO || op == Operation.REDO) {
                next = history.target(user, op);
            } else if (op == Operation.RESTORE) {
                next = BookData.read(files.load("backup.dat"));
            } else {
                next = before.fork();
                focus = new BookEdit(op, next, tag).apply(sender.getHeldItem());
            }
            next.validate();
            files.store("previous.dat", before.serialize());
            try {
                next.apply(retired);
                files.publish(next, visuals);
            } catch (Exception ex) {
                before.apply(retired);
                throw ex;
            }
            SaveLoadHandler.INSTANCE.markDirty();
            history.commit(user, op, before, next);
            visuals = next.visuals;
            revision++;
            sync(sender, before, next, focus);
        } catch (IllegalArgumentException ex) {
            String key = ex.getMessage();
            reply(sender, key != null && key.matches("[a-zA-Z]{1,20}") ? key : "invalid", null);
        } catch (Exception ex) {
            Modern.LOG.error("Book edit failed", ex);
            reply(sender, "failed", null);
        }
    }

    private void sync(EntityPlayerMP sender, BookData before, BookData after, UUID focus) {
        boolean questChanges = !before.quests.equals(after.quests);
        boolean lineChanges = !before.lines.equals(after.lines)
            || !new ArrayList<>(before.lines.keySet()).equals(new ArrayList<>(after.lines.keySet()));
        for (Object online : sender.mcServer.getConfigurationManager().playerEntityList) {
            EntityPlayerMP player = (EntityPlayerMP) online;
            // Integrated hosts share the server's BQ singleton. A full resync would
            // clear everyone's progress before reading back only the local player's data.
            boolean local = player.playerNetServerHandler.netManager.isLocalChannel();
            if (questChanges) {
                QuestCache cache = (QuestCache) player.getExtendedProperties(QuestCache.LOC_QUEST_CACHE.toString());
                if (cache != null) {
                    cache.updateCache(player);
                    if (!local) {
                        NetCacheSync.sendSync(player);
                    }
                }
                if (!local) {
                    NetQuestSync.sendSync(player, null, true, true);
                }
            }
            if (lineChanges && !local) {
                NetChapterSync.sendSync(player, null);
            }
            if (subscribers.contains(QuestingAPI.getQuestingUUID(player))) {
                reply(player, player == sender ? "saved" : "changed", player == sender ? focus : null);
            }
        }
    }

    private void reply(EntityPlayerMP player, String result, UUID chapter) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("result", result);
        tag.setLong("revision", revision);
        if (chapter != null) {
            tag.setString("chapter", chapter.toString());
        }
        if (visuals != null) {
            tag.setTag("visuals", visuals.copy());
        }
        PacketSender.INSTANCE.sendToPlayers(new QuestingPacket(CommonProxy.EDIT, tag), player);
    }
}
