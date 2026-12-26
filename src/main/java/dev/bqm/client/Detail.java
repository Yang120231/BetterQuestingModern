package dev.bqm.client;

import static dev.bqm.client.Paint.*;
import static dev.bqm.client.QuestModel.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import betterquesting.api2.client.gui.misc.GuiRectangle;
import betterquesting.api2.client.gui.misc.TextureSizeHelper;
import betterquesting.api2.client.gui.panels.IGuiPanel;
import betterquesting.api2.client.gui.panels.content.PanelGeneric;
import betterquesting.api2.client.gui.panels.content.PanelTextBox;
import betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import betterquesting.api2.client.gui.resources.textures.SimpleNoUVTexture;
import betterquesting.client.util.GuiTextToggles;
import dev.bqm.Modern;

final class Detail {

    private static final int SLOT = 24;
    private static final int ICON = 16;
    private static final int ICON_INSET = (SLOT - ICON) / 2;
    private static final int LINK_HEIGHT = 18;
    private static final int GROUP_HEADER = 14;
    private static final ResourceLocation CHECKBOX = new ResourceLocation(Modern.ID, "textures/gui/checkbox.png");
    private static final Pattern IMAGE = Pattern
        .compile("\\[img height=([1-9]\\d{0,8})] *([^\\[\\]]+?:[^\\[\\]]+?) *\\[/img]");
    private final ModernScreen screen;
    private int offset, max;
    private int side, firstLink, maxLink;
    private Node cached;
    private final List<Node> parents = new ArrayList<>();
    private final List<Node> children = new ArrayList<>();
    private int lastWidth, descriptionHeight;
    private final List<IGuiPanel> description = new ArrayList<>();

    void reset() {
        side = firstLink = offset = 0;
    }

    Detail(ModernScreen screen) {
        this.screen = screen;
    }

    void scroll(int amount) {
        if (side != 0) {
            firstLink = Math.max(0, Math.min(maxLink, firstLink + amount));
        } else {
            offset = Math.max(0, Math.min(max, offset + amount * 18));
        }
    }

    void draw(Widgets ui, Node node) {
        ui.modal();

        Theme t = ui.theme;
        if (cached != null && !cached.id.equals(node.id)) {
            reset();
        }
        // Match the panel to the screen's parity and give each slot row equal margins.
        int targetWidth = Math.min(ui.width - 18, Math.max(205, ui.width / 3));
        int dividerWidth = ui.width % 2 == 0 ? 2 : 1;
        int half = (targetWidth - 2 - dividerWidth) / 2;
        half -= half % 2;
        int w = 2 + half * 2 + dividerWidth;
        int inner = w - 10;
        float scale = Preferences.current.fontScale;
        int textWidth = (int) (inner / scale);
        if (cached != node || lastWidth != textWidth) {
            resolve(node.parents, parents);
            resolve(node.children, children);
            cached = node;
            lastWidth = textWidth;
            String body = node.hint.isEmpty() ? node.description
                : tr("research", node.hint) + "\n\n" + node.description;
            layoutDescription(body, textWidth, t.text);
        }
        int columns = Math.max(1, (half - 6) / SLOT);
        int taskHeight = slotHeight(node.tasks, columns);
        boolean mixed = !node.choices.isEmpty() && !node.rewards.isEmpty();
        int rewardHeight = slotHeight(node.rewards, columns) + (mixed ? GROUP_HEADER : 0);
        for (Choice choice : node.choices) {
            rewardHeight += GROUP_HEADER + slotHeight(choice.options, columns);
        }
        int gridHeight = Math.max(SLOT, Math.max(taskHeight, rewardHeight));
        int bodyHeight = descriptionHeight == 0 ? 0 : 10 + (int) Math.ceil(descriptionHeight * scale);
        int content = gridHeight + (bodyHeight > 0 ? 1 + bodyHeight : 0);
        int h = Math.min(ui.height - 18, 34 + content);
        h += (ui.height - h) % 2;
        int left = (ui.width - w) / 2;
        int top = (ui.height - h) / 2;
        int right = left + w;
        int taskX = left + 1;
        int middle = taskX + half;
        int rewardX = middle + dividerWidth;
        ui.panel(left, top, w, h);
        box(left + 1, top + 16, w - 2, 1, t.border);
        questIcon(node, left + 4, top + 3, 10, -1, false);
        center(node.name, left + 48, top + 4, w - 96, t.muted);
        symbol(INFO, right - 43, top + 4, 9);
        if (ui.mx >= left && ui.mx < right - 31 && ui.my >= top && ui.my < top + 16) {
            String chapter = screen.book().chapters.get(node.chapter)
                .caption();
            String status = tr(node.state.name()) + "  " + node.done + "/" + node.count;
            if (node.repeatable && node.state != State.REPEAT) {
                status += "  " + tr("REPEAT");
            }
            ui.tooltip = node.name + "\n" + chapter + "\n" + status;
        }
        boolean tracked = Preferences.session.tracked.contains(node.id);
        ui.icon(
            right - 31,
            top + 1,
            15,
            15,
            tracked ? FIXED : PIN,
            10,
            tr(tracked ? "untrack" : "track"),
            false,
            () -> Tracker.toggle(node.id));
        ui.icon(right - 16, top + 1, 15, 15, CROSS, 9, tr("close"), false, screen::back);
        int header = top + 17;
        center(tr("objectives"), taskX + 18, header + 4, half - 36, 0xff6868ff);
        boolean pending = node.state == State.PENDING;
        boolean busy = pending && Actions.busy(node);
        String label = pending && !node.needsChoice() ? tr("claimReward") : tr("rewards");
        if (busy) {
            label = tr("waiting");
        }
        if (pending && !busy && ui.hit(rewardX + 18, header, half - 36, 16, () -> Actions.claim(node))) {
            box(rewardX + 18, header, half - 36, 16, 0x24ffffff);
            ui.tooltip = tr(node.needsChoice() ? "chooseFirst" : "claim");
        }
        center(label, rewardX + 18, header + 4, half - 36, busy ? t.muted : t.pending);
        if (!node.tasks.isEmpty() && !node.complete()
            && node.state != State.LOCKED
            && ui.hit(taskX + 18, header, half - 36, 16, () -> Actions.submit(node, -1))) {
            ui.tooltip = tr(node.hasOnlyCheckboxes() ? "checkProgress" : "submit");
        }
        box(middle, header, dividerWidth, 16, t.border);
        int start = top + 33;
        int bottom = top + h - 1;
        int visible = bottom - start;
        max = Math.max(0, content - visible);
        offset = Math.min(offset, max);
        int gridY = start - offset;
        clip(left + 1, start, w - 2, visible, ui.width, ui.height);
        try {
            int taskY = gridY + (gridHeight - taskHeight) / 2;
            slots(ui, node, node.tasks, null, taskX, taskY, half, columns, start, bottom);
            int rewardY = gridY + (gridHeight - rewardHeight) / 2;
            if (mixed) {
                center(tr("fixedRewards"), rewardX, rewardY + 4, half, t.muted);
                rewardY += GROUP_HEADER;
            }
            if (!node.rewards.isEmpty() || node.choices.isEmpty()) {
                slots(ui, node, node.rewards, null, rewardX, rewardY, half, columns, start, bottom);
                rewardY += slotHeight(node.rewards, columns);
            }
            for (Choice choice : node.choices) {
                if (rewardY > gridY) {
                    box(rewardX + 5, rewardY, half - 10, 1, t.border);
                }
                String title = choice.options.isEmpty() ? tr("missingItem") : tr("pickOne", choice.options.size());
                center(title, rewardX, rewardY + 4, half, choice.ready() ? t.complete : t.pending);
                rewardY += GROUP_HEADER;
                slots(ui, node, choice.options, choice, rewardX, rewardY, half, columns, start, bottom);
                rewardY += slotHeight(choice.options, columns);
            }
            box(middle, gridY, dividerWidth, gridHeight, t.border);
            if (bodyHeight > 0) {
                box(left + 1, gridY + gridHeight, w - 2, 1, t.border);
                drawDescription(left + 5, gridY + gridHeight + 6, scale, start, bottom);
            }
        } finally {
            unclip();
        }
        if (max > 0) {
            int thumb = Math.max(6, visible * visible / content);
            box(right - 4, start + (visible - thumb) * offset / max, 2, thumb, t.muted);
        }
        links(ui, parents, left, header, -1);
        links(ui, children, right, header, 1);
    }

    private void layoutDescription(String body, int width, int color) {
        description.clear();
        descriptionHeight = 0;
        var matcher = IMAGE.matcher(body);
        int from = 0;
        while (matcher.find()) {
            addText(body.substring(from, matcher.start()), width, color);
            var texture = new ResourceLocation(matcher.group(2));
            var size = TextureSizeHelper.getDimension(texture);
            int height = Math.min(
                Integer.parseInt(matcher.group(1)),
                (int) Math.ceil(width * (double) size.getHeight() / size.getWidth()));
            var bounds = new GuiRectangle(0, descriptionHeight + 2, width, height);
            description.add(new PanelGeneric(bounds, new SimpleNoUVTexture(texture, size).maintainAspect(true)));
            descriptionHeight += height + 4;
            from = matcher.end();
        }
        addText(body.substring(from), width, color);
    }

    private void addText(String text, int width, int color) {
        if (text.isEmpty()) {
            return;
        }
        var bounds = new GuiRectangle(0, descriptionHeight, width, 0);
        var panel = new PanelTextBox(bounds, GuiTextToggles.applyMonochromeIfEnabled(text), true, true);
        panel.setColor(new GuiColorStatic(color))
            .enableShadow(true);
        description.add(panel);
        descriptionHeight += panel.getTransform()
            .getHeight();
    }

    private void drawDescription(int x, int y, float scale, int start, int bottom) {
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x, y, 0);
            GL11.glScalef(scale, scale, 1);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            for (IGuiPanel panel : description) {
                var bounds = panel.getTransform();
                float top = y + bounds.getY() * scale;
                if (top < bottom && top + bounds.getHeight() * scale > start) {
                    panel.drawPanel(0, 0, 0);
                }
            }
        } finally {
            GL11.glPopMatrix();
            tint(-1);
        }
    }

    private static int slotHeight(List<Row> items, int columns) {
        return (items.size() + columns - 1) / columns * SLOT;
    }

    private void slots(Widgets ui, Node node, List<Row> items, Choice choice, int x, int y, int w, int columns,
        int start, int bottom) {
        Theme t = ui.theme;
        boolean tasks = items == node.tasks;
        if (items.isEmpty()) {
            if (choice == null) {
                center("-", x, y - 4, w, t.muted);
            }
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            int slotY = y + i / columns * SLOT;
            if (slotY >= bottom) {
                break;
            }
            if (slotY + SLOT <= start) {
                continue;
            }
            int lineSize = Math.min(columns, items.size() - i / columns * columns);
            int slot = x + (w - lineSize * SLOT) / 2 + i % columns * SLOT;
            Row row = items.get(i);
            int hitY = Math.max(slotY, start);
            int hitHeight = Math.min(slotY + SLOT, bottom) - hitY;
            boolean selected = choice != null && choice.selected == i;
            boolean selectable = choice != null && node.state == State.PENDING && row.item != null;
            if (choice != null) {
                chromeSlot(slot + 1, slotY + 1, SLOT - 2, t);
                if (selected) {
                    frame(slot + 1, slotY + 1, SLOT - 2, SLOT - 2, t.complete);
                }
            }
            int option = i;
            Runnable action = selectable ? () -> Actions.choose(node, choice, option)
                : () -> activate(node, row, tasks);
            boolean hot = ui.hit(slot, hitY, SLOT, hitHeight, action);
            if (hot) {
                box(slot, slotY, SLOT, SLOT, 0x24ffffff);
                ui.hovered = row.item;
            }
            int iconX = slot + ICON_INSET;
            int iconY = slotY + ICON_INSET;
            if (row.check) {
                drawCheckbox(ui, node, row, iconX, iconY, hot);
                continue;
            }
            if (hot) {
                ui.tooltip = row.title;
                if (selectable) {
                    ui.tooltip += "\n" + tr(selected ? "selected" : "clickToChoose");
                }
            }
            if (row.item != null) {
                item(row.item, iconX, iconY, ICON);
            } else if (row.sprite >= 0) {
                symbol(row.sprite, iconX, slotY + 1, ICON);
                int size = Math.min(SLOT - 1, BookFont.width(row.amount, 7));
                BookFont.draw(row.amount, slot + (SLOT - size) / 2, slotY + ICON, size, t.text, 7);
            } else if (tasks) {
                questIcon(node, iconX, iconY, ICON, -1);
            } else {
                symbol(REWARD, iconX, iconY, ICON);
            }
            if (row.done || selected || !tasks && choice == null && node.state == State.CLAIMED) {
                symbol(TICK, slot + 14, slotY, 10);
            }
        }
    }

    private static void drawCheckbox(Widgets ui, Node node, Row row, int x, int y, boolean hot) {
        Theme theme = ui.theme;
        int color;
        String tip;
        if (row.done) {
            color = theme.complete;
            tip = "COMPLETE";
        } else if (node.state == State.LOCKED || node.complete()) {
            color = mix(theme.locked, theme.border, .4f);
            tip = node.complete() ? "noConfirmationNeeded" : "checkboxLocked";
        } else {
            color = hot ? theme.text : theme.muted;
            tip = "clickToComplete";
        }
        image(CHECKBOX, x, y, ICON, ICON, color);
        if (hot) {
            ui.tooltip = tr(tip);
        }
    }

    private void activate(Node node, Row row, boolean task) {
        if (row.item != null) {
            Actions.recipe(row.item, false);
        } else if (task && row.check && !row.done && node.state != State.LOCKED && !node.complete()) {
            Actions.submit(node, row.index);
        } else if (!task && node.state == State.PENDING) {
            Actions.claim(node);
        }
    }

    private void resolve(List<UUID> ids, List<Node> targets) {
        targets.clear();
        for (UUID id : ids) {
            Node target = screen.book().nodes.get(id);
            if (target != null) {
                targets.add(target);
            }
        }
    }

    private void links(Widgets ui, List<Node> targets, int edge, int y, int direction) {
        boolean incoming = direction < 0;
        int arrow = incoming ? edge : edge - 18;
        boolean hover = ui.mx >= arrow && ui.mx < arrow + 18 && ui.my >= y && ui.my < y + 16;
        if (targets.isEmpty()) {
            if (side == direction) {
                side = 0;
            }
            return;
        }
        center(incoming ? "◀" : "▶", arrow, y + 4, 18, ui.theme.text);
        if (hover && side != direction) {
            side = direction;
            firstLink = 0;
        }
        if (side != direction) {
            return;
        }
        int w = Math.min(162, Math.min(edge, ui.width - edge) - 4);
        int x = incoming ? edge - w : edge;
        int visible = Math.min(targets.size(), Math.max(1, (ui.height - 30) / LINK_HEIGHT));
        int h = 20 + visible * LINK_HEIGHT;
        int top = Math.min(y - 17, ui.height - h - 4);
        if (!hover && (ui.mx < x || ui.mx >= x + w || ui.my < top || ui.my >= top + h)) {
            side = 0;
            return;
        }
        maxLink = targets.size() - visible;
        firstLink = Math.min(firstLink, maxLink);
        box(arrow, y, 18, 16, 0x20ffffff);
        ui.panel(x, top, w, h);
        text(tr(incoming ? "parents" : "children"), x + 6, top + 5, w - 12, ui.theme.accent);
        for (int i = 0; i < visible; i++) {
            Node target = targets.get(firstLink + i);
            int rowY = top + 17 + i * LINK_HEIGHT;
            if (ui.hit(x + 2, rowY, w - 5, LINK_HEIGHT, () -> {
                screen.jump(target);
                screen.openTopic(target);
            })) {
                box(x + 2, rowY, w - 5, LINK_HEIGHT, 0x28ffffff);
                ui.tooltip = screen.book().chapters.get(target.chapter)
                    .caption() + "\n" + target.name;
            }
            questIcon(target, x + 5, rowY + 2, 14, -1, false);
            text(target.name, x + 23, rowY + 5, w - 30, ui.theme.color(target.state));
        }
        ui.scroll(x + w - 8, top + 17, h - 20, firstLink, targets.size(), visible);
    }
}
