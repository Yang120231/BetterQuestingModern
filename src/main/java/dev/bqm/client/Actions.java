package dev.bqm.client;

import static dev.bqm.client.Paint.*;
import static dev.bqm.client.QuestModel.*;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.item.ItemStack;

import betterquesting.api.questing.IQuest;
import betterquesting.network.handlers.NetQuestAction;
import betterquesting.questing.QuestDatabase;
import bq_standard.network.handlers.NetRewardChoice;
import bq_standard.network.handlers.NetTaskCheckbox;
import bq_standard.rewards.RewardChoice;
import cpw.mods.fml.common.Loader;

final class Actions {

    private static final Set<UUID> pending = new HashSet<>();
    private static final Map<UUID, Selection> selecting = new HashMap<>();
    private static long submitted, until;

    private static final class Selection {

        final int reward, option;
        final long expires = System.currentTimeMillis() + 8000;

        Selection(int reward, int option) {
            this.reward = reward;
            this.option = option;
        }

        boolean confirmed(Node node) {
            for (Choice choice : node.choices) {
                if (choice.index == reward) {
                    return choice.selected == option;
                }
            }
            return false;
        }
    }

    static void reset() {
        pending.clear();
        selecting.clear();
        submitted = until = 0;
    }

    static void tick() {
        // NetRewardChoice updates the BQ database before the next quest view refresh.
        if (!selecting.isEmpty()) {
            selecting.entrySet()
                .removeIf(entry -> {
                    Node node = ClientProxy.model.nodes.get(entry.getKey());
                    Selection request = entry.getValue();
                    if (node == null || node.state != State.PENDING || request.confirmed(node)) {
                        return true;
                    }
                    if (System.currentTimeMillis() >= request.expires) {
                        ClientProxy.notice("timeout");
                        return true;
                    }
                    return false;
                });
        }
        if (pending.isEmpty()) {
            return;
        }
        pending.removeIf(id -> {
            IQuest quest = QuestDatabase.INSTANCE.get(id);
            return quest != null && !quest.canClaimBasically(MC.thePlayer);
        });
        if (pending.isEmpty()) {
            ClientProxy.notice("claimed");
        } else if (System.currentTimeMillis() > until) {
            ClientProxy.notice("timeout");
            pending.clear();
        }
    }

    static boolean busy(Node node) {
        return pending.contains(node.id) || selecting.containsKey(node.id);
    }

    static void choose(Node node, Choice choice, int option) {
        IQuest quest = QuestDatabase.INSTANCE.get(node.id);
        if (node.state != State.PENDING || busy(node)
            || choice.selected == option
            || quest == null
            || !quest.canClaimBasically(MC.thePlayer)) {
            return;
        }
        if (!(quest.getRewards()
            .getValue(choice.index) instanceof RewardChoice reward) || option < 0
            || option >= choice.options.size()
            || option >= reward.choices.size()) {
            ClientProxy.invalidate();
            return;
        }
        var value = reward.choices.get(option);
        ItemStack shown = choice.options.get(option).item;
        if (value == null || shown == null
            || !shown.isItemEqual(value.getBaseStack())
            || shown.stackSize != value.stackSize
            || !ItemStack.areItemStackTagsEqual(shown, value.getBaseStack())) {
            ClientProxy.invalidate();
            return;
        }
        NetRewardChoice.requestChoice(node.id, choice.index, option);
        selecting.put(node.id, new Selection(choice.index, option));
    }

    static void claim(Node node) {
        if (node.needsChoice()) {
            ClientProxy.notice("chooseFirst");
            return;
        }
        collect(Collections.singleton(node), true);
    }

    static void collectOrdinary(Collection<Node> quests) {
        collect(quests, false);
    }

    private static void collect(Collection<Node> quests, boolean allowChoice) {
        List<UUID> ids = new ArrayList<>();
        boolean manual = false;
        for (Node node : quests) {
            if (node.state != State.PENDING || busy(node) || !allowChoice && !node.choices.isEmpty()) {
                continue;
            }
            IQuest quest = QuestDatabase.INSTANCE.get(node.id);
            if (quest == null || !quest.canClaimBasically(MC.thePlayer)) {
                continue;
            }
            if (!quest.canClaim(MC.thePlayer)) {
                manual = true;
                continue;
            }
            ids.add(node.id);
        }
        if (!ids.isEmpty()) {
            pending.addAll(ids);
            until = System.currentTimeMillis() + 8000;
            NetQuestAction.requestClaim(ids);
        }
        ClientProxy.notice(!ids.isEmpty() ? "requested" : manual ? "manual" : "nothing");
    }

    static void submit(Node n, int id) {
        IQuest quest = QuestDatabase.INSTANCE.get(n.id);
        if (quest == null || n.state == State.LOCKED
            || !quest.canSubmit(MC.thePlayer)
            || System.currentTimeMillis() < submitted) {
            ClientProxy.notice(id >= 0 || n.hasOnlyCheckboxes() ? "retryLater" : "unavailable");
            return;
        }
        submitted = System.currentTimeMillis() + 750;
        if (id >= 0) {
            NetTaskCheckbox.requestClick(n.id, id);
        } else {
            NetQuestAction.requestDetect(Collections.singleton(n.id));
        }
        ClientProxy.notice("requested");
    }

    static void recipe(ItemStack item, boolean uses) {
        if (item == null || !Loader.isModLoaded("NotEnoughItems")) {
            ClientProxy.notice("noRecipe");
            return;
        }
        if (!Nei.show(item, uses)) {
            ClientProxy.notice("noRecipe");
        }
    }

    private static final class Nei {

        static boolean show(ItemStack stack, boolean uses) {
            return uses ? codechicken.nei.recipe.GuiUsageRecipe.openRecipeGui("item", stack)
                : codechicken.nei.recipe.GuiCraftingRecipe.openRecipeGui("item", stack);
        }
    }
}
