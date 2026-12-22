package dev.bqm.client;

import static dev.bqm.client.Paint.*;

import java.util.Collections;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;

import betterquesting.api.network.QuestingPacket;
import betterquesting.network.PacketSender;
import dev.bqm.CommonProxy;
import dev.bqm.Modern;
import dev.bqm.edit.Operation;

final class EditClient {

    static NBTTagCompound visuals = new NBTTagCompound();
    static boolean ready;
    static UUID focus;
    private static long revision, deadline;

    static void reset() {
        visuals = new NBTTagCompound();
        ready = false;
        focus = null;
        revision = deadline = 0;
    }

    static void connect() {
        if (MC.isIntegratedServerRunning() || Modern.remoteEditor) {
            send(Operation.HELLO.request(null, Collections.emptyList()));
        }
    }

    static void send(NBTTagCompound tag) {
        if (deadline > System.currentTimeMillis()) {
            ClientProxy.notice("waiting");
            return;
        }
        tag.setLong("revision", revision);
        deadline = System.currentTimeMillis() + 8000;
        PacketSender.INSTANCE.sendToServer(new QuestingPacket(CommonProxy.EDIT, tag));
    }

    static void tick() {
        if (deadline != 0 && deadline < System.currentTimeMillis()) {
            deadline = 0;
            ClientProxy.notice("timeout");
        }
    }

    static void receive(NBTTagCompound reply) {
        String message = reply.getString("result");
        if (!message.equals("changed")) {
            deadline = 0;
        }
        revision = reply.getLong("revision");
        ready = reply.hasKey("visuals", 10);
        visuals = reply.getCompoundTag("visuals");
        if (reply.hasKey("chapter")) {
            focus = UUID.fromString(reply.getString("chapter"));
        }
        if (!message.isEmpty()) {
            ClientProxy.notice(message);
        }
        ClientProxy.invalidate();
    }
}
