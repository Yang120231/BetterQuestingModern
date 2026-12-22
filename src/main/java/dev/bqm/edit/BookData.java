package dev.bqm.edit;

import static dev.bqm.edit.Graph.require;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import betterquesting.api.questing.IQuest;
import betterquesting.api.questing.IQuestLine;
import betterquesting.api.utils.NBTConverter.UuidValueType;
import betterquesting.questing.QuestDatabase;
import betterquesting.questing.QuestInstance;
import betterquesting.questing.QuestLine;
import betterquesting.questing.QuestLineDatabase;

/** Configuration only. Player progress is never taken from a client or an old book. */
final class BookData {

    final Map<UUID, NBTTagCompound> quests = new LinkedHashMap<>();
    final Map<UUID, NBTTagCompound> lines = new LinkedHashMap<>();
    NBTTagCompound visuals = new NBTTagCompound();

    static BookData capture(NBTTagCompound visuals) {
        BookData book = new BookData();
        QuestDatabase.INSTANCE.forEach((id, quest) -> book.quests.put(id, quest.writeToNBT(new NBTTagCompound())));
        for (Map.Entry<UUID, IQuestLine> entry : QuestLineDatabase.INSTANCE.getOrderedEntries()) {
            book.lines.put(
                entry.getKey(),
                entry.getValue()
                    .writeToNBT(new NBTTagCompound(), false));
        }
        book.visuals = copy(visuals);
        return book;
    }

    static NBTTagCompound copy(NBTTagCompound tag) {
        return (NBTTagCompound) tag.copy();
    }

    BookData fork() {
        BookData book = new BookData();
        book.quests.putAll(quests);
        book.lines.putAll(lines);
        book.visuals = copy(visuals);
        return book;
    }

    boolean matches(BookData book) {
        return quests.equals(book.quests) && lines.equals(book.lines)
            && new ArrayList<>(lines.keySet()).equals(new ArrayList<>(book.lines.keySet()))
            && visuals.equals(book.visuals);
    }

    NBTTagCompound serialize() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("questDatabase", entries(quests, UuidValueType.QUEST));
        tag.setTag("questLines", entries(lines, UuidValueType.QUEST_LINE));
        tag.setTag("visuals", visuals);
        tag.setInteger("schema", 1);
        return tag;
    }

    private static NBTTagList entries(Map<UUID, NBTTagCompound> values, UuidValueType type) {
        NBTTagList list = new NBTTagList();
        values.forEach((id, value) -> {
            NBTTagCompound entry = copy(value);
            type.writeId(id, entry);
            if (type == UuidValueType.QUEST_LINE) {
                entry.setInteger("order", list.tagCount());
            }
            list.appendTag(entry);
        });
        return list;
    }

    static BookData read(NBTTagCompound tag) {
        require(
            tag.getInteger("schema") == 1 && tag.hasKey("questLines", 9)
                && tag.hasKey("questDatabase", 9)
                && tag.hasKey("visuals", 10),
            "invalid");
        BookData book = new BookData();
        NBTTagList qs = tag.getTagList("questDatabase", 10);
        for (int i = 0; i < qs.tagCount(); i++) {
            NBTTagCompound entry = qs.getCompoundTagAt(i);
            UUID id = UuidValueType.QUEST.readId(entry);
            QuestInstance quest = new QuestInstance();
            quest.readFromNBT(entry);
            require(book.quests.put(id, quest.writeToNBT(new NBTTagCompound())) == null, "invalid");
        }
        NBTTagList ls = tag.getTagList("questLines", 10);
        for (int i = 0; i < ls.tagCount(); i++) {
            NBTTagCompound entry = ls.getCompoundTagAt(i);
            UUID id = UuidValueType.QUEST_LINE.readId(entry);
            QuestLine line = new QuestLine();
            line.readFromNBT(entry, false);
            require(book.lines.put(id, line.writeToNBT(new NBTTagCompound(), false)) == null, "invalid");
        }
        book.visuals = copy(tag.getCompoundTag("visuals"));
        book.validate();
        return book;
    }

    void validate() {
        Map<UUID, Collection<UUID>> graph = new HashMap<>();
        quests.forEach((id, value) -> graph.put(id, UuidValueType.QUEST.readIds(value, "preRequisites")));
        Graph.validate(graph);
        for (NBTTagCompound line : lines.values()) {
            for (UUID quest : UuidValueType.QUEST.readIds(line, "quests")) {
                require(quests.containsKey(quest), "reference");
            }
        }
    }

    void apply(Map<UUID, NBTTagCompound> retired) {
        QuestDatabase db = QuestDatabase.INSTANCE;
        for (UUID id : new ArrayList<>(db.keySet())) {
            if (!quests.containsKey(id)) {
                retired.put(
                    id,
                    db.get(id)
                        .writeProgressToNBT(new NBTTagCompound(), null));
                db.remove(id);
            }
        }
        quests.forEach((id, data) -> {
            IQuest current = db.get(id);
            if (current != null && data.equals(current.writeToNBT(new NBTTagCompound()))) {
                return;
            }
            NBTTagCompound progress = current == null ? retired.get(id)
                : current.writeProgressToNBT(new NBTTagCompound(), null);
            QuestInstance replacement = new QuestInstance();
            replacement.readFromNBT(copy(data));
            if (progress != null) {
                replacement.readProgressFromNBT(copy(progress), false);
            }
            db.put(id, replacement);
        });

        List<Map.Entry<UUID, IQuestLine>> ordered = new ArrayList<>();
        lines.forEach((id, data) -> {
            QuestLine chapter = new QuestLine();
            chapter.readFromNBT(copy(data), false);
            ordered.add(new AbstractMap.SimpleImmutableEntry<>(id, chapter));
        });
        QuestLineDatabase.INSTANCE.setOrderedEntries(ordered);
    }
}
