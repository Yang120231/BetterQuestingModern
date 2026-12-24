package dev.bqm.client;

import static dev.bqm.client.Paint.*;
import static dev.bqm.client.QuestModel.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import betterquesting.client.gui2.GuiQuestLines;
import dev.bqm.Modern;
import dev.bqm.edit.Operation;

public final class ModernScreen extends GuiScreen {

    private static final boolean PROFILE = Boolean.getBoolean("bqm.profile");
    private int frames;
    private long frameTime, worstFrame;
    private static final int RAIL = 20;
    private final Sidebar sidebar = new Sidebar(this);
    private double scaleX, scaleY;
    private Chapter plan;
    private final Research research = new Research();
    private boolean lab;
    private final GuiScreen previous;
    private final Widgets ui = new Widgets();
    final MapRenderer map = new MapRenderer();
    private final Camera camera = map.camera;
    private final Editor editor = new Editor(this);
    private final Detail detail = new Detail(this);
    private final Preferences prefs = Preferences.current;
    private QuestModel model;
    Chapter chapter;
    Menu menu;
    private UUID opened, focus;
    private Search search;
    private Claims claims;
    private boolean editing, hud;
    private int startX, startY, lastX, lastY, grabX, grabY;
    private Drag drag = Drag.NONE;
    private Node pressed;

    private enum Drag {
        NONE,
        PAN,
        BOX,
        EDIT,
        HUD
    }

    public ModernScreen(GuiScreen previous) {
        this.previous = previous;
    }

    @Override
    public void setWorldAndResolution(Minecraft client, int guiWidth, int guiHeight) {
        // Keep the full chapter list readable even with Minecraft's large GUI setting.
        var resolution = new ScaledResolution(client, client.displayWidth, client.displayHeight);
        double pixels = Math.max(1, Math.min(client.displayWidth / 585.0, client.displayHeight / 400.0));
        int bookWidth = (int) Math.round(client.displayWidth / pixels);
        int bookHeight = (int) Math.round(client.displayHeight / pixels);
        scaleX = resolution.getScaledWidth_double() / bookWidth;
        scaleY = resolution.getScaledHeight_double() / bookHeight;
        super.setWorldAndResolution(client, bookWidth, bookHeight);
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        ClientProxy.requestProgress();
        resetDrag();
        if (search != null) {
            search.init(width);
        }
        updateLayout();
        refresh();
    }

    private void updateLayout() {
        sidebar.resize(width, height);
        int left = prefs.pinned ? sidebar.width : RAIL;
        camera.resize(left, 0, width - left - RAIL, height);
        if (model != null) {
            sidebar.update(chapter);
            fit();
        }
    }

    QuestModel book() {
        return model;
    }

    boolean editing() {
        return editing;
    }

    boolean overview() {
        return plan != null;
    }

    boolean researching() {
        return lab;
    }

    private Chapter currentMap() {
        return overview() ? plan : chapter;
    }

    private void fit() {
        Chapter visible = currentMap();
        if (visible != null) {
            if (!editing && !overview()) {
                research.updateMap(visible);
            }
            visible.fit(camera);
        }
    }

    private void refresh() {
        if (model == ClientProxy.model && EditClient.focus == null) {
            return;
        }
        model = ClientProxy.model;
        if (overview()) {
            plan = Expedition.overview(model);
        }
        sidebar.update(null);
        UUID id = EditClient.focus != null && model.chapters.containsKey(EditClient.focus) ? EditClient.focus
            : Preferences.session.chapter;
        if (Objects.equals(id, EditClient.focus)) {
            EditClient.focus = null;
        }
        Chapter next = model.chapters.get(id);
        if (next == null && !model.chapters.isEmpty()) {
            next = model.chapters.values()
                .iterator()
                .next();
        }
        if (next == null) {
            chapter = null;
            plan = null;
            lab = false;
            opened = null;
            editor.clear();
        } else if (chapter == null || !next.id.equals(chapter.id)) {
            select(next);
        } else {
            boolean rearranged = (chapter.route == null) != (next.route == null);
            chapter = next;
            if (rearranged && !overview()) {
                fit();
                camera.tick(false, 1);
            }
            editor.selected.retainAll(chapter.nodes.keySet());
            if (opened != null && !chapter.nodes.containsKey(opened)) {
                opened = null;
            }
        }
        if (editing && (!QuestAdapter.canEdit() || !EditClient.ready)) {
            editing = false;
            ClientProxy.invalidate();
            editor.clear();
            menu = null;
        }
    }

    private void remember() {
        if (chapter != null && !overview() && !researching() && !editing) {
            Preferences.session.views.put(chapter.id, camera.pose(chapter.route != null));
        }
    }

    void select(Chapter next) {
        if (next == null) {
            return;
        }
        remember();
        plan = null;
        lab = false;
        chapter = next;
        Preferences.session.chapter = next.id;
        opened = focus = null;
        editor.selected.clear();
        Camera.Pose pose = Preferences.session.views.get(next.id);
        boolean routed = next.route != null;
        if (pose != null && !editing
            && pose.route == routed
            && (!routed || pose.viewWidth == camera.width && pose.viewHeight == camera.height)) {
            camera.aim(pose.x, pose.y, pose.zoom);
        } else {
            fit();
        }
        camera.tick(false, 1);
        sidebar.update(chapter);
        closePeek();
    }

    void manual() {
        if (overview() || researching()) {
            select(chapter);
        } else {
            closePeek();
        }
    }

    void showResearch() {
        if (editing) {
            ClientProxy.notice("leaveEdit");
            return;
        }
        if (chapter != null) {
            remember();
            plan = null;
            research.open();
            lab = true;
            closePeek();
        }
    }

    void openTopic(Node node) {
        chapter = model.chapters.get(node.chapter);
        opened = node.id;
        Preferences.session.chapter = chapter.id;
    }

    void showOverview() {
        if (editing) {
            ClientProxy.notice("leaveEdit");
            return;
        }
        if (chapter != null) {
            remember();
            lab = false;
            plan = Expedition.overview(model);
            focus = null;
            fit();
            camera.tick(false, 1);
            closePeek();
        }
    }

    void pin() {
        prefs.pinned = !prefs.pinned;
        sidebar.expanded = false;
        updateLayout();
    }

    private void closePeek() {
        if (sidebar.expanded) {
            sidebar.expanded = false;
            sidebar.resize(width, height);
        }
    }

    void jump(Node n) {
        search = null;
        menu = null;
        select(model.chapters.get(n.chapter));
        focus = n.id;
        camera.aim(n.x, n.y, Math.max(chapter.route == null ? 1.25 : .75, camera.zoom));
    }

    private void cycle(int step) {
        if (chapter == null) {
            return;
        }
        List<Chapter> all = new ArrayList<>(model.chapters.values());
        select(all.get(Math.floorMod(all.indexOf(chapter) + step, all.size())));
    }

    void back() {
        if (menu != null) {
            menu = null;
        } else if (search != null) {
            search = null;
        } else if (opened != null) {
            opened = null;
        } else if (claims != null) {
            claims = null;
        } else if (hud) {
            hud = false;
        } else if (editor.parent != null || !editor.selected.isEmpty()) {
            editor.clear();
        } else if (editing) {
            toggleEdit();
        } else if (overview() || researching()) {
            manual();
        } else {
            mc.displayGuiScreen(previous);
        }
        resetDrag();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        remember();
        Preferences.save();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void drawScreen(int mx, int my, float tick) {
        long start = PROFILE ? System.nanoTime() : 0;
        refresh();
        mx = Mouse.getX() * width / mc.displayWidth;
        my = height - 1 - Mouse.getY() * height / mc.displayHeight;
        if (!prefs.pinned && !overlay() && drag == Drag.NONE) {
            if (mx < RAIL && !sidebar.expanded) {
                sidebar.expanded = true;
                sidebar.resize(width, height);
            } else if (mx >= sidebar.width + 3) {
                closePeek();
            }
        }
        camera.tick(prefs.animate, prefs.animationSpeed);
        ui.start(mx, my, width, height);
        Paint.begin();
        try {
            GL11.glScaled(scaleX, scaleY, 1);
            drawBook(mx, my);
            if (System.currentTimeMillis() < ClientProxy.until) {
                int w = Math.min(width - 10, Paint.width(ClientProxy.message) + 20);
                ui.panel((width - w) / 2, height - 21, w, 18);
                center(ClientProxy.message, (width - w) / 2, height - 16, w, ui.theme.accent);
            }
            if (ui.tooltip != null && !ui.tooltip.isEmpty()) {
                drawHoveringText(Arrays.asList(ui.tooltip.split("\n")), mx, my, fontRendererObj);
            }
        } finally {
            Paint.end();
        }
        if (PROFILE) {
            long elapsed = System.nanoTime() - start;
            frameTime += elapsed;
            worstFrame = Math.max(worstFrame, elapsed);
            if (++frames == 120) {
                Modern.LOG
                    .info("Quest GUI CPU (120 frames) mean={} us max={} us", frameTime / 120000, worstFrame / 1000);
                frames = 0;
                frameTime = worstFrame = 0;
            }
        }
    }

    private void drawBook(int mx, int my) {
        Theme t = ui.theme;
        backdrop(width, height, t);
        Chapter visible = currentMap();
        Node hover = null;
        int left = sidebar.width;
        if (researching()) {
            research.draw(ui, this, left, width - RAIL);
        } else if (visible != null) {
            if (!editing && !overview()) {
                research.updateMap(visible);
            }
            if (!overlay() && inside(mx, my)) {
                hover = map.hit(visible, mx, my);
            }
            clip(left, 0, width - left - RAIL, height, width, height);
            try {
                map.render(visible, t, editor.selected, hover, focus, editing);
                if (drag == Drag.BOX) {
                    int x = Math.min(mx, startX), y = Math.min(my, startY);
                    int w = Math.abs(mx - startX), h = Math.abs(my - startY);
                    box(x, y, w, h, alpha(t.accent, .18f));
                    frame(x, y, w, h, t.accent);
                }
            } finally {
                unclip();
            }
            if (hover != null && drag == Drag.NONE) {
                hoverNode(hover);
            }
        } else {
            center(tr("empty"), left + 4, height / 2, width - left - 8, t.muted);
        }
        if (opened == null) {
            detail.reset();
        }
        sidebar.draw(ui);
        toolbar();
        if (opened != null && chapter != null) {
            detail.draw(ui, chapter.nodes.get(opened));
        } else if (claims != null) {
            claims.draw(ui, this);
        } else if (search != null) {
            search.draw(ui, this);
        } else if (menu != null) {
            menu.draw(ui, this::back);
        } else if (hud) {
            ui.modal();
            GL11.glPushMatrix();
            GL11.glScaled(1 / scaleX, 1 / scaleY, 1);
            Tracker.draw((int) Math.ceil(width * scaleX), (int) Math.ceil(height * scaleY), true);
            GL11.glPopMatrix();
            ui.button(width - 78, 6, 72, tr("done"), this::back);
            center(tr("dragHud"), 0, height - 14, width, t.text);
        }
    }

    private void hoverNode(Node node) {
        if (node.blueprint) {
            Research.hoverBlueprint(ui, node.icon);
            return;
        }
        ui.hovered = node.icon;
        ui.tooltip = node.name + "\n" + tr(node.state.name()) + "  " + node.done + "/" + node.count;
        if (node.cross) {
            ui.tooltip += "\n" + tr("cross");
        }
        if (!node.hint.isEmpty()) {
            ui.tooltip += "\n" + tr("research", node.hint);
        }
    }

    private void toolbar() {
        Theme t = ui.theme;
        int x = width - RAIL;
        int step = Math.min(18, (height - 6) / 4);
        box(x, 0, RAIL, height, t.border);
        box(x + 1, 0, RAIL - 1, height, mix(t.panel, t.background, .28f));
        paper(x + 1, 0, RAIL - 1, height);
        tool(0, step, REWARD, "claims", false, this::claims);
        if (model.pending > 0) {
            pendingBadge(width - 9, 1, 9);
        }
        tool(step, step, TRACK, "tracked", false, () -> find(Search.Filter.TRACKED));
        int tracked = Preferences.session.tracked.size();
        if (tracked > 0) {
            label(String.valueOf(tracked), width - 8, 2 * step - 7, 8, t.pending, .75f);
        }
        tool(step * 2, step, INFO, "info", false, this::help);
        box(x + 3, height - step - 1, RAIL - 6, 1, 0x778d8d8d);
        tool(height - step, step, SETTINGS, "settings", false, this::settings);

        if (editing) {
            String help = editor.parent == null ? tr("editHelp", editor.selected.size()) : tr("pickTarget");
            ui.button(sidebar.width + 4, height - 21, 68, tr("editChapter"), this::context);
            text(help, sidebar.width + 76, height - 16, x - sidebar.width - 80, t.pending);
        }
    }

    private void tool(int y, int h, int symbol, String key, boolean active, Runnable action) {
        ui.icon(width - RAIL + 1, y, RAIL - 1, h, symbol, 12, tr(key), active, action);
    }

    private void help() {
        menu = new Menu(tr("info"));
        menu.add(tr("search") + " (Ctrl+F)", this::find);
        menu.add(tr("zoomIn"), () -> {
            menu = null;
            zoom(1);
        });
        menu.add(tr("zoomOut"), () -> {
            menu = null;
            zoom(-1);
        });
        menu.add(tr("fit") + " (Home)", () -> {
            menu = null;
            fit();
        });
        menu.add(tr("tracked"), () -> find(Search.Filter.TRACKED));
        menu.add(tr("previousChapter") + " (PgUp)", () -> {
            menu = null;
            cycle(-1);
        });
        menu.add(tr("nextChapter") + " (PgDn)", () -> {
            menu = null;
            cycle(1);
        });
        menu.add(tr("reset"), () -> {
            menu = null;
            camera.aim(camera.x, camera.y, 1);
        });
        menu.add(tr("close") + " (Esc)", this::back);
    }

    private void zoom(int delta) {
        camera.wheel((int) camera.cx, (int) camera.cy, delta);
    }

    private void context() {
        editor.context((int) camera.cx, (int) camera.cy);
        editor.chapterMenu();
    }

    private void toggleEdit() {
        if (!QuestAdapter.canEdit()) {
            ClientProxy.notice("permission");
            return;
        }
        if (!EditClient.ready) {
            ClientProxy.notice("fallback");
            return;
        }
        manual();
        remember();
        if (!ClientProxy.reload(!editing)) {
            return;
        }
        editing = !editing;
        menu = null;
        editor.clear();
        refresh();
        fit();
        camera.tick(false, 1);
        if (editing && chapter == null) {
            context();
        }
    }

    private void claims() {
        if (chapter == null) {
            ClientProxy.notice("nothing");
            return;
        }
        closePeek();
        claims = new Claims();
    }

    void settings() {
        menu = new Menu(tr("settings"));
        menu.percentage(
            "backgroundTransparency",
            prefs.backgroundTransparency,
            slider -> { prefs.backgroundTransparency = slider.getValueInt(); });
        if (QuestAdapter.canEdit()) {
            menu.add(tr("edit") + " (E)", this::toggleEdit);
        }
        menu.add(tr("pin"), () -> {
            menu = null;
            pin();
        });
        menu.add(tr("save"), () -> {
            remember();
            Preferences.save();
            menu = null;
        });
        Theme t = prefs.palette();
        menu.add(tr(t.line.name()), () -> {
            t.line = Theme.Path.values()[(t.line.ordinal() + 1) % Theme.Path.values().length];
            restyle();
        });
        menu.add(tr("animation") + "  " + tr(prefs.animate ? "on" : "off"), () -> {
            prefs.animate = !prefs.animate;
            settings();
        });
        menu.add(tr("dragHud"), () -> {
            menu = null;
            hud = true;
        });
        menu.add(tr("hudOptions"), this::hudSettings);
        menu.add(tr("native"), () -> {
            menu = null;
            ClientProxy.nativeMode = true;
            mc.displayGuiScreen(new GuiQuestLines(this));
        });
        menu.add(tr("search"), this::find);
    }

    private void restyle() {
        updateLayout();
        ClientProxy.invalidate();
        settings();
    }

    private void hudSettings() {
        Menu m = menu = new Menu(tr("hudOptions"));
        m.field("width", String.valueOf(prefs.hudWidth));
        m.field("limit", String.valueOf(prefs.hudMax));
        m.field("opacity", String.valueOf(Math.round(prefs.hudOpacity * 100)));
        m.add(tr("save"), () -> {
            int w = m.number("width"), count = m.number("limit"), opacity = m.number("opacity");
            prefs.hudWidth = Math.max(72, Math.min(500, w));
            prefs.hudMax = Math.max(1, Math.min(30, count));
            prefs.hudOpacity = Math.max(.05f, Math.min(1, opacity / 100f));
            menu = null;
            Preferences.save();
        });
    }

    private void find() {
        find(Search.Filter.ALL);
    }

    void find(Search.Filter filter) {
        closePeek();
        menu = null;
        claims = null;
        opened = null;
        search = new Search(filter);
        search.init(width);
    }

    private boolean inside(int x, int y) {
        return x >= sidebar.width && y >= 0 && y < height && x < width - RAIL;
    }

    private boolean overlay() {
        return search != null || menu != null || opened != null || claims != null || hud;
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int delta = Integer.signum(Mouse.getEventDWheel());
        if (delta == 0) {
            return;
        }
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int y = height - 1 - Mouse.getEventY() * height / mc.displayHeight;
        if (search != null) {
            search.move(-delta * 2);
        } else if (menu != null) {
            menu.scroll(-delta);
        } else if (opened != null) {
            detail.scroll(-delta);
        } else if (claims != null) {
            claims.scroll(-delta);
        } else if (!hud && x < sidebar.width) {
            sidebar.scroll(-delta);
        } else if (!hud && inside(x, y) && drag == Drag.NONE) {
            if (researching()) {
                research.scroll(-delta);
            } else {
                camera.wheel(x, y, delta);
            }
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        try {
            if (button == 0 && ui.click(x, y)) {
                return;
            }
            if (menu != null) {
                menu.click(x, y, button);
                return;
            }
        } catch (IllegalArgumentException ex) {
            ClientProxy.notice("invalid");
            return;
        }
        if (search != null) {
            search.field.mouseClicked(x, y, button);
            return;
        }
        if (hud) {
            drag = Drag.HUD;
            grabX = Math.max(0, Math.min(prefs.hudWidth, (int) (x * scaleX) - prefs.hudX));
            grabY = Math.max(0, Math.min(32, (int) (y * scaleY) - prefs.hudY));
            return;
        }
        if (opened != null || claims != null || researching() || !inside(x, y)) {
            return;
        }
        startX = lastX = x;
        startY = lastY = y;
        pressed = currentMap() == null ? null : map.hit(currentMap(), x, y);
        if (editing && button != 2) {
            editClick(x, y, button);
        } else if (button == 0 || button == 2) {
            drag = Drag.PAN;
        } else if (pressed != null && !overview() && !pressed.blueprint) {
            Tracker.toggle(pressed.id);
        }
    }

    private void editClick(int x, int y, int button) {
        editor.context(x, y);
        Decoration art = null;
        if (chapter != null && pressed == null) {
            for (Decoration candidate : chapter.art) {
                if (candidate.hit(camera.worldX(x), camera.worldY(y))) {
                    art = candidate;
                }
            }
        }
        if (button == 1) {
            if (pressed != null) {
                editor.questMenu(pressed);
            } else if (art != null) {
                editor.artMenu(art, art.kind);
            } else {
                editor.chapterMenu();
            }
            return;
        }
        if (pressed == null) {
            if (!isCtrlKeyDown()) {
                editor.selected.clear();
            }
            if (isShiftKeyDown()) {
                drag = Drag.BOX;
            } else if (art != null) {
                map.moving = art;
                drag = Drag.EDIT;
            } else {
                drag = Drag.PAN;
            }
        } else if (!editor.link(pressed)) {
            if (isCtrlKeyDown() && editor.selected.remove(pressed.id)) {
                return;
            }
            if (!isCtrlKeyDown() && !editor.selected.contains(pressed.id)) {
                editor.selected.clear();
            }
            editor.selected.add(pressed.id);
            drag = Drag.EDIT;
        }
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long elapsed) {
        if (drag == Drag.PAN) {
            camera.pan(x - lastX, y - lastY);
        } else if (drag == Drag.EDIT) {
            map.dx = editor.snap((x - startX) / camera.zoom);
            map.dy = editor.snap((y - startY) / camera.zoom);
        } else if (drag == Drag.HUD) {
            prefs.hudX = Math.max(0, Math.min((int) (width * scaleX) - prefs.hudWidth, (int) (x * scaleX) - grabX));
            prefs.hudY = Math.max(0, Math.min((int) (height * scaleY) - 36, (int) (y * scaleY) - grabY));
        }
        lastX = x;
        lastY = y;
    }

    @Override
    protected void mouseMovedOrUp(int x, int y, int button) {
        if (menu != null && button == 0) {
            menu.release(x, y);
        }
        if (drag == Drag.PAN && button == 0 && !editing && Math.abs(x - startX) + Math.abs(y - startY) < 4) {
            if (overview()) {
                if (pressed != null) {
                    select(model.chapters.get(pressed.id));
                }
            } else if (pressed != null && pressed.blueprint) {
                Actions.recipe(pressed.icon, false);
            } else {
                opened = focus = pressed == null ? null : pressed.id;
            }
        } else if (drag == Drag.EDIT) {
            editor.move(map.moving, map.dx, map.dy);
        } else if (drag == Drag.BOX && chapter != null) {
            for (Node n : chapter.nodes.values()) {
                double px = camera.screenX(n.x), py = camera.screenY(n.y);
                if (px >= Math.min(startX, x) && px <= Math.max(startX, x)
                    && py >= Math.min(startY, y)
                    && py <= Math.max(startY, y)) {
                    editor.selected.add(n.id);
                }
            }
        }
        resetDrag();
    }

    private void resetDrag() {
        drag = Drag.NONE;
        map.dx = map.dy = 0;
        map.moving = null;
        pressed = null;
    }

    @Override
    protected void keyTyped(char ch, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            back();
        } else if (menu != null) {
            try {
                menu.type(ch, key);
            } catch (IllegalArgumentException ex) {
                ClientProxy.notice("invalid");
            }
        } else if (search != null) {
            if (key == Keyboard.KEY_RETURN) {
                search.choose(this);
            } else if (key == Keyboard.KEY_DOWN || key == Keyboard.KEY_UP) {
                search.move(key == Keyboard.KEY_UP ? -1 : 1);
            } else {
                search.field.textboxKeyTyped(ch, key);
            }
        } else if (key == Keyboard.KEY_F && isCtrlKeyDown()) {
            find();
        } else if ((key == Keyboard.KEY_R || key == Keyboard.KEY_U) && ui.hovered != null) {
            Actions.recipe(ui.hovered, key == Keyboard.KEY_U);
        } else if (!overlay()) {
            mapKey(key);
        }
    }

    private void mapKey(int key) {
        if (key == Keyboard.KEY_PRIOR || key == Keyboard.KEY_NEXT) {
            cycle(key == Keyboard.KEY_NEXT ? 1 : -1);
        } else if (key == Keyboard.KEY_HOME || key == Keyboard.KEY_0 || key == Keyboard.KEY_NUMPAD0) {
            fit();
        } else if (key == Keyboard.KEY_EQUALS || key == Keyboard.KEY_ADD) {
            zoom(1);
        } else if (key == Keyboard.KEY_MINUS || key == Keyboard.KEY_SUBTRACT) {
            zoom(-1);
        } else if (key == Keyboard.KEY_E) {
            toggleEdit();
        } else if (editing && isCtrlKeyDown()) {
            if (key == Keyboard.KEY_Z || key == Keyboard.KEY_Y) {
                editor.execute(key == Keyboard.KEY_Z ? Operation.UNDO : Operation.REDO);
            } else if (key == Keyboard.KEY_D && !editor.selected.isEmpty()) {
                editor.execute(Operation.COPY);
            } else if (key == Keyboard.KEY_A && chapter != null) {
                editor.selected.addAll(chapter.nodes.keySet());
            }
        }
    }
}
