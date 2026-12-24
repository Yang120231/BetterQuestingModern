package dev.bqm.client;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.client.Minecraft;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;

import dev.bqm.Modern;

final class Preferences {

    private static final Gson JSON = new GsonBuilder().setPrettyPrinting()
        .create();
    private static final Path FILE = Paths.get("config", "betterquestingmodern", "client.json");
    static Preferences current = new Preferences();
    static Session session = new Session();

    boolean replaceBook = true;
    boolean pinned;
    boolean animate = true;
    boolean snap = true;
    double minZoom = 0.12;
    double maxZoom = 5;
    float animationSpeed = 12;
    float fontScale = 1;
    float panelOpacity = 0.95f;
    int backgroundTransparency = 36;
    int hudX = 8;
    int hudY = 32;
    int hudMax = 4;
    int hudWidth = 158;
    float hudOpacity = 0.78f;
    private final Theme expedition = new Theme();
    Map<String, Session> sessions = new LinkedHashMap<>();

    static class Session {

        UUID chapter;
        Map<UUID, Camera.Pose> views = new HashMap<>();
        Set<String> collapsedGroups = new LinkedHashSet<>(
            Arrays.asList("resources", "industry", "network", "magic", "endgame", "adventure"));
        Set<UUID> tracked = new LinkedHashSet<>();
        Map<UUID, String> research = new LinkedHashMap<>();
    }

    Theme palette() {
        return expedition;
    }

    float backgroundOpacity() {
        return (100 - backgroundTransparency) / 100f;
    }

    static void load() {
        if (Files.isRegularFile(FILE)) {
            try (Reader input = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
                var config = new JsonParser().parse(input)
                    .getAsJsonObject();
                Preferences p = JSON.fromJson(config, Preferences.class);
                if (p.sessions != null && p.expedition != null) {
                    if (!config.has("expedition") && config.has("themes")
                        && config.get("themes")
                            .isJsonArray()) {
                        var themes = config.getAsJsonArray("themes");
                        if (themes.size() > 0 && themes.get(0)
                            .isJsonObject()) {
                            var industrial = themes.get(0)
                                .getAsJsonObject();
                            p.expedition.line = JSON.fromJson(industrial.get("line"), Theme.Path.class);
                        }
                    }
                    if (p.expedition.line == null) {
                        p.expedition.line = Theme.Path.STRAIGHT;
                    }
                    current = p;
                }
            } catch (Exception e) {
                Modern.LOG.error("Unable to read {}", FILE, e);
                return;
            }
        }
        current.minZoom = Math.max(.04, Math.min(current.minZoom, 1));
        current.maxZoom = Math.min(16, Math.max(current.maxZoom, 1));
        current.hudWidth = Math.max(72, Math.min(500, current.hudWidth));
        current.hudMax = Math.max(1, Math.min(30, current.hudMax));
        current.fontScale = Math.max(.6f, Math.min(2, current.fontScale));
        current.backgroundTransparency = Math.max(0, Math.min(100, current.backgroundTransparency));
        current.animationSpeed = Math.max(1, current.animationSpeed);
        save();
    }

    static void enter(Minecraft mc) {
        String world = mc.isIntegratedServerRunning() ? "local/" + mc.getIntegratedServer()
            .getFolderName()
            : "server/" + (mc.func_147104_D() == null ? mc.getNetHandler()
                .getNetworkManager()
                .getSocketAddress() : mc.func_147104_D().serverIP);
        session = current.sessions.computeIfAbsent(world, key -> new Session());
    }

    static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Path tmp = FILE.resolveSibling("client.tmp");
            try (Writer output = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                JSON.toJson(current, output);
            }
            Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            Modern.LOG.error("Cannot save {}", FILE, e);
        }
    }
}
