package dev.bqm.client;

import static dev.bqm.client.Paint.*;
import static dev.bqm.client.QuestModel.*;
import static dev.bqm.edit.Operation.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;

import betterquesting.api.enums.EnumQuestVisibility;
import betterquesting.api.properties.NativeProps;
import betterquesting.api.questing.IQuest;
import betterquesting.questing.QuestDatabase;
import betterquesting.questing.QuestLineDatabase;
import dev.bqm.edit.Operation;

final class Editor {

    private final ModernScreen screen;
    final Set<UUID> selected = new LinkedHashSet<>();
    UUID parent;
    private Operation linking;
    int contextX, contextY;

    Editor(ModernScreen screen) {
        this.screen = screen;
    }

    void clear() {
        selected.clear();
        linking = null;
        parent = null;
    }

    int snap(double coordinate) {
        int grid = Preferences.current.snap ? 8 : 1;
        return (int) Math.round(coordinate / grid) * grid;
    }

    void context(int x, int y) {
        Camera c = screen.map.camera;
        contextX = snap(c.worldX(x));
        contextY = snap(c.worldY(y));
    }

    private NBTTagCompound request(Operation op) {
        return op.request(screen.chapter == null ? null : screen.chapter.id, selected);
    }

    private void send(NBTTagCompound request) {
        if (!QuestAdapter.canEdit() || !EditClient.ready) {
            ClientProxy.notice("permission");
            return;
        }
        screen.menu = null;
        EditClient.send(request);
    }

    void execute(Operation op) {
        send(request(op));
    }

    void move(Decoration art, int dx, int dy) {
        if (dx == 0 && dy == 0) {
            return;
        }
        if (art != null) {
            NBTTagCompound tag = request(DECORATE);
            art.write(tag, dx, dy);
            send(tag);
        } else {
            NBTTagCompound tag = request(MOVE);
            tag.setInteger("x", dx);
            tag.setInteger("y", dy);
            send(tag);
        }
    }

    boolean link(Node node) {
        if (linking == null) {
            return false;
        }
        NBTTagCompound tag = linking.request(screen.chapter.id, Collections.singleton(node.id));
        tag.setString("parent", parent.toString());
        send(tag);
        clear();
        return true;
    }

    private void startLink(Operation op, Node node) {
        linking = op;
        parent = node.id;
        screen.menu = null;
    }

    private void confirm(Operation op) {
        Menu m = screen.menu = new Menu(tr("confirm") + "  " + tr(op.name()));
        m.add(tr("confirm"), () -> {
            execute(op);
            clear();
        });
        m.add(tr("cancel"), screen::back);
    }

    private void title(Operation op) {
        Menu m = screen.menu = new Menu(tr(op.name()));
        String name = op == RENAME ? QuestLineDatabase.INSTANCE.get(screen.chapter.id)
            .getProperty(NativeProps.NAME) : "";
        m.field("name", name);
        m.add(tr("save"), () -> {
            NBTTagCompound tag = request(op);
            tag.setString(
                "title",
                m.value("name")
                    .trim());
            tag.setInteger("x", contextX - 12);
            tag.setInteger("y", contextY - 12);
            send(tag);
        });
        m.add(tr("cancel"), screen::back);
    }

    void chapterMenu() {
        Menu m = screen.menu = new Menu(tr("editChapter"));
        m.add(tr("NEW_CHAPTER"), () -> title(NEW_CHAPTER));
        if (screen.chapter != null) {
            m.add(tr("CREATE"), () -> title(CREATE));
            m.add(tr("RENAME"), () -> title(RENAME));
            m.add(tr("EARLIER"), () -> execute(EARLIER));
            m.add(tr("LATER"), () -> execute(LATER));
            for (String kind : Arrays.asList("TEXT", "IMAGE", "FRAME")) {
                m.add(tr(kind), () -> artMenu(null, kind));
            }
            m.add(tr("DELETE_CHAPTER"), () -> confirm(DELETE_CHAPTER));
            m.add(tr("snap") + "  " + tr(Preferences.current.snap ? "on" : "off"), () -> {
                Preferences.current.snap = !Preferences.current.snap;
                chapterMenu();
            });
            m.add(tr("selectAll"), () -> {
                selected.addAll(screen.chapter.nodes.keySet());
                screen.menu = null;
            });
        }
        m.add(tr("UNDO"), () -> execute(UNDO));
        m.add(tr("REDO"), () -> execute(REDO));
        m.add(tr("BACKUP"), () -> execute(BACKUP));
        m.add(tr("RESTORE"), () -> confirm(RESTORE));
    }

    void questMenu(Node n) {
        if (!selected.contains(n.id)) {
            selected.clear();
            selected.add(n.id);
        }
        Menu m = screen.menu = new Menu(n.name + "   (" + selected.size() + ")");
        m.add(tr("properties"), () -> properties(n));
        m.add(tr("shape"), () -> shapes(n));
        m.add(tr("RESIZE"), () -> size(n));
        m.add(tr("COPY"), () -> execute(COPY));
        m.add(tr("DELETE"), () -> confirm(DELETE));
        for (Operation op : Arrays.asList(LINK, UNLINK, RELATION)) {
            m.add(tr(op.name()), () -> startLink(op, n));
        }
        m.add(tr("held"), () -> {
            NBTTagCompound tag = request(PROPERTIES);
            tag.setBoolean("held", true);
            send(tag);
        });
        if (selected.size() > 1) {
            m.add(tr("ALIGN_X"), () -> execute(ALIGN_X));
            m.add(tr("ALIGN_Y"), () -> execute(ALIGN_Y));
        }
        if (selected.size() > 2) {
            m.add(tr("SPACE_X"), () -> execute(SPACE_X));
            m.add(tr("SPACE_Y"), () -> execute(SPACE_Y));
        }
        m.add(tr("visibility"), () -> visibility(n));
        m.add(tr("copyID"), () -> {
            ModernScreen.setClipboardString(n.id.toString());
            screen.menu = null;
        });
    }

    private void properties(Node node) {
        IQuest quest = QuestDatabase.INSTANCE.get(node.id);
        Menu m = screen.menu = new Menu(tr("properties"));
        if (selected.size() == 1) {
            m.field("name", quest.getProperty(NativeProps.NAME));
            m.field(
                "desc",
                quest.getProperty(NativeProps.DESC)
                    .replace("\n", "\\n"));
        }
        m.field("ticks", String.valueOf(quest.getProperty(NativeProps.REPEAT_TIME)));
        m.add(tr("save"), () -> {
            NBTTagCompound tag = request(PROPERTIES);
            if (selected.size() == 1) {
                tag.setString("title", m.value("name"));
                tag.setString(
                    "desc",
                    m.value("desc")
                        .replace("\\n", "\n"));
            }
            tag.setInteger("repeat", m.number("ticks"));
            send(tag);
        });
        m.add(tr("cancel"), screen::back);
    }

    private void visibility(Node node) {
        Menu m = screen.menu = new Menu(tr("visibility") + " / " + node.name);
        for (EnumQuestVisibility visibility : EnumQuestVisibility.values()) {
            m.add(tr("vis." + visibility.name()), () -> {
                NBTTagCompound tag = request(PROPERTIES);
                tag.setString("visibility", visibility.name());
                send(tag);
            });
        }
    }

    private void shapes(Node node) {
        Menu m = screen.menu = new Menu(tr("shape"));
        NBTTagCompound style = EditClient.visuals.getCompoundTag(node.id.toString());
        if (selected.size() == 1) {
            m.field("hint", style.getString("hint"));
            m.field("texture", style.getString("texture"));
        }
        for (Shape shape : Shape.values()) {
            m.add(tr(shape.name()), () -> {
                NBTTagCompound tag = request(STYLE);
                tag.setString("shape", shape.name());
                if (selected.size() == 1) {
                    tag.setString(
                        "hint",
                        m.value("hint")
                            .trim());
                    tag.setString(
                        "texture",
                        m.value("texture")
                            .trim());
                }
                send(tag);
            });
        }
    }

    private void size(Node node) {
        Menu m = screen.menu = new Menu(tr("RESIZE"));
        m.field("size", String.valueOf((int) node.w));
        m.add(tr("save"), () -> {
            NBTTagCompound tag = request(RESIZE);
            tag.setInteger("size", m.number("size"));
            send(tag);
        });
        m.add(tr("cancel"), screen::back);
    }

    void artMenu(Decoration art, String kind) {
        Menu m = screen.menu = new Menu(tr(kind));
        m.field(kind.equals("IMAGE") ? "texture" : "desc", art == null ? "" : art.value);
        m.field("width", art == null ? "96" : String.valueOf(art.w));
        m.field("height", art == null ? (kind.equals("TEXT") ? "12" : "64") : String.valueOf(art.h));
        m.field("color", art == null ? "FFFFFFFF" : String.format("%08X", art.color));
        m.add(tr("save"), () -> {
            NBTTagCompound tag = request(DECORATE);
            tag.setString("artId", art == null ? "" : art.id);
            tag.setString("kind", kind);
            tag.setString("value", m.value(kind.equals("IMAGE") ? "texture" : "desc"));
            tag.setInteger("w", m.number("width"));
            tag.setInteger("h", m.number("height"));
            tag.setInteger("x", art == null ? contextX : art.x);
            tag.setInteger("y", art == null ? contextY : art.y);
            tag.setInteger("color", Integer.parseUnsignedInt(m.value("color"), 16));
            send(tag);
        });
        if (art != null) {
            m.add(tr("DELETE"), () -> {
                NBTTagCompound tag = request(REMOVE_DECORATION);
                tag.setString("artId", art.id);
                send(tag);
            });
        }
    }
}
