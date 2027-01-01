package com.flipperx.assist.config;

import com.flipperx.assist.ui.Style;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ModConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH =
            FabricLoader.getInstance().getConfigDir().resolve("bzassist.json");

    public Map<String, String> tokens = new HashMap<>();
    public int hudX = -1;
    public int hudY = 8;
    public boolean loginReminders = true;
    public boolean autocommand = false;
    public boolean autosign = false;
    public String signHelper;
    public boolean supersign = true;
    public boolean gotoButton = false;
    public Map<String, Boolean> menuSwitches = new HashMap<>();
    public Map<String, String> menuKeys = new HashMap<>();
    public boolean blockMisclicks = true;
    public boolean tabFill = true;
    public int tabFills = 0;
    public boolean npcRoute = true;
    public String angle;
    public boolean comebackReminders = true;
    public boolean discordStatus = true;
    public boolean discordNoticed = false;
    public boolean tabFillReset = false;
    public String highlightColor = "#3D8BE8";
    public String highlightShape;
    public Boolean highlightFill;
    public int highlightWidth = 2;
    public String highlightPulse = "MOVES";
    public boolean slotLabels = true;
    public boolean fullHud;
    public boolean reducedMotion;
    public boolean highlightBlue = false;
    public List<String> recentColors = new ArrayList<>();
    public String lastVersion;
    public String updateTried;
    public String updateDir;
    public String install;

    private final transient Set<String> changedTokens = new HashSet<>();

    private static ModConfig instance;

    public static synchronized ModConfig get() {
        if (instance == null) instance = load();
        return instance;
    }

    private static ModConfig load() {
        try {
            if (Files.exists(PATH)) {
                JsonObject o = GSON.fromJson(Files.readString(PATH), JsonObject.class);
                ModConfig c = GSON.fromJson(o, ModConfig.class);
                if (c != null) {
                    if (c.tokens == null) c.tokens = new HashMap<>();
                    if (c.recentColors == null) c.recentColors = new ArrayList<>();
                    if (!c.tabFillReset) {
                        c.tabFill = false;
                        c.tabFillReset = true;
                        c.save();
                    }
                    if (!c.highlightBlue) {
                        if ("#E8A33D".equalsIgnoreCase(c.highlightColor) && "OUTLINE_FILL".equals(c.highlightShape)
                                && c.highlightWidth == 1 && "ALWAYS".equals(c.highlightPulse)) {
                            c.highlightColor = "#3D8BE8";
                            c.highlightWidth = 2;
                        }
                        c.highlightBlue = true;
                        c.save();
                    }
                    return c;
                }
            }
        } catch (Exception ignored) {
        }
        ModConfig fresh = new ModConfig();
        fresh.tabFillReset = true;
        fresh.highlightBlue = true;
        return fresh;
    }

    public boolean npcAngle() {
        return angle == null ? Style.size("camera_npc") == 1 : "npc".equals(angle);
    }

    public synchronized void save() {
        try {
            Files.createDirectories(PATH.getParent());
            Path target = Files.exists(PATH) ? PATH.toRealPath() : PATH;
            mergeTokens(target);
            String json = GSON.toJson(this);
            Path temp = target.resolveSibling("bzassist." + ProcessHandle.current().pid() + ".tmp");
            try {
                Files.writeString(temp, json);
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (Exception e) {
                Files.writeString(target, json);
                Files.deleteIfExists(temp);
            }
            changedTokens.clear();
        } catch (Exception ignored) {
        }
    }

    private void mergeTokens(Path file) {
        try {
            if (!Files.exists(file)) return;
            ModConfig saved = GSON.fromJson(Files.readString(file), ModConfig.class);
            if (saved == null || saved.tokens == null) return;
            Map<String, String> merged = new HashMap<>(saved.tokens);
            for (String uuid : changedTokens) {
                String token = tokens.get(uuid);
                if (token == null) merged.remove(uuid);
                else merged.put(uuid, token);
            }
            tokens = merged;
        } catch (Exception ignored) {
        }
    }

    public static final String[] SIGN_MODES = {"off", "prefill", "clipboard", "supersign"};

    public String signMode() {
        if (!autosign) return "off";
        return "clipboard".equals(signHelper) ? "clipboard" : "prefill";
    }

    public void signMode(String mode) {
        autosign = !"off".equals(mode);
        signHelper = "clipboard".equals(mode) ? "clipboard" : null;
    }

    public synchronized String install() {
        if (install == null || install.length() < 16) {
            install = UUID.randomUUID().toString().replace("-", "");
            save();
        }
        return install;
    }

    public String tokenFor(String uuid) {
        return tokens.get(normalise(uuid));
    }

    public synchronized void setToken(String uuid, String token) {
        tokens.put(normalise(uuid), token);
        changedTokens.add(normalise(uuid));
        save();
    }

    public synchronized void clearToken(String uuid) {
        tokens.remove(normalise(uuid));
        changedTokens.add(normalise(uuid));
        save();
    }

    private static String normalise(String uuid) {
        return uuid == null ? "" : uuid.replace("-", "").toLowerCase();
    }
}
