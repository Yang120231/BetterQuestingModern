package dev.bqm.edit;

import static dev.bqm.edit.Graph.require;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToIntFunction;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import betterquesting.api.enums.EnumQuestVisibility;
import betterquesting.api.properties.NativeProps;
import betterquesting.api.questing.IQuest;
import betterquesting.api.questing.IQuestLineEntry;
import betterquesting.api.utils.BigItemStack;
import betterquesting.api.utils.NBTConverter.UuidValueType;
import betterquesting.questing.QuestInstance;
import betterquesting.questing.QuestLine;
import betterquesting.questing.QuestLineEntry;
import bq_standard.tasks.TaskCheckbox;

final class BookEdit {

    private final Operation op;
    private final BookData book;
    private final NBTTagCompound args;
    private final List<UUID> ids;
    private final UUID chapter;
    private final QuestLine line = new QuestLine();

    BookEdit(Operation op, BookData book, NBTTagCompound args) {
        this.op = op;
        this.book = book;
        this.args = args;
        ids = UuidValueType.QUEST.readIds(args, "selection");
        chapter = op == Operation.NEW_CHAPTER ? UUID.randomUUID() : UUID.fromString(args.getString("chapter"));
    }

    UUID apply(ItemStack held) {
        if (op != Operation.NEW_CHAPTER) {
            require(book.lines.containsKey(chapter), "reference");
            line.readFromNBT(BookData.copy(book.lines.get(chapter)), false);
        }
        require(
            new HashSet<>(ids).size() == ids.size() && line.keySet()
                .containsAll(ids),
            "reference");
        require(
            book.quests.keySet()
                .containsAll(ids),
            "reference");
        switch (op) {
            case NEW_CHAPTER:
            case RENAME:
                String name = text("title", 192);
                require(
                    !name.trim()
                        .isEmpty(),
                    "invalid");
                line.setProperty(NativeProps.NAME, name);
                break;
            case DECORATE:
            case REMOVE_DECORATION:
                decorate();
                return chapter;
            case DELETE_CHAPTER:
                book.visuals.removeTag("art." + chapter);
                book.lines.remove(chapter);
                return null;
            case EARLIER:
            case LATER:
                List<UUID> order = new ArrayList<>(book.lines.keySet());
                int index = order.indexOf(chapter);
                int target = index + (op == Operation.EARLIER ? -1 : 1);
                require(target >= 0 && target < order.size(), "invalid");
                Collections.swap(order, index, target);
                for (UUID id : order) {
                    book.lines.put(id, book.lines.remove(id));
                }
                return chapter;
            case CREATE:
                QuestInstance quest = new QuestInstance();
                quest.setProperty(NativeProps.NAME, text("title", 192));
                quest.getTasks()
                    .add(0, new TaskCheckbox());
                UUID id = UUID.randomUUID();
                book.quests.put(id, quest.writeToNBT(new NBTTagCompound()));
                line.put(id, new QuestLineEntry(coord("x"), coord("y"), 24, 24));
                break;
            default:
                require(!ids.isEmpty(), "invalid");
                editSelection(held);
        }
        book.lines.put(chapter, line.writeToNBT(new NBTTagCompound(), false));
        return chapter;
    }

    private void decorate() {
        String key = "art." + chapter;
        NBTTagCompound art = book.visuals.getCompoundTag(key);
        String id = args.getString("artId");
        if (id.isEmpty()) {
            id = UUID.randomUUID()
                .toString();
        } else {
            require(
                art.hasKey(
                    UUID.fromString(id)
                        .toString(),
                    10),
                "reference");
        }
        if (op == Operation.REMOVE_DECORATION) {
            art.removeTag(id);
        } else {
            NBTTagCompound entry = new NBTTagCompound();
            String kind = text("kind", 12);
            String value = text("value", 512);
            require(kind.matches("TEXT|FRAME|IMAGE"), "invalid");
            if (kind.equals("IMAGE")) {
                require(value.matches("[a-z0-9_.-]+:[a-zA-Z0-9_./-]+") && !value.contains(".."), "invalid");
            }
            entry.setString("kind", kind);
            entry.setString("value", value);
            entry.setInteger("x", coord("x"));
            entry.setInteger("y", coord("y"));
            entry.setInteger("color", args.getInteger("color"));
            for (String field : Arrays.asList("w", "h")) {
                int size = args.getInteger(field);
                require(size > 0 && size <= 8192, "invalid");
                entry.setInteger(field, size);
            }
            art.setTag(id, entry);
        }
        book.visuals.setTag(key, art);
    }

    private void editSelection(ItemStack held) {
        switch (op) {
            case DELETE:
                removeQuests();
                break;
            case COPY:
                duplicate();
                break;
            case MOVE:
                for (UUID id : ids) {
                    IQuestLineEntry entry = line.get(id);
                    position(entry, entry.getPosX() + coord("x"), entry.getPosY() + coord("y"));
                }
                break;
            case RESIZE:
                int size = args.getInteger("size");
                require(size >= 8 && size <= 256, "invalid");
                ids.forEach(
                    id -> line.get(id)
                        .setSize(size, size));
                break;
            case ALIGN_X:
            case ALIGN_Y:
            case SPACE_X:
            case SPACE_Y:
                arrange(
                    op == Operation.ALIGN_X || op == Operation.SPACE_X,
                    op == Operation.SPACE_X || op == Operation.SPACE_Y);
                break;
            case STYLE:
                for (UUID id : ids) {
                    String shape = text("shape", 16);
                    require(shape.matches("AUTO|SQUARE|CIRCLE|DIAMOND|HEX|ROUND|GEAR"), "invalid");
                    NBTTagCompound style = BookData.copy(book.visuals.getCompoundTag(id.toString()));
                    style.setString("shape", shape);
                    if (args.hasKey("hint")) {
                        String texture = text("texture", 180);
                        require(
                            texture.isEmpty()
                                || texture.matches("[a-z0-9_.-]+:[a-zA-Z0-9_./-]+") && !texture.contains(".."),
                            "invalid");
                        style.setString("texture", texture);
                        style.setString("hint", text("hint", 512));
                    }
                    book.visuals.setTag(id.toString(), style);
                }
                break;
            default:
                for (UUID id : ids) {
                    updateQuest(id, held);
                }
        }
    }

    private QuestInstance quest(UUID id) {
        QuestInstance quest = new QuestInstance();
        quest.readFromNBT(BookData.copy(book.quests.get(id)));
        return quest;
    }

    private void updateQuest(UUID id, ItemStack held) {
        QuestInstance quest = quest(id);
        if (op == Operation.PROPERTIES) {
            if (args.hasKey("title")) {
                String title = text("title", 192);
                require(
                    !title.trim()
                        .isEmpty(),
                    "invalid");
                quest.setProperty(NativeProps.NAME, title);
                quest.setProperty(NativeProps.DESC, text("desc", 12000));
            }
            if (args.hasKey("visibility")) {
                quest.setProperty(NativeProps.VISIBILITY, EnumQuestVisibility.valueOf(text("visibility", 24)));
            }
            if (args.hasKey("repeat")) {
                int ticks = args.getInteger("repeat");
                require(ticks >= -1, "invalid");
                quest.setProperty(NativeProps.REPEAT_TIME, ticks);
            }
            if (args.getBoolean("held")) {
                require(held != null, "invalid");
                quest.setProperty(NativeProps.ICON, new BigItemStack(held.copy()));
            }
        } else {
            UUID parent = UUID.fromString(args.getString("parent"));
            require(book.quests.containsKey(parent), "reference");
            Set<UUID> parents = new HashSet<>(quest.getRequirements());
            if (op == Operation.LINK) {
                require(parents.add(parent), "duplicate");
                quest.setRequirements(parents);
            } else {
                require(parents.contains(parent), "reference");
                if (op == Operation.RELATION) {
                    quest.setRequirementType(
                        parent,
                        quest.getRequirementType(parent)
                            .next());
                } else {
                    require(op == Operation.UNLINK, "invalid");
                    parents.remove(parent);
                    quest.setRequirements(parents);
                }
            }
        }
        book.quests.put(id, quest.writeToNBT(new NBTTagCompound()));
    }

    private void removeQuests() {
        Set<UUID> removed = new HashSet<>(ids);
        ids.forEach(id -> {
            book.quests.remove(id);
            line.remove(id);
            book.visuals.removeTag(id.toString());
        });
        book.lines.replaceAll((key, tag) -> {
            if (Collections.disjoint(UuidValueType.QUEST.readIds(tag, "quests"), removed)) {
                return tag;
            }
            QuestLine other = new QuestLine();
            other.readFromNBT(BookData.copy(tag), false);
            removed.forEach(other::remove);
            return other.writeToNBT(new NBTTagCompound(), false);
        });
        book.quests.replaceAll((key, tag) -> {
            Set<UUID> parents = new HashSet<>(UuidValueType.QUEST.readIds(tag, "preRequisites"));
            if (!parents.removeAll(removed)) {
                return tag;
            }
            QuestInstance q = quest(key);
            q.setRequirements(parents);
            return q.writeToNBT(new NBTTagCompound());
        });
    }

    private void duplicate() {
        Map<UUID, UUID> copies = new HashMap<>();
        ids.forEach(id -> copies.put(id, UUID.randomUUID()));
        copies.forEach((id, copy) -> {
            QuestInstance q = quest(id);
            Map<UUID, IQuest.RequirementType> parents = new HashMap<>();
            for (UUID parent : q.getRequirements()) {
                parents.put(copies.getOrDefault(parent, parent), q.getRequirementType(parent));
            }
            q.setRequirements(parents.keySet());
            parents.forEach(q::setRequirementType);
            book.quests.put(copy, q.writeToNBT(new NBTTagCompound()));
            IQuestLineEntry entry = line.get(id);
            line.put(
                copy,
                new QuestLineEntry(entry.getPosX() + 32, entry.getPosY() + 32, entry.getSizeX(), entry.getSizeY()));
            if (book.visuals.hasKey(id.toString())) {
                book.visuals.setTag(
                    copy.toString(),
                    book.visuals.getTag(id.toString())
                        .copy());
            }
        });
    }

    private void arrange(boolean x, boolean space) {
        require(ids.size() >= (space ? 3 : 2), "invalid");
        ToIntFunction<UUID> axis = id -> x ? line.get(id)
            .getPosX()
            : line.get(id)
                .getPosY();
        int origin = axis.applyAsInt(ids.get(0));
        double step = 0;
        if (space) {
            ids.sort(Comparator.comparingInt(axis));
            origin = axis.applyAsInt(ids.get(0));
            step = (axis.applyAsInt(ids.get(ids.size() - 1)) - (double) origin) / (ids.size() - 1);
        }
        for (int i = 0; i < ids.size(); i++) {
            IQuestLineEntry entry = line.get(ids.get(i));
            int value = origin + (int) Math.round(step * i);
            position(entry, x ? value : entry.getPosX(), x ? entry.getPosY() : value);
        }
    }

    private void position(IQuestLineEntry entry, int x, int y) {
        require(Math.abs((long) x) <= 1000000 && Math.abs((long) y) <= 1000000, "invalid");
        entry.setPosition(x, y);
    }

    private int coord(String key) {
        int value = args.getInteger(key);
        require(Math.abs((long) value) <= 1000000, "invalid");
        return value;
    }

    private String text(String key, int limit) {
        String value = args.getString(key);
        require(value.length() <= limit, "invalid");
        return value;
    }
}
