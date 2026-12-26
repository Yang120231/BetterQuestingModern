package dev.bqm.client;

import static dev.bqm.client.QuestModel.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;

import betterquesting.api.api.QuestingAPI;
import betterquesting.api.enums.EnumQuestState;
import betterquesting.api.enums.EnumQuestVisibility;
import betterquesting.api.properties.NativeProps;
import betterquesting.api.questing.IQuest;
import betterquesting.api.questing.IQuestLine;
import betterquesting.api.questing.IQuestLineEntry;
import betterquesting.api.questing.party.IParty;
import betterquesting.api.questing.rewards.IReward;
import betterquesting.api.questing.tasks.ITask;
import betterquesting.api.storage.BQ_Settings;
import betterquesting.api.utils.BigItemStack;
import betterquesting.api2.cache.QuestCache;
import betterquesting.api2.storage.DBEntry;
import betterquesting.api2.utils.QuestTranslation;
import betterquesting.questing.QuestDatabase;
import betterquesting.questing.QuestLineDatabase;
import betterquesting.questing.party.PartyManager;
import betterquesting.storage.QuestSettings;
import bq_standard.rewards.IRewardItemOutput;
import bq_standard.rewards.RewardChoice;
import bq_standard.rewards.RewardScoreboard;
import bq_standard.tasks.ITaskItemInput;
import bq_standard.tasks.TaskCheckbox;
import bq_standard.tasks.TaskFluid;
import bq_standard.tasks.TaskHunt;
import bq_standard.tasks.base.TaskProgressableBase;
import dev.bqm.Modern;
import dev.bqm.api.ResearchHints;

final class QuestAdapter {

    private final EntityPlayer player = Minecraft.getMinecraft().thePlayer;
    private final UUID user = QuestingAPI.getQuestingUUID(player);
    private final boolean editor = canEdit();
    private QuestModel model;

    static boolean canEdit() {
        return QuestSettings.INSTANCE.canUserEdit(Minecraft.getMinecraft().thePlayer);
    }

    static String partyName(EntityPlayer player) {
        if (player == null) {
            return "";
        }
        UUID user = QuestingAPI.getQuestingUUID(player);
        DBEntry<IParty> party = PartyManager.INSTANCE.getParty(user);
        if (party == null) {
            return "";
        }
        return party.getValue()
            .getProperties()
            .getProperty(NativeProps.NAME);
    }

    private final List<Node> changes = new ArrayList<>();
    private QuestModel previous;
    private boolean layoutChanged;

    QuestModel read(boolean editing, QuestModel cached) {
        previous = cached != null && cached.editor == editor && cached.editing == editing ? cached : null;
        model = new QuestModel(previous);
        model.editor = editor;
        model.editing = editing;
        model.title = QuestSettings.INSTANCE.getProperty(NativeProps.PACK_NAME);
        model.party = partyName(player);
        for (Map.Entry<UUID, IQuestLine> entry : QuestLineDatabase.INSTANCE.getOrderedEntries()) {
            readChapter(entry.getKey(), entry.getValue());
            if (layoutChanged) {
                break;
            }
        }
        if (previous != null) {
            if (layoutChanged || !model.title.equals(previous.title)
                || !model.chapters.keySet()
                    .equals(previous.chapters.keySet())) {
                return new QuestAdapter().read(editing, null);
            }
            if (changes.isEmpty() && model.party.equals(previous.party)) {
                return previous;
            }
            // Commit only after all BQ reads succeeded.
            for (Node update : changes) {
                model.applyProgress(update);
            }
            return model;
        }
        link(editing);
        for (Node node : model.nodes.values()) {
            if (node.complete()) {
                model.done++;
            }
            if (node.state == State.PENDING) {
                model.pending++;
            }
        }
        return model;
    }

    private void link(boolean editing) {
        for (Chapter chapter : model.chapters.values()) {
            Expedition.arrange(model.title, chapter, editing);
            for (Node node : chapter.nodes.values()) {
                for (UUID id : node.parents) {
                    Node parent = model.nodes.get(id);
                    if (parent != null && !parent.children.contains(node.id)) {
                        parent.children.add(node.id);
                    }
                    if (!node.wires.contains(id)) {
                        continue;
                    }
                    Node local = chapter.nodes.get(id);
                    if (local != null && chapter.route == null) {
                        chapter.edges.add(new Wire(local, node, Preferences.current.palette().line));
                    } else if (local == null && parent != null) {
                        node.cross = true;
                        parent.cross = true;
                    }
                }
            }
        }
    }

    private void readChapter(UUID id, IQuestLine line) {
        EnumQuestVisibility visibility = line.getProperty(NativeProps.VISIBILITY);
        if (!editor && visibility == EnumQuestVisibility.HIDDEN) {
            return;
        }
        Chapter cached = previous == null ? null : previous.chapters.get(id);
        Chapter chapter = new Chapter();
        chapter.id = id;
        chapter.name = QuestTranslation.translateQuestLineName(id, line);
        if (previous == null) {
            chapter.icon = item(line.getProperty(NativeProps.ICON));
            String bg = line.getProperty(NativeProps.BG_IMAGE);
            if (bg != null && !bg.isEmpty()) {
                chapter.background = new ResourceLocation(bg);
                chapter.bgSize = line.getProperty(NativeProps.BG_SIZE);
            }
        }
        int shown = 0;
        boolean unlocked = editor || BQ_Settings.viewModeAllQuestLine;
        boolean complete = editor;
        for (Map.Entry<UUID, IQuestLineEntry> slot : line.entrySet()) {
            UUID key = slot.getKey();
            IQuest q = QuestDatabase.INSTANCE.get(key);
            if (q == null) {
                continue;
            }
            if (!unlocked && visibility == EnumQuestVisibility.UNLOCKED) {
                unlocked = q.isUnlocked(user);
            }
            if (!complete && visibility == EnumQuestVisibility.COMPLETED) {
                complete = q.isComplete(user);
            }
            if (!QuestCache.isQuestShown(q, user, player)) {
                continue;
            }
            shown++;
            if (previous != null) {
                Node old = cached == null ? null : cached.nodes.get(key);
                if (cached != null && old == null) {
                    layoutChanged = true;
                }
                if (old != null && !layoutChanged) {
                    checkProgress(old, q, chapter, slot.getValue());
                }
                continue;
            }
            Node node = node(key, q, chapter, slot.getValue());
            chapter.nodes.put(key, node);
            chapter.include(node.x - node.w / 2, node.y - node.h / 2, node.w, node.h);
            if (node.complete()) {
                chapter.done++;
            }
            if (node.state == State.PENDING) {
                chapter.pending++;
            }
        }
        if (visibility == EnumQuestVisibility.COMPLETED && !complete
            || visibility == EnumQuestVisibility.UNLOCKED && !unlocked
            || !editor && BQ_Settings.hideLockedQuestLines && shown == 0 && !BQ_Settings.viewMode) {
            return;
        }
        if (previous != null) {
            if (cached == null || shown != cached.nodes.size()) {
                layoutChanged = true;
                return;
            }
            model.chapters.put(id, cached);
            return;
        }
        NBTTagCompound art = EditClient.visuals.getCompoundTag("art." + id);
        for (String key : new TreeSet<String>(art.func_150296_c())) {
            Decoration decoration = new Decoration(key, art.getCompoundTag(key));
            chapter.art.add(decoration);
            chapter.include(decoration.x, decoration.y, decoration.w, decoration.h);
        }
        model.chapters.put(id, chapter);
        chapter.nodes.forEach(model.nodes::putIfAbsent);
    }

    // DatabaseEvent.Update carries a database type, but no quest IDs or config/progress distinction.
    static final class Inputs {

        final String name, description;
        final boolean main;
        final int x, y, width, height;
        final Map<UUID, IQuest.RequirementType> requirements = new HashMap<>();
        final List<DBEntry<ITask>> tasks;
        final List<DBEntry<IReward>> rewards;
        final boolean[] done;
        final Object[] values;
        EnumQuestState state;
        String research;

        Inputs(IQuest quest, IQuestLineEntry rect) {
            name = quest.getProperty(NativeProps.NAME);
            description = quest.getProperty(NativeProps.DESC);
            main = quest.getProperty(NativeProps.MAIN);
            x = rect.getPosX();
            y = rect.getPosY();
            width = rect.getSizeX();
            height = rect.getSizeY();
            tasks = new ArrayList<>(
                quest.getTasks()
                    .getEntries());
            rewards = new ArrayList<>(
                quest.getRewards()
                    .getEntries());
            done = new boolean[tasks.size()];
            values = new Object[tasks.size()];
        }

        boolean sameLayout(Node old, IQuest quest, IQuestLineEntry rect) {
            if (x != rect.getPosX() || y != rect.getPosY()
                || width != rect.getSizeX()
                || height != rect.getSizeY()
                || !Objects.equals(name, quest.getProperty(NativeProps.NAME))
                || !Objects.equals(description, quest.getProperty(NativeProps.DESC))
                || main != quest.getProperty(NativeProps.MAIN)
                || old.hidden != (quest.getProperty(NativeProps.VISIBILITY) == EnumQuestVisibility.HIDDEN)
                || old.repeatable != (quest.getProperty(NativeProps.REPEAT_TIME) >= 0)
                || !requirements.keySet()
                    .equals(quest.getRequirements())) {
                return false;
            }
            for (var entry : requirements.entrySet()) {
                if (entry.getValue() != quest.getRequirementType(entry.getKey())) {
                    return false;
                }
            }
            BigItemStack icon = quest.getProperty(NativeProps.ICON);
            if (icon == null || icon.getBaseStack() == null) {
                return old.icon == null;
            }
            return old.icon != null && old.icon.stackSize == icon.stackSize
                && old.icon.isItemEqual(icon.getBaseStack())
                && ItemStack.areItemStackTagsEqual(old.icon, icon.getBaseStack());
        }
    }

    private void checkProgress(Node old, IQuest quest, Chapter chapter, IQuestLineEntry rect) {
        Inputs inputs = old.inputs;
        if (!inputs.sameLayout(old, quest, rect)) {
            layoutChanged = true;
            return;
        }
        try {
            if (unchanged(old, quest)) {
                return;
            }
        } catch (RuntimeException | LinkageError ex) {
            // Retry through the normal adapter, which isolates failing task and research providers.
            Modern.LOG.debug("Cannot compare quest {}", old.id, ex);
        }
        Node update = node(old.id, quest, chapter, rect);
        if (!Objects.equals(old.hint, update.hint)) {
            layoutChanged = true;
        }
        changes.add(update);
    }

    private boolean unchanged(Node old, IQuest quest) {
        Inputs inputs = old.inputs;
        if (inputs.state != quest.getState(player)
            || inputs.state == EnumQuestState.COMPLETED && (!old.rewards.isEmpty() || !old.choices.isEmpty())
                && (old.state == State.CLAIMED) != quest.hasClaimed(user)
            || !inputs.tasks.equals(
                quest.getTasks()
                    .getEntries())
            || !inputs.rewards.equals(
                quest.getRewards()
                    .getEntries())
            || !Objects.equals(old.hint, ResearchHints.describe(old.id, inputs.research, user))) {
            return false;
        }
        for (int i = 0; i < inputs.tasks.size(); i++) {
            ITask task = inputs.tasks.get(i)
                .getValue();
            if (inputs.done[i] != (task.isComplete(user) || task.ignored(user))
                || !Objects.deepEquals(inputs.values[i], progress(task))) {
                return false;
            }
        }
        for (Choice choice : old.choices) {
            if (!(quest.getRewards()
                .getValue(choice.index) instanceof RewardChoice reward)
                || choice.selected != reward.getSelecton(user)) {
                return false;
            }
        }
        return true;
    }

    private Node node(UUID id, IQuest q, Chapter chapter, IQuestLineEntry rect) {
        Node n = new Node();
        n.inputs = new Inputs(q, rect);
        n.id = id;
        n.chapter = chapter.id;
        n.w = Math.max(1, rect.getSizeX());
        n.h = Math.max(1, rect.getSizeY());
        n.x = rect.getPosX() + n.w / 2;
        n.y = rect.getPosY() + n.h / 2;
        n.name = QuestTranslation.translateQuestName(id, q);
        // Formatted BQ translations expand %n to CRLF on Windows.
        n.description = QuestTranslation.translateQuestDescription(id, q)
            .replace("\r\n", "\n")
            .replace('\r', '\n');
        n.icon = item(q.getProperty(NativeProps.ICON));
        n.hidden = q.getProperty(NativeProps.VISIBILITY) == EnumQuestVisibility.HIDDEN;
        n.repeatable = q.getProperty(NativeProps.REPEAT_TIME) >= 0;
        NBTTagCompound style = EditClient.visuals.getCompoundTag(id.toString());
        String shape = style.getString("shape");
        n.styled = !shape.isEmpty() && !shape.equals("AUTO");
        if (n.styled) {
            n.shape = Shape.valueOf(shape);
        } else if (q.getProperty(NativeProps.MAIN)) {
            n.shape = Shape.HEX;
        } else {
            n.shape = Preferences.current.palette().shape;
        }
        if (n.shape == Shape.AUTO) {
            n.shape = Shape.CIRCLE;
        }
        if (!style.getString("texture")
            .isEmpty()) {
            n.texture = new ResourceLocation(style.getString("texture"));
        }
        String research = Preferences.session.research.getOrDefault(id, style.getString("hint"));
        n.inputs.research = research;
        n.hint = research;
        try {
            n.hint = ResearchHints.describe(id, research, user);
        } catch (RuntimeException | LinkageError e) {
            Modern.LOG.warn("Research provider failed for {}", id, e);
        }
        for (UUID parent : q.getRequirements()) {
            IQuest.RequirementType type = q.getRequirementType(parent);
            n.inputs.requirements.put(parent, type);
            if (type != IQuest.RequirementType.HIDDEN || editor) {
                n.parents.add(parent);
            }
            if (type == IQuest.RequirementType.NORMAL || editor
                || type == IQuest.RequirementType.IMPLICIT && BQ_Settings.alwaysDrawImplicit) {
                n.wires.add(parent);
            }
        }
        StringBuilder text = new StringBuilder(n.name).append(' ')
            .append(n.description)
            .append(' ')
            .append(chapter.name)
            .append(' ')
            .append(n.hint);
        if (n.icon != null) {
            text.append(' ')
                .append(n.icon.getDisplayName());
        }
        for (DBEntry<ITask> entry : n.inputs.tasks) {
            int slot = n.count++;
            ITask task = entry.getValue();
            boolean done = task.isComplete(user) || task.ignored(user);
            n.inputs.done[slot] = done;
            if (done) {
                n.done++;
            }
            try {
                Object progress = progress(task);
                n.inputs.values[slot] = progress instanceof int[]values ? values.clone() : progress;
                describeTask(n, entry, done, progress);
                List<String> extra = task.getTextsForSearch();
                if (extra != null) {
                    extra.forEach(
                        s -> text.append(' ')
                            .append(s));
                }
            } catch (RuntimeException | LinkageError ex) {
                Modern.LOG.warn("Use native BQ task panel for {}", id, ex);
                n.tasks.add(
                    new Row(
                        entry.getID(),
                        task.getFactoryID()
                            .toString(),
                        null,
                        false,
                        done));
            }
        }
        for (DBEntry<IReward> entry : n.inputs.rewards) {
            describeReward(n, entry);
        }
        n.tasks.forEach(
            row -> text.append(' ')
                .append(row.title));
        n.rewards.forEach(
            row -> text.append(' ')
                .append(row.title));
        for (Choice choice : n.choices) {
            for (Row option : choice.options) {
                text.append(' ')
                    .append(option.title);
            }
        }
        n.search = EnumChatFormatting.getTextWithoutFormattingCodes(text.toString())
            .toLowerCase(Locale.ROOT);
        n.inputs.state = q.getState(player);
        switch (n.inputs.state) {
            case LOCKED:
                n.state = State.LOCKED;
                break;
            case UNCLAIMED:
                n.state = State.PENDING;
                break;
            case REPEATABLE:
                n.state = State.REPEAT;
                break;
            case COMPLETED:
                n.state = (!n.rewards.isEmpty() || !n.choices.isEmpty()) && q.hasClaimed(user) ? State.CLAIMED
                    : State.COMPLETE;
                break;
            default:
                n.state = n.done > 0 || n.state == State.ACTIVE ? State.ACTIVE : State.AVAILABLE;
        }
        return n;
    }

    private Object progress(ITask task) {
        return task instanceof TaskProgressableBase<?>base ? base.getUsersProgress(user) : null;
    }

    private void describeTask(Node n, DBEntry<ITask> entry, boolean done, Object progress) {
        ITask task = entry.getValue();
        String name = QuestTranslation.translate(task.getUnlocalisedName());
        int index = entry.getID();
        int[] values = progress instanceof int[] ? (int[]) progress : new int[0];
        for (int value : values) {
            if (value > 0) {
                n.state = State.ACTIVE;
            }
        }
        if (task instanceof ITaskItemInput) {
            List<BigItemStack> items = ((ITaskItemInput) task).getItemInputs();
            for (int i = 0; i < items.size(); i++) {
                ItemStack stack = item(items.get(i));
                String amount = (i < values.length ? values[i] : 0) + "/" + stack.stackSize;
                n.tasks.add(new Row(index, stack.getDisplayName() + "  " + amount, stack, false, done));
            }
            if (!items.isEmpty()) {
                return;
            }
        }
        if (task instanceof TaskFluid) {
            List<FluidStack> fluids = ((TaskFluid) task).requiredFluids;
            for (int i = 0; i < fluids.size(); i++) {
                FluidStack fluid = fluids.get(i);
                String amount = (i < values.length ? values[i] : 0) + "/" + fluid.amount + " mB";
                n.tasks.add(new Row(index, fluid.getLocalizedName() + "  " + amount, null, false, done));
            }
            if (!fluids.isEmpty()) {
                return;
            }
        }
        if (task instanceof TaskHunt) {
            name += "  " + ((TaskHunt) task).idName + " " + progress + "/" + ((TaskHunt) task).required;
        }
        if (progress instanceof Number && ((Number) progress).longValue() > 0) {
            n.state = State.ACTIVE;
        }
        n.tasks.add(new Row(index, name, null, task instanceof TaskCheckbox, done));
    }

    private void describeReward(Node node, DBEntry<IReward> entry) {
        IReward reward = entry.getValue();
        int index = entry.getID();
        try {
            if ("betterquestingmodern:research_points".equals(
                reward.getFactoryID()
                    .toString())) {
                var data = reward.writeToNBT(new NBTTagCompound());
                String points = data.getInteger("points") + (data.getBoolean("halfPoint") ? ".5" : "");
                node.rewards.add(new Row(index, Paint.tr("researchPoints"), Paint.RESEARCH, "+" + points));
                return;
            }
            if (reward instanceof RewardScoreboard score) {
                String title = score.score;
                int icon = Paint.REWARD;
                if ("QuantumMerit".equals(title)) {
                    icon = Paint.MERIT;
                    title = Paint.tr("merit");
                } else if ("QuantumResearch".equals(title)) {
                    icon = Paint.RESEARCH;
                    title = Paint.tr("researchPoints");
                }
                String sign = !score.relative ? "=" : score.value >= 0 ? "+" : "";
                node.rewards.add(new Row(index, title, icon, sign + score.value));
                return;
            }
            if (reward instanceof RewardChoice rewardChoice) {
                var choice = new Choice(index, rewardChoice.getSelecton(user));
                node.choices.add(choice);
                describeItems(index, rewardChoice.getItemOutputs(), choice.options);
                return;
            }
            if (reward instanceof IRewardItemOutput output) {
                List<BigItemStack> items = output.getItemOutputs();
                if (!items.isEmpty()) {
                    describeItems(index, items, node.rewards);
                    return;
                }
            }
            node.rewards
                .add(new Row(index, QuestTranslation.translate(reward.getUnlocalisedName()), null, false, false));
        } catch (RuntimeException | LinkageError ex) {
            Modern.LOG.warn("Use native BQ reward panel for {}", node.id, ex);
            node.rewards.add(
                new Row(
                    index,
                    reward.getFactoryID()
                        .toString(),
                    null,
                    false,
                    false));
        }
    }

    private static void describeItems(int index, List<BigItemStack> items, List<Row> rows) {
        for (BigItemStack value : items) {
            ItemStack stack = item(value);
            // Keep missing entries in place. BQ identifies a choice by its position in the original list.
            String title = stack == null ? Paint.tr("missingItem") : stack.getDisplayName() + " x" + stack.stackSize;
            rows.add(new Row(index, title, stack, false, false));
        }
    }

    private static ItemStack item(BigItemStack value) {
        if (value == null || value.getBaseStack() == null) {
            return null;
        }
        ItemStack stack = value.getBaseStack()
            .copy();
        stack.stackSize = value.stackSize;
        return stack;
    }
}
