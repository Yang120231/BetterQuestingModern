package dev.bqm.client;

import static dev.bqm.client.Paint.*;
import static dev.bqm.client.QuestModel.*;

import java.util.UUID;

final class Tracker {

    static void toggle(UUID id) {
        if (!Preferences.session.tracked.remove(id)) {
            Preferences.session.tracked.add(id);
        }
        Preferences.save();
    }

    static void draw(int width, int height, boolean preview) {
        Preferences p = Preferences.current;
        Theme t = p.palette();
        int w = Math.min(p.hudWidth, width);
        int x = Math.max(0, Math.min(width - w, p.hudX));
        int y = Math.max(0, Math.min(height - 36, p.hudY));
        int count = 0;
        for (UUID id : Preferences.session.tracked) {
            Node n = ClientProxy.model.nodes.get(id);
            if (n == null) {
                continue;
            }
            if (count == p.hudMax || y + 31 > height) {
                break;
            }
            int color = t.color(n.state);
            chromePanel(x, y, w, 30, t);
            box(x + 1, y + 1, w - 2, 28, alpha(t.panel, p.hudOpacity));
            box(x, y, 2, 30, color);
            chromeSlot(x + 4, y + 5, 18, t);
            questIcon(n, x + 5, y + 6, 16, -1);
            text(n.name, x + 25, y + 4, w - 54, t.text);
            text(n.done + "/" + n.count, x + w - 28, y + 4, 28, t.text);
            String progress = tr(n.state.name());
            if (!n.complete()) {
                for (Row row : n.tasks) {
                    if (!row.done) {
                        progress = row.title;
                        break;
                    }
                }
            }
            text(progress, x + 25, y + 16, w - 28, t.muted);
            chromeInset(x + 3, y + 27, w - 6, 3, t);
            box(x + 4, y + 28, Math.max(0, (w - 8) * n.done / Math.max(1, n.count)), 1, color);
            y += 32;
            count++;
        }
        if (preview && count == 0) {
            chromePanel(x, y, w, 28, t);
            box(x + 1, y + 1, w - 2, 26, alpha(t.panel, p.hudOpacity));
            center(tr("dragHud"), x, y + 10, w, t.text);
        }
    }
}
