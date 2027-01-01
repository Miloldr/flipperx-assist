package com.flipperx.assist;

import com.flipperx.assist.commands.AssistCommand;
import com.flipperx.assist.config.ModConfig;
import com.flipperx.assist.game.ChatHide;
import com.flipperx.assist.game.Commands;
import com.flipperx.assist.game.Compat;
import com.flipperx.assist.game.GameUtil;
import com.flipperx.assist.game.Locks;
import com.flipperx.assist.game.GotoButton;
import com.flipperx.assist.game.ModCompat;
import com.flipperx.assist.game.Hooks;
import com.flipperx.assist.game.Location;
import com.flipperx.assist.game.ScreenReader;
import com.flipperx.assist.game.MenuKeys;
import com.flipperx.assist.hud.AssistHud;
import com.flipperx.assist.hud.GhostText;
import com.flipperx.assist.hud.ProfitPops;
import com.flipperx.assist.mixin.SignEditScreenAccessor;
import com.flipperx.assist.net.AssistSocket;
import com.flipperx.assist.net.Hosts;
import com.flipperx.assist.net.Tpm;
import com.flipperx.assist.net.DiscordPresence;
import com.flipperx.assist.net.Lag;
import com.flipperx.assist.net.Reports;
import com.flipperx.assist.net.StatusCheck;
import com.flipperx.assist.net.VersionCheck;
import com.flipperx.assist.port.Port;
import com.flipperx.assist.screen.Flex;
import com.flipperx.assist.screen.SettingsScreen;
import com.flipperx.assist.ui.Style;
import com.flipperx.assist.screen.HeldMenu;
import com.flipperx.assist.screen.Report;
import com.flipperx.assist.screen.ReportScreen;
import com.flipperx.assist.update.Updater;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;


import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.Event;

import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.util.Util;


import java.net.URI;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.gui.screens.ChatScreen;

public class AssistClient implements ClientModInitializer {

    private volatile long tickEveryMs = 2000;

    private static AssistClient instance;
    private static final AssistState STATE = new AssistState();

    private ModConfig config;
    private AssistSocket socket;
    private Tpm tpm;

    private KeyMapping startKey;
    private KeyMapping stopKey;
    private KeyMapping commandKey;
    private KeyMapping passiveKey;
    private KeyMapping unlockKey;
    private final Map<String, JsonObject> helpers = new HashMap<>();
    private final Set<String> helpersStopped = new HashSet<>();
    private String helpersNote;
    private final List<String> serverCommands = new CopyOnWriteArrayList<>();
    private boolean settingsPending;
    private boolean showHelpers;
    private boolean accessDue;
    private boolean accessPending;
    private String accessArea = "unknown";
    private boolean loginDismissed;
    private long openLoginUntil;
    private int filledSign;
    private String sentCommand;
    private long sentCommandAt;
    private static final long RESEND_AFTER_MS = 3_000;
    private static final int TAB_CHIP_USES = 3;

    private volatile String authUuid = "";
    private volatile boolean authSent = false;
    private long lastTickAt = 0;
    private int lastScreenHash = 0;
    private long authConnection = -1;
    private String pendingLinkUuid;
    private boolean linkSent;
    private boolean wasInWorld;
    private long leftWorldAt;
    private static final long WORLD_GONE_MS = 15_000;
    private boolean authBlocked;
    private static final long RELINK_MS = 30_000;
    private static final long STOP_RESEND_MS = 60_000;
    private long relinkUntil;
    private static final long SLOW_MS = 3_000;
    private static final long SILENT_MS = 10_000;
    private static final long SILENT_SPREAD_MS = 3_000;
    private static final long UNANSWERED_MS = 30_000;
    private long silentLimit = SILENT_MS;
    private long stopHeldUntil;
    private final Reports reports = new Reports();
    private final Lag lag = new Lag();
    private int reportedContext;
    private int acceptedContext;
    private String acceptedSlotName;
    private Map<Integer, String> reportedSlotNames = new HashMap<>();
    private boolean forceReport;
    private boolean discardStep;
    private final AtomicBoolean flushQueued = new AtomicBoolean();
    private static final long MENU_QUIET_NS = TimeUnit.MILLISECONDS.toNanos(8);
    private static final long MENU_HOLD_NS = TimeUnit.MILLISECONDS.toNanos(40);
    private static final long MENU_STUCK_NS = TimeUnit.SECONDS.toNanos(1);
    private static final long FILLER_HOLD_MS = 300;
    private long fillerSince;
    private static final ScheduledExecutorService FLUSH_TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "bzassist-flush");
        t.setDaemon(true);
        return t;
    });
    private volatile long menuPacketAt;
    private volatile long menuHeldSince;
    private int heldHash;
    private int drawnHash;
    private int lastShape;
    private int reportedShape;
    private long shapeSince;
    private long recheckAt;
    private String lastMenuTitle = "";
    private AbstractContainerScreen<?> signMenu;
    private HeldMenu keptMenu;
    private long gotoMissedAt;
    private Screen coveredSign;
    private long coverUntil;
    private long coverSince;
    private static final long COVER_MS = 1_500;
    private static final long CLICK_ANSWER_MS = 3_000;
    private AbstractContainerScreen<?> clickedMenu;
    private long clickedAt;
    private long clickedKeepMs;
    private boolean clickedOnStep;
    private int lastClickSlot = -1;
    private long signMenuClosedAt;
    private JsonObject clickToReport;
    private String lastClickedName = "";
    private Prefetch prefetch;
    private final DiscordPresence presence = new DiscordPresence();
    private JsonObject lastPresence;
    private boolean presenceAway;
    private String sentPresenceResult;
    private long sentPresenceGeneration = -1;
    private static final long PREFETCH_TTL_MS = 15_000;
    private int clickedSlot = -1;
    private int clickedHash;
    private int clickedContext;
    private long aheadSeq = -1;
    private static final long GOTO_HOLD_MS = 1_500;
    private String flipPrice;
    private int flipView;
    private Screen flipFilled;

    private record Target(AssistState.Step step, String on, String title, boolean prefix,
                          List<String> names, boolean inv, String after) {}

    private record Prefetch(Target target, int from, long until, List<Target> rest) {}
    private long authAt;
    private boolean justLinked;
    private boolean introFromServer;
    private Connection gameConnection;
    private boolean greeted;
    private long greetAt;
    private static final long GREET_AFTER_MS = 3_000;
    private static final long GREET_WAIT_MS = 10_000;
    private Report lastSummary;
    private long summaryOpenUntil;
    private long summaryAt;
    private int summaryReopens;
    private Report lastPassive;
    private Report page;
    private long pageOpenUntil;
    private int pageReopens;
    private long passiveOpenUntil;
    private long passiveAt;
    private int passiveReopens;
    private static final long SUMMARY_WAIT_MS = 60_000;
    private static final long SUMMARY_SETTLE_MS = 800;
    private static final int SUMMARY_REOPENS = 3;
    private static final long FIRST_REMINDER_MS = 2 * 60_000;
    private static final long REMINDER_EVERY_MS = 20 * 60_000;
    private long nextReminderAt;
    private static final long VERSION_CHECK_DELAY_MS = 10_000;
    private static final long PRUNE_EVERY_MS = 60_000;
    private long pruneAt;
    private static final long VERSION_CHECK_EVERY_MS = 6 * 60 * 60_000;
    private static final long VERSION_RETRY_MIN_MS = 60_000;
    private static final long VERSION_RETRY_MAX_MS = 30 * 60_000;
    private static final long VERSION_RECONNECT_MS = 10 * 60_000;
    private long versionCheckAt;
    private long versionCheckedAt;
    private long versionRetryMs = VERSION_RETRY_MIN_MS;
    private long versionGeneration = -1;
    private boolean versionChecking;
    private String announcedVersion;
    private boolean notedVersion;
    private final AtomicBoolean updating = new AtomicBoolean();
    private String installTried;
    private static final long STATUS_FIRST_MS = 5_000;
    private static final long STATUS_EVERY_MS = 3 * 60_000;
    private static final long STATUS_OPEN_MS = 60_000;
    private static final long STATUS_RETRY_MAX_MS = 15 * 60_000;
    private long statusCheckAt;
    private long statusRetryMs = STATUS_OPEN_MS;
    private boolean statusChecking;
    private boolean statusWasConnected;
    private String statusShownKey;

    public static AssistClient get() {
        return instance;
    }

    public static AssistState state() {
        return STATE;
    }

    public static void slotClicked(Slot slot) {
        slotClicked(slot, false);
    }

    public static void keyClicked(Slot slot) {
        slotClicked(slot, true);
    }

    private static void slotClicked(Slot slot, boolean byKey) {
        AssistClient client = instance;
        if (client == null) return;
        MenuKeys.clicked(slot);
        String raw = GameUtil.rawName(slot.getItem());
        client.lastClickedName = GameUtil.strip(raw).trim();
        GotoButton.clicked(GameUtil.screenTitle(), raw, slot.getItem());
        AssistState.Step step = STATE.step();
        if (STATE.running() && STATE.current() && step.isClick() && step.takes(slot.index)) {
            STATE.targetClicked(slot.index);
            client.clickedSlot = slot.index;
            client.clickedHash = client.screenHash();
            client.clickedContext = client.screenContext();
            client.noteClick(slot.index, true, step.keepMs());
            if (client.lag.on()) client.lag.click(true, slot.index);
        } else {
            client.clickedSlot = -1;
            client.noteClick(slot.index, false, 0);
            if (STATE.running() && client.lag.on()) client.lag.click(false, slot.index);
        }
        JsonObject o = new JsonObject();
        o.addProperty("slot", slot.index);
        o.addProperty("name", raw);
        o.addProperty("view_id", System.identityHashCode(GameUtil.currentScreen()));
        if (byKey) o.addProperty("key", true);
        client.clickToReport = o;
        client.forceReport = true;
        if (STATE.running() && client.lag.on()) client.lag.due(true);
        Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().player != null) client.maybeReport();
        });
    }

    public static void menuChanged() {
        AssistClient client = instance;
        if (client == null) return;
        long now = System.nanoTime();
        client.menuPacketAt = now;
        if (STATE.running() && client.lag.on()) client.lag.packet();
        if (!client.flushQueued.compareAndSet(false, true)) return;
        client.menuHeldSince = now;
        FLUSH_TIMER.schedule(client::flushWhenQuiet, MENU_QUIET_NS, TimeUnit.NANOSECONDS);
    }

    private void flushWhenQuiet() {
        long now = System.nanoTime();
        long wait = Math.min(MENU_QUIET_NS - (now - menuPacketAt), MENU_HOLD_NS - (now - menuHeldSince));
        if (wait > 0) {
            FLUSH_TIMER.schedule(this::flushWhenQuiet, wait, TimeUnit.NANOSECONDS);
            return;
        }
        if (STATE.running() && lag.on()) lag.due(false);
        Minecraft.getInstance().execute(() -> {
            flushQueued.set(false);
            if (Minecraft.getInstance().player != null) maybeReport();
        });
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        config = ModConfig.get();
        socket = new AssistSocket(Hosts::socket, STATE, Minecraft.getInstance()::execute, this::onMessage);
        tpm = new Tpm(socket);

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("bzassist", "general"));
        startKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bzassist.start", Compat.keyboard(), Compat.KEY_LBRACKET,
                category));
        stopKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bzassist.stop", Compat.keyboard(), Compat.KEY_RBRACKET,
                category));
        commandKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bzassist.command", Compat.keyboard(), Compat.KEY_B,
                category));
        passiveKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bzassist.passive", Compat.keyboard(), Compat.KEY_SEMICOLON,
                category));
        unlockKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bzassist.unlock", Compat.keyboard(), Compat.KEY_O,
                category));

        Style.restore();
        Port.get().registerHud(Identifier.fromNamespaceAndPath("bzassist", "panel"),
                graphics -> {
                    Screen open = GameUtil.shownScreen();
                    if (open instanceof AbstractContainerScreen || open instanceof AbstractSignEditScreen) {
                        return;
                    }
                    if (open == null || open instanceof ChatScreen) AssistHud.renderDepositHotbar(graphics, STATE);
                    AssistHud.render(graphics, STATE);
                    ProfitPops.render(graphics);
                });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
                AssistCommand.register(dispatcher));

        Identifier chatPhase = Identifier.fromNamespaceAndPath("bzassist", "chat");
        ClientReceiveMessageEvents.ALLOW_GAME.addPhaseOrdering(chatPhase, Event.DEFAULT_PHASE);
        ClientReceiveMessageEvents.ALLOW_GAME.register(chatPhase, (message, overlay) -> {
            if (overlay) return true;
            String line = message.getString();
            GotoButton.chat(line);
            if (STATE.linked()) {
                JsonObject o = new JsonObject();
                o.addProperty("type", "chat");
                o.addProperty("line", line);
                socket.send(o);
            }
            return !(CoflPause.active() && ChatHide.hide(line));
        });

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);

        Updater.init(config.updateTried, config.updateDir);
        if (Updater.lateVersion() != null) {
            config.updateTried = Updater.lateVersion();
            config.updateDir = Updater.installedDir();
            config.save();
        }
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> installOnExit());
        Runtime.getRuntime().addShutdownHook(new Thread(this::installOnExit, "bzassist-update"));
    }

    private void onTick(Minecraft client) {
        Location.update(client);
        if (client.player == null) {
            long now = System.currentTimeMillis();
            if (wasInWorld) leftWorldAt = now;
            wasInWorld = false;
            signMenu = null;
            clickedMenu = null;
            coveredSign = null;
            if (leftWorldAt > 0 && now - leftWorldAt > WORLD_GONE_MS) {
                socket.close();
                STATE.reset();
                pendingLinkUuid = null;
                linkSent = false;
                authSent = false;
                leftWorldAt = 0;
                nextReminderAt = 0;
            }
            return;
        }
        wasInWorld = true;
        leftWorldAt = 0;
        var open = GameUtil.currentScreen();
        if (open != null && !(open instanceof ChatScreen)) sentCommand = null;
        Connection connection = client.player.connection.getConnection();
        if (connection != gameConnection) {
            gameConnection = connection;
            greeted = false;
            loginDismissed = false;
            nextReminderAt = 0;
            greetAt = 0;
        }
        String uuid = currentUuid();
        if (!authUuid.isEmpty() && !uuid.equals(authUuid)) {
            socket.close();
            STATE.reset();
            Locks.clear();
            relinkUntil = 0;
            stopHeldUntil = 0;
            authSent = false;
            authBlocked = false;
            pendingLinkUuid = null;
            linkSent = false;
            authUuid = uuid;
        }
        if (authConnection != socket.generation()) {
            authSent = false;
            linkSent = false;
            reports.reset();
            silentLimit = SILENT_MS + ThreadLocalRandom.current().nextLong(SILENT_SPREAD_MS);
            discardStep = false;
            prefetch = null;
            aheadSeq = -1;
            clickedSlot = -1;
        }
        boolean skyBlock = Location.skyBlock();
        if (!socket.connected()) {
            lastPresence = null;
            presenceAway = false;
            presence.clear();
        } else if (!skyBlock) {
            if (!presenceAway) presence.clear();
            presenceAway = true;
        } else if (presenceAway) {
            presenceAway = false;
            if (config.discordStatus && lastPresence != null) presence.update(lastPresence);
        }
        reportPresence();
        if (skyBlock) {
            checkVersion(client);
            checkStatus(client);
            remindLogin(uuid);
            greet(uuid);
        }
        maybeOpenSettings(client);
        if (authBlocked) return;
        if (config.tokenFor(uuid) == null && pendingLinkUuid == null) {
            STATE.status("Sign in with /assist login for Bazaar tips and profit history.");
        } else if (skyBlock || pendingLinkUuid != null) {
            socket.connect();
        }
        if (socket.connected()) {
            authConnection = socket.generation();
            if (pendingLinkUuid != null && !linkSent) sendLink();
            if (pendingLinkUuid == null && !authSent) {
                String token = config.tokenFor(uuid);
                if (token != null) sendAuth(uuid, token);
            }
        }

        if (authSent && !STATE.linked() && System.currentTimeMillis() - authAt > 15_000) {
            socket.close();
        }
        while (startKey.consumeClick()) if (skyBlock) start();
        while (stopKey.consumeClick()) if (skyBlock) stop();
        while (commandKey.consumeClick()) if (skyBlock) sendStepCommand(client);
        while (passiveKey.consumeClick()) if (skyBlock) passive("");
        if (skyBlock) {
            fillSign();
            fillFlipSign();
        }

        maybeOpenSummary();
        if (!flushQueued.get() || System.nanoTime() - menuHeldSince > MENU_STUCK_NS) maybeReport();
        sendLag(false);
    }

    private void sendLag(boolean now) {
        if (!lag.on() || !authSent || !socket.connected()) return;
        JsonObject o = lag.take(now);
        if (o == null) return;
        o.addProperty("fps", Minecraft.getInstance().getFps());
        socket.send(o);
    }

    private void checkVersion(Minecraft client) {
        long now = System.currentTimeMillis();
        if (versionCheckAt == 0) {
            versionCheckAt = now + VERSION_CHECK_DELAY_MS;
            return;
        }
        if (socket.connected() && socket.generation() != versionGeneration) {
            versionGeneration = socket.generation();
            if (versionCheckedAt > 0 && now - versionCheckedAt > VERSION_RECONNECT_MS) {
                versionCheckAt = Math.min(versionCheckAt, now);
            }
        }
        if (now >= pruneAt) {
            pruneAt = now + PRUNE_EVERY_MS;
            Updater.pruneAgain();
        }
        if (versionChecking || now < versionCheckAt) return;
        versionChecking = true;
        noteVersion();
        VersionCheck.fetch(client::execute, this::announceUpdate, this::versionChecked);
    }

    private void checkStatus(Minecraft client) {
        long now = System.currentTimeMillis();
        boolean connected = socket.connected();
        if (statusCheckAt == 0) statusCheckAt = now + STATUS_FIRST_MS;
        if (statusWasConnected && !connected) statusCheckAt = Math.min(statusCheckAt, now + STATUS_FIRST_MS);
        statusWasConnected = connected;
        if (statusChecking || now < statusCheckAt) return;
        statusChecking = true;
        CompletableFuture<StatusCheck.Incident> asked;
        try {
            asked = StatusCheck.fetch("bzassist/" + VersionCheck.current());
        } catch (RuntimeException e) {
            statusChecked(false, null);
            return;
        }
        asked.whenComplete((open, error) -> client.execute(() -> statusChecked(error == null, open)));
    }

    private void statusChecked(boolean ok, StatusCheck.Incident open) {
        statusChecking = false;
        long now = System.currentTimeMillis();
        if (!ok) {
            statusCheckAt = now + statusRetryMs;
            statusRetryMs = Math.min(statusRetryMs * 2, STATUS_RETRY_MAX_MS);
            return;
        }
        statusRetryMs = STATUS_OPEN_MS;
        statusCheckAt = now + (open != null || !socket.connected() ? STATUS_OPEN_MS : STATUS_EVERY_MS);
        STATE.incident(open);
        if (open != null) {
            if (!open.key().equals(statusShownKey)) chat(incidentLine(open));
            statusShownKey = open.key();
            return;
        }
        if (statusShownKey == null) return;
        chat(Component.empty()
                .append(Component.literal("Resolved: ").withStyle(ChatFormatting.GREEN))
                .append("everything is back up."));
        statusShownKey = null;
    }

    private static Component incidentLine(StatusCheck.Incident incident) {
        ChatFormatting color = "downtime".equals(incident.severity()) ? ChatFormatting.RED : ChatFormatting.YELLOW;
        return Component.empty()
                .append(Component.literal(incident.label() + ": ").withStyle(color))
                .append(incident.text() + " ")
                .append(Chat.link(Chat.shortUrl(StatusCheck.PAGE), StatusCheck.PAGE));
    }

    private void versionChecked(boolean ok) {
        versionChecking = false;
        long now = System.currentTimeMillis();
        if (ok) {
            versionCheckedAt = now;
            versionCheckAt = now + VERSION_CHECK_EVERY_MS;
            versionRetryMs = VERSION_RETRY_MIN_MS;
        } else {
            versionCheckAt = now + versionRetryMs;
            versionRetryMs = Math.min(versionRetryMs * 2, VERSION_RETRY_MAX_MS);
        }
    }

    private void noteVersion() {
        if (notedVersion) return;
        notedVersion = true;
        String now = VersionCheck.current();
        if (Updater.failure() != null) {
            chat(Component.literal("FlipperX failed to update automatically, ")
                    .append(Chat.link("[download]", VersionCheck.page()))
                    .append(" and replace the old mod manually."));
        } else if (Updater.lateVersion() != null) {
            chat("Version " + Updater.lateVersion() + " is installed and runs the next time you start Minecraft.");
        } else if (config.lastVersion != null && VersionCheck.compare(now, config.lastVersion) > 0) {
            chat("Updated to " + now + ".");
        }
        if (!now.equals(config.lastVersion)) {
            config.lastVersion = now;
            config.save();
        }
    }

    private void announceUpdate(VersionCheck.Release release) {
        if (release.version().equals(announcedVersion)) return;
        announcedVersion = release.version();
        if (release.version().equals(Updater.pendingVersion())) return;
        if (release.version().equals(Updater.lateVersion())) return;
        if (Updater.failure() != null) return;
        MutableComponent line = Component.literal("Version " + release.version() + " is out, you have "
                + VersionCheck.current() + ". ");
        if (Updater.available() && release.installable()) {
            chat(line.append(Chat.button("[Update]", "/assist update"))
                    .append(" downloads it now, and it installs when you close Minecraft."));
        } else {
            chat(line.append("Download it from ")
                    .append(Chat.link(Chat.shortUrl(release.page()), release.page()))
                    .append(" and replace the old jar in your mods folder."));
        }
    }

    public void update() {
        if (!updating.compareAndSet(false, true)) {
            chat("Already downloading the update.");
            return;
        }
        VersionCheck.latest().whenComplete((release, error) -> {
            if (error != null || release == null) {
                updating.set(false);
                chat("Could not reach the server to check for a new version.");
                return;
            }
            String current = VersionCheck.current();
            if (VersionCheck.compare(release.version(), current) <= 0) {
                updating.set(false);
                chat("You have the latest version, " + current + ".");
                return;
            }
            if (release.version().equals(Updater.lateVersion())) {
                updating.set(false);
                chat(release.version() + " is already installed. Restart Minecraft to use it.");
                return;
            }
            if (release.version().equals(Updater.pendingVersion())) {
                updating.set(false);
                chat(release.version() + " is already downloaded. It installs when you close Minecraft.");
                return;
            }
            chat("Downloading " + release.version() + "...");
            Updater.download(release).whenComplete((done, failure) -> {
                updating.set(false);
                if (failure == null) {
                    chat("Downloaded " + release.version() + ". It installs when you close Minecraft "
                            + "and runs the next time you start it.");
                } else {
                    chat(Component.literal("Could not update (" + Updater.reason(failure) + "). Download it from ")
                            .append(Chat.link(Chat.shortUrl(release.page()), release.page()))
                            .append(" and replace the old jar in your mods folder."));
                }
            });
        });
    }

    private synchronized void installOnExit() {
        Updater.pruneAgain();
        String version = Updater.pendingVersion();
        if (version == null || version.equals(installTried)) return;
        installTried = version;
        try {
            config.updateTried = version;
            config.updateDir = Updater.installedDir();
            config.save();
        } catch (RuntimeException ignored) {
        }
        Updater.install();
    }

    private void remindLogin(String uuid) {
        if (loginDismissed || !config.loginReminders || config.tokenFor(uuid) != null || pendingLinkUuid != null) {
            nextReminderAt = 0;
            return;
        }
        long now = System.currentTimeMillis();
        if (nextReminderAt == 0) {
            nextReminderAt = now + FIRST_REMINDER_MS;
        } else if (now >= nextReminderAt) {
            sendLoginReminder(now);
        }
    }

    private void sendLoginReminder(long now) {
        nextReminderAt = now + REMINDER_EVERY_MS;
        chat(Component.literal("Sign in for live Bazaar tips and profit history.")
                .append(Component.literal("\nNo Microsoft sign-in or code needed.\n").withStyle(net.minecraft.ChatFormatting.GRAY))
                .append(Chat.button("[Open " + Hosts.home() + "]", "/assist login open"))
                .append(" ")
                .append(Chat.button("[Not now]", "/assist reminders later").withStyle(net.minecraft.ChatFormatting.GRAY)));
    }

    public void dismissLogin() {
        if (config.tokenFor(currentUuid()) != null || loginDismissed) return;
        loginDismissed = true;
        chat("When you're ready, run /assist login.");
    }

    private void greet(String uuid) {
        if (greeted) return;
        long now = System.currentTimeMillis();
        if (greetAt == 0) greetAt = now + GREET_AFTER_MS;
        if (now < greetAt) return;
        boolean token = config.tokenFor(uuid) != null;
        if (token && !STATE.linked() && !authBlocked && now < greetAt + GREET_WAIT_MS) return;
        greeted = true;
        if (STATE.running() || STATE.resumePending() || pendingLinkUuid != null || authBlocked) return;
        if (token) {
            chat(startLine(STATE.linked() ? "Ready. " : ""));
        } else if (config.loginReminders && !loginDismissed) {
            sendLoginReminder(now);
        }
    }

    private String startLine(String before) {
        return "§a" + before + "Press §e" + startKey.getTranslatedKeyMessage().getString()
                + "§a to start, §e" + stopKey.getTranslatedKeyMessage().getString() + "§a to stop"
                + (passiveKey == null || passiveKey.isUnbound() ? "."
                        : ", §e" + keyName(passiveKey) + "§a to start passive.");
    }

    private String startAgain() {
        return "Press " + startKey.getTranslatedKeyMessage().getString() + " to start again.";
    }

    private void sendStepCommand(Minecraft client) {
        if (!autocommandOn() || client.player == null || GameUtil.currentScreen() != null) return;
        if (!STATE.running()) return;
        AssistState.Step step = STATE.step();
        long now = System.currentTimeMillis();
        String why = !STATE.current() || "wait".equals(step.kind()) && step.label().isEmpty() ? Style.text("command.loading", "The next step is still loading.")
                : !step.isCommand() || !Commands.sends(step.text()) ? Style.text("command.none", "This step has no command.")
                : step.text().equals(sentCommand) && now - sentCommandAt < RESEND_AFTER_MS ? Style.text("command.sent", "Already sent.") : null;
        if (why != null) {
            STATE.notice(why, 2000);
            return;
        }
        sentCommand = step.text();
        sentCommandAt = now;
        client.player.connection.sendCommand(step.text());
    }

    public String autocommandKey() {
        if (!autocommandOn() || commandKey.isUnbound()) return null;
        return commandKey.getTranslatedKeyMessage().getString();
    }

    public String tabCommand(String typed) {
        if (!Location.skyBlock() || !STATE.running() || !STATE.current()) return null;
        AssistState.Step step = STATE.step();
        if (!tabFillOn() && !step.fill()) return null;
        if (!step.isCommand() || !GhostText.owns(typed, step.text())) return null;
        return "/" + step.text();
    }

    public boolean tabChip() {
        if (!tabFillOn()) return STATE.step().isCommand() && STATE.step().fill();
        return config.tabFills < TAB_CHIP_USES;
    }

    public void tabFilled() {
        if (config.tabFills >= TAB_CHIP_USES) return;
        config.tabFills++;
        config.save();
    }

    public void setAutocommand(boolean on) {
        if (on && !allowed("autocommand")) {
            premium("autocommand");
            return;
        }
        if (config.autocommand == on) return;
        config.autocommand = on;
        config.save();
        helperChanged("autocommand", on);
    }

    public void signMode(String mode) {
        if (!"off".equals(mode) && !allowed("autosign")) {
            premium("autosign");
            return;
        }
        boolean superSign = "supersign".equals(mode);
        if (superSign ? config.supersign : !config.supersign && mode.equals(config.signMode())) return;
        config.supersign = superSign;
        if (!superSign) config.signMode(mode);
        config.save();
        helperChanged("autosign", signHelperOn());
    }

    public void setGoto(boolean on, Screen back) {
        if (on && !allowed("goto")) {
            premium("goto");
            return;
        }
        if (config.gotoButton == on) return;
        if (!on) {
            config.gotoButton = false;
            config.save();
            helperChanged("goto", false);
            GotoButton.clear();
            return;
        }
        Compat.setScreen(new ConfirmScreen(yes -> {
            if (yes) {
                config.gotoButton = true;
                config.save();
                helperChanged("goto", true);
            }
            Compat.setScreen(back);
        }, Component.literal("Go to item after cancel?"),
                Component.literal("After you cancel a buy order, a button left of Go Back closes the menu "
                        + "and runs the bazaar search for that item. This is a gray area. Hypixel may count "
                        + "it as macroing and ban the account. Are you sure?"),
                Component.literal("Turn it on"), Component.literal("Cancel")));
    }

    public void setMenuSwitch(String id, boolean on) {
        if (on && !allowed(id)) {
            premium(id);
            return;
        }
        config.menuSwitches.put(id, on);
        config.save();
        helperChanged(id, on);
    }

    public boolean gotoOn() {
        return config.gotoButton && allowed("goto") && Location.skyBlock();
    }

    public boolean misclickOn() {
        return config.blockMisclicks && Location.skyBlock();
    }

    public void setMisclick(boolean on) {
        if (config.blockMisclicks == on) return;
        config.blockMisclicks = on;
        config.save();
        helperChanged("misclick", on);
    }

    public void reportMisclick(int slot, AssistState.Step step, int button, boolean passed, String how) {
        if (!STATE.linked() || !socket.connected()) return;
        JsonObject o = new JsonObject();
        o.addProperty("type", "misclick");
        o.addProperty("slot", slot);
        o.addProperty("target", step.slot());
        o.addProperty("label", step.label());
        o.addProperty("button", button);
        o.addProperty("passed", passed);
        o.addProperty("how", how);
        socket.send(o);
    }

    public static JsonObject gotoReport(Screen screen) {
        AssistClient client = instance;
        return client == null ? null : GotoButton.report(screen, client.gotoOn());
    }

    public static boolean gotoPress(AbstractContainerScreen<?> menu, double mouseX, double mouseY, int button,
                                    String how) {
        AssistClient client = instance;
        if (client == null) return false;
        GotoButton.Shown shown = GotoButton.at(menu, mouseX, mouseY, client.gotoOn());
        if (shown == null) return false;
        if (button == 0 || button == 1) client.go(menu, shown.slot(), shown.name(), how);
        return true;
    }

    public static boolean gotoClick(AbstractContainerScreen<?> menu, Slot slot, ContainerInput input) {
        AssistClient client = instance;
        if (client == null) return false;
        GotoButton.Shown button = GotoButton.shown(menu, client.gotoOn());
        if (button == null || button.slot() != slot) return false;
        if (input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE) client.go(menu, slot, button.name(), "slot");
        return true;
    }

    public static void gotoMissed(Screen screen, AbstractContainerScreen<?> menu) {
        AssistClient client = instance;
        if (client == null || !STATE.linked() || !client.socket.connected()) return;
        long now = System.currentTimeMillis();
        if (now - client.gotoMissedAt < 1000) return;
        client.gotoMissedAt = now;
        JsonObject o = new JsonObject();
        o.addProperty("type", "goto");
        o.addProperty("name", GotoButton.pending());
        o.addProperty("how", "missed");
        o.addProperty("screen", screen == null ? "none" : screen.getClass().getName());
        o.addProperty("menu", menu == null ? "none" : menu.getClass().getName());
        o.addProperty("on", client.gotoOn());
        o.addProperty("title", GameUtil.screenTitle());
        o.addProperty("running", STATE.running());
        client.socket.send(o);
    }

    private void go(AbstractContainerScreen<?> menu, Slot slot, String name, String how) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        AssistState.Step step = STATE.step();
        String text = STATE.running() && STATE.current() && step.isClick() && step.slot() == slot.index
                && step.text().startsWith("bz ") ? step.text() : "bz " + name;
        if (STATE.linked() && socket.connected()) {
            JsonObject o = new JsonObject();
            o.addProperty("type", "goto");
            o.addProperty("name", name);
            o.addProperty("how", how);
            o.addProperty("sent", text);
            o.addProperty("title", GameUtil.screenTitle());
            o.addProperty("running", STATE.running());
            socket.send(o);
        }
        slotClicked(slot);
        maybeReport();
        GotoButton.went(name);
        long now = System.currentTimeMillis();
        keptMenu = new HeldMenu(menu, GOTO_HOLD_MS, now, now);
        mc.player.closeContainer();
        mc.player.connection.sendCommand(text);
    }

    public boolean signHelperOn() {
        return config.autosign || config.supersign;
    }

    public void tabFill(boolean on) {
        if (on && !allowed("tab_fill")) {
            premium("tab_fill");
            return;
        }
        config.tabFill = on;
        config.save();
        helperChanged("tab_fill", on);
    }

    public void helperChanged(String helper, boolean on) {
        if (!STATE.linked() || !socket.connected()) return;
        JsonObject o = new JsonObject();
        o.addProperty("type", "helper");
        o.addProperty("helper", helper);
        o.addProperty("on", on);
        if ("autosign".equals(helper)) o.addProperty("mode", config.supersign ? "supersign" : config.signMode());
        socket.send(o);
    }

    public void premium(String feature) {
        if (!STATE.linked() || !socket.connected()) {
            if (feature != null) refuseHelper(feature);
            else chat("§e" + STATE.status());
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("type", "premium");
        if (feature != null) o.addProperty("feature", feature);
        socket.send(o);
    }

    public void help() {
        if (!STATE.linked() || !socket.connected()) {
            printHelp();
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("type", "help");
        socket.send(o);
    }

    public String helpersNote() {
        return helpersNote;
    }

    public boolean allowed(String helper) {
        JsonObject h = helpers.get(helper);
        return h == null || !h.has("allowed") || h.get("allowed").getAsBoolean();
    }

    public String helperText(String helper, String key) {
        JsonObject h = helpers.get(helper);
        return h != null && h.has(key) && h.get(key).isJsonPrimitive() ? h.get(key).getAsString() : null;
    }

    public void refuseHelper(String helper) {
        String line = helperText(helper, "refused");
        if (line != null) chat(line);
    }

    private boolean autocommandOn() {
        return config.autocommand && allowed("autocommand");
    }

    private boolean autosignOn() {
        return config.autosign && allowed("autosign");
    }

    private boolean superSignOn() {
        return config.supersign && allowed("autosign");
    }

    public boolean tabFillOn() {
        return config.tabFill && allowed("tab_fill");
    }

    private void helpers(JsonObject msg) {
        if (!msg.has("helpers") || !msg.get("helpers").isJsonObject()) return;
        helpersNote = msg.has("note") && msg.get("note").isJsonPrimitive() ? msg.get("note").getAsString() : null;
        for (Map.Entry<String, JsonElement> e : msg.getAsJsonObject("helpers").entrySet()) {
            if (!e.getValue().isJsonObject()) continue;
            String helper = e.getKey();
            helpers.put(helper, e.getValue().getAsJsonObject());
            boolean chosen = switch (helper) {
                case "autosign" -> signHelperOn();
                case "autocommand" -> config.autocommand;
                case "goto" -> config.gotoButton;
                case "tab_fill" -> config.tabFill;
                default -> MenuKeys.switched(helper);
            };
            if (allowed(helper)) {
                helpersStopped.remove(helper);
            } else if (chosen && helpersStopped.add(helper)) {
                String line = helperText(helper, "stopped");
                if (line != null) chat(line);
            }
        }
    }

    public String accessArea() {
        return accessArea;
    }

    public void helpersMenu() {
        settingsPending = true;
        showHelpers = true;
    }

    public void settings() {
        settingsPending = true;
        showHelpers = false;
    }

    private void maybeOpenSettings(Minecraft client) {
        if (GameUtil.currentScreen() != null) return;
        if (accessPending) {
            accessPending = false;
            if (accessDue && STATE.linked() && Location.skyBlock() && !STATE.running())
                Compat.setScreen(SettingsScreen.access());
        } else if (settingsPending) {
            settingsPending = false;
            Compat.setScreen(showHelpers ? SettingsScreen.helpers() : new SettingsScreen());
        }
    }

    public String lastMenuTitle() {
        return lastMenuTitle;
    }

    public static void signOpening() {
        AssistClient client = instance;
        if (client == null) return;
        client.coveredSign = null;
        client.coverSince = 0;
        Screen screen = GameUtil.shownScreen();
        if (GameUtil.handler() != null) {
            client.lastMenuTitle = GameUtil.screenTitle().toLowerCase(Locale.ROOT);
        }
        client.signMenu = screen instanceof AbstractContainerScreen<?> menu ? menu
                : screen == null && client.clickedLately(client.clickedMenu) ? client.clickedMenu : null;
        client.signMenuClosedAt = Compat.screen() instanceof HeldMenu held ? held.closedAt()
                : screen == null ? System.currentTimeMillis() : 0;
    }

    public static void menuClosing() {
        AssistClient client = instance;
        if (client == null) return;
        if (Compat.screen() instanceof HeldMenu held) {
            held.closed();
            client.keptMenu = held;
            return;
        }
        if (!Location.skyBlock() || !STATE.running()) return;
        if (!(GameUtil.currentScreen() instanceof AbstractContainerScreen<?> menu)) return;
        long keep = client.keepFor(menu);
        if (keep <= 0) return;
        client.lastMenuTitle = GameUtil.screenTitle().toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        client.keptMenu = new HeldMenu(menu, keep, now, now);
    }

    private void noteClick(int slot, boolean onStep, long keepMs) {
        AbstractContainerScreen<?> menu = GameUtil.currentScreen() instanceof AbstractContainerScreen<?> m ? m : null;
        boolean again = !onStep && slot == lastClickSlot && clickedLately(menu);
        if (!again) {
            clickedOnStep = onStep;
            clickedKeepMs = keepMs;
        }
        lastClickSlot = slot;
        clickedMenu = menu;
        clickedAt = System.currentTimeMillis();
    }

    private boolean clickedLately(AbstractContainerScreen<?> menu) {
        return menu != null && menu == clickedMenu && System.currentTimeMillis() - clickedAt < CLICK_ANSWER_MS;
    }

    private long keepFor(AbstractContainerScreen<?> menu) {
        if (!clickedLately(menu)) return 0;
        Prefetch p = prefetch;
        boolean sign = clickedOnStep && superSignOn() && p != null && "sign".equals(p.target().on())
                && System.currentTimeMillis() <= p.until()
                && titleMatches(p.target(), GameUtil.screenTitle().toLowerCase(Locale.ROOT));
        return sign ? HeldMenu.SIGN_MS : clickedKeepMs;
    }

    public static void menuClosed() {
        if (instance != null) instance.keptMenu = null;
    }

    public static Screen screenFor(Screen screen) {
        AssistClient client = instance;
        if (client != null && STATE.running() && client.lag.on()) client.lag.screen();
        if (screen != null || client == null) return screen;
        HeldMenu kept = client.keptMenu;
        client.keptMenu = null;
        return kept != null ? kept : client.afterSign();
    }

    private Screen afterSign() {
        AbstractContainerScreen<?> menu = signMenu;
        if (menu == null || !(Compat.screen() instanceof AbstractSignEditScreen sign)) return null;
        signMenu = null;
        Minecraft mc = Minecraft.getInstance();
        AssistState.Step step = STATE.step();
        if (mc.player == null || !Location.skyBlock() || !STATE.running() || !STATE.current()
                || !step.isSign() || step.text().isEmpty() || step.signOf().what().isEmpty()
                || !step.signOf().opensFrom(lastMenuTitle)) return null;
        String[] lines = ((SignEditScreenAccessor) sign).bzassist$getMessages();
        if (lines == null || lines.length == 0 || lines[0] == null) return null;
        return step.text().equalsIgnoreCase(lines[0].trim()) ? new HeldMenu(menu, HeldMenu.SIGN_MS, signMenuClosedAt, waitSince()) : null;
    }

    public static Screen covering(Screen screen) {
        AssistClient client = instance;
        if (client == null || screen == null || client.coveredSign != screen) return null;
        if (client.signMenu == null || System.currentTimeMillis() > client.coverUntil) {
            client.coveredSign = null;
            return null;
        }
        return client.signMenu;
    }

    public static long coverSince() {
        return instance == null ? 0 : instance.coverSince;
    }

    private long waitSince() {
        long now = System.currentTimeMillis();
        return coverSince > 0 && now - coverSince <= COVER_MS ? coverSince : now;
    }

    public static void uncover() {
        if (instance != null) instance.coveredSign = null;
    }

    public static void signOpened() {
        AssistClient client = instance;
        if (client == null || !Location.skyBlock() || client.fillFlipSign()) return;
        if (!client.superSignOn()) return;
        if (!(GameUtil.currentScreen() instanceof AbstractSignEditScreen)) return;
        client.maybePrefetch();
        client.fillSign();
        if (!STATE.running() || !client.clickedLately(client.signMenu)
                || !(GameUtil.currentScreen() instanceof AbstractSignEditScreen sign)) return;
        client.coveredSign = sign;
        client.coverSince = System.currentTimeMillis();
        client.coverUntil = client.coverSince + COVER_MS;
        ScreenMouseEvents.allowMouseClick(sign).register((screen, event) -> covering(screen) == null);
    }

    private void fillSign() {
        boolean close = superSignOn();
        if (!(close || autosignOn()) || !STATE.running() || !STATE.current()) return;
        if (!(GameUtil.currentScreen() instanceof AbstractSignEditScreen screen)) return;
        AssistState.Step step = STATE.step();
        String text = step.text();
        if (!step.isSign() || text.isEmpty() || !step.signOf().opensFrom(lastMenuTitle)
                || (close && step.signOf().what().isEmpty())) return;
        int context = screenContext();
        if (context == filledSign || context != acceptedContext) return;
        filledSign = context;
        if (!close && "clipboard".equals(config.signMode())) {
            Minecraft.getInstance().keyboardHandler.setClipboard(text);
            return;
        }
        String[] lines = ((SignEditScreenAccessor) screen).bzassist$getMessages();
        if (Port.get().signLine(screen) != 0 || lines == null || lines.length == 0
                || (lines[0] != null && !lines[0].isEmpty())) return;
        if (!Port.get().fillSign(screen, text)) return;
        if (close && text.equals(lines[0])) {
            maybeReport();
            AbstractContainerScreen<?> menu = signMenu;
            signMenu = null;
            Compat.setScreen(new HeldMenu(menu, HeldMenu.SIGN_MS, signMenuClosedAt, waitSince()));
        }
    }

    private boolean fillFlipSign() {
        String text = flipPrice;
        if (text == null || STATE.running()) return false;
        if (!(GameUtil.currentScreen() instanceof AbstractSignEditScreen screen) || screen == flipFilled) return false;
        boolean close = superSignOn();
        if (!close && !autosignOn()) return false;
        AbstractContainerScreen<?> menu = signMenu;
        if (menu == null || System.identityHashCode(menu) != flipView || !"order options".equals(lastMenuTitle)
                || !"Flip Order".equals(lastClickedName) || !clickedLately(menu)) return false;
        flipFilled = screen;
        if (!close && "clipboard".equals(config.signMode())) {
            Minecraft.getInstance().keyboardHandler.setClipboard(text);
            return true;
        }
        String[] lines = ((SignEditScreenAccessor) screen).bzassist$getMessages();
        if (Port.get().signLine(screen) != 0 || lines == null || lines.length == 0
                || (lines[0] != null && !lines[0].isEmpty())) return false;
        if (!Port.get().fillSign(screen, text)) return false;
        if (close && text.equals(lines[0])) {
            signMenu = null;
            Compat.setScreen(new HeldMenu(menu, HeldMenu.SIGN_MS, signMenuClosedAt, System.currentTimeMillis()));
        }
        return true;
    }

    public void loginReminders(boolean on) {
        loginDismissed = false;
        config.loginReminders = on;
        config.save();
        nextReminderAt = 0;
        chat(on ? "Login reminders are back on."
                : "No more login reminders. /assist reminders on turns them back on.");
    }

    private void maybeOpenPage() {
        if (page == null || pageOpenUntil == 0) return;
        if (System.currentTimeMillis() > pageOpenUntil) pageOpenUntil = 0;
        else if (GameUtil.currentScreen() == null && !STATE.running()) Compat.setScreen(new ReportScreen(page));
    }

    public void pageShown() {
        pageOpenUntil = 0;
    }

    public boolean pagePushedOff() {
        if (page == null || pageReopens >= SUMMARY_REOPENS) return false;
        pageReopens++;
        pageOpenUntil = System.currentTimeMillis() + SUMMARY_WAIT_MS;
        return true;
    }

    public void pageClosed(String id) {
        page = null;
        if (id == null || !STATE.linked() || !socket.connected()) return;
        JsonObject o = new JsonObject();
        o.addProperty("type", "page_closed");
        o.addProperty("id", id);
        socket.send(o);
    }

    private void maybeOpenSummary() {
        maybeOpenPage();
        if (GameUtil.currentScreen() != null) return;
        if (passiveAt >= summaryAt) {
            if (!maybeOpenPassive()) maybeOpenSession();
        } else if (!maybeOpenSession()) {
            maybeOpenPassive();
        }
    }

    private boolean maybeOpenSession() {
        if (lastSummary == null || summaryOpenUntil == 0) return false;
        long now = System.currentTimeMillis();
        if (now > summaryOpenUntil) {
            summaryOpenUntil = 0;
            return false;
        }
        if (now - summaryAt < SUMMARY_SETTLE_MS || GameUtil.currentScreen() != null) return false;
        summaryOpenUntil = 0;
        Compat.setScreen(new ReportScreen(lastSummary));
        return true;
    }

    private boolean maybeOpenPassive() {
        if (lastPassive == null || passiveOpenUntil == 0) return false;
        long now = System.currentTimeMillis();
        if (now > passiveOpenUntil) {
            passiveOpenUntil = 0;
            return false;
        }
        if (now - passiveAt < SUMMARY_SETTLE_MS || GameUtil.currentScreen() != null) return false;
        passiveOpenUntil = 0;
        Compat.setScreen(new ReportScreen(lastPassive));
        return true;
    }

    public void summaryShown() {
        summaryOpenUntil = 0;
    }

    public void passiveShown() {
        passiveOpenUntil = 0;
    }

    public boolean summaryPushedOff() {
        if (lastSummary == null || summaryReopens >= SUMMARY_REOPENS) return false;
        summaryReopens++;
        summaryOpenUntil = System.currentTimeMillis() + SUMMARY_WAIT_MS;
        return true;
    }

    public boolean passivePushedOff() {
        if (lastPassive == null || passiveReopens >= SUMMARY_REOPENS) return false;
        passiveReopens++;
        passiveOpenUntil = System.currentTimeMillis() + SUMMARY_WAIT_MS;
        return true;
    }

    private void maybeReport() {
        if (!STATE.linked() || !authSent || !socket.connected()) return;
        long now = System.currentTimeMillis();
        noteShape(now);
        maybePrefetch();
        int hash = screenHash();
        boolean changed = hash != lastScreenHash;
        AssistState.Step shown = STATE.step();
        if (shown.isClick()) STATE.current(targetMatches(shown, acceptedSlotName));
        boolean pipelined = reports.waiting();
        long silent = reports.silentMs(now);
        if (silent > UNANSWERED_MS || STATE.running() && Math.min(silent, socket.quietMs(now)) > silentLimit) {
            socket.close();
            return;
        }
        STATE.slow(silent > SLOW_MS && (!STATE.showTarget() || screenContext() != acceptedContext));
        if (recheckAt > 0 && now >= recheckAt) {
            recheckAt = 0;
            forceReport = true;
        }
        if (reports.holds(changed, lastShape != reportedShape)) {
            noteHeld(changed, hash, Lag.HELD_IN_FLIGHT);
            return;
        }
        if (!forceReport && !changed && now - lastTickAt < tickEveryMs) return;
        int context = screenContext();
        Map<Integer, String> names = new HashMap<>();
        var menu = GameUtil.handler();
        if (menu != null) for (var slot : menu.slots) {
            names.put(slot.index, GameUtil.rawName(slot.getItem()));
        }
        if (!forceReport && changed && context == reportedContext && onlyFillerCame(names)) {
            if (fillerSince == 0) fillerSince = now;
            if (now - fillerSince < FILLER_HOLD_MS) {
                noteHeld(true, hash, Lag.HELD_FILLER);
                return;
            }
        }
        JsonObject tick = ScreenReader.tick();
        tick.addProperty("quiet_ms", Math.max(0, now - shapeSince));
        if (clickToReport != null) tick.add("clicked", clickToReport);
        JsonObject keys = MenuKeys.report();
        if (keys != null) tick.add("keys", keys);
        long seq = reports.next();
        if (reports.numbered()) {
            tick.addProperty("seq", seq);
            if (pipelined) tick.addProperty("pipelined", true);
        }
        if (!socket.send(tick)) return;
        if (STATE.running() && reports.numbered() && lag.on()) lag.report(seq);
        forceReport = false;
        clickToReport = null;
        lastScreenHash = hash;
        reportedShape = lastShape;
        lastTickAt = now;
        reportedContext = context;
        reportedSlotNames = names;
        fillerSince = 0;
        reports.sent(seq, context, now);
    }

    private void noteHeld(boolean changed, int hash, int why) {
        if (!changed || hash == heldHash || !STATE.running() || !lag.on()) return;
        heldHash = hash;
        lag.held(why);
    }

    public static void stepDrawn(String label) {
        AssistClient client = instance;
        if (client == null || !STATE.running() || !client.lag.on()) return;
        int hash = label == null ? 0 : label.hashCode();
        if (hash == client.drawnHash) return;
        client.drawnHash = hash;
        client.lag.drawn(label);
    }

    private boolean onlyFillerCame(Map<Integer, String> names) {
        if (!names.keySet().equals(reportedSlotNames.keySet())) return false;
        boolean came = false;
        for (var e : names.entrySet()) {
            String was = reportedSlotNames.get(e.getKey());
            if (e.getValue().equals(was)) continue;
            if (!blank(was) || !blank(e.getValue())) return false;
            came = true;
        }
        return came;
    }

    private static boolean blank(String name) {
        return name == null || GameUtil.strip(name).trim().isEmpty();
    }

    private void noteShape(long now) {
        int shape = shapeHash();
        if (shape != lastShape) {
            lastShape = shape;
            shapeSince = now;
        }
        Screen screen = GameUtil.currentScreen();
        if (GameUtil.handler() != null && !(screen instanceof AbstractSignEditScreen)) {
            lastMenuTitle = GameUtil.screenTitle().toLowerCase(Locale.ROOT);
        }
    }

    private int shapeHash() {
        var menu = GameUtil.handler();
        if (menu == null) {
            Screen screen = GameUtil.currentScreen();
            return 31 * System.identityHashCode(screen) + GameUtil.screenTitle().hashCode();
        }
        int h = 31 * GameUtil.screenTitle().hashCode() + menu.containerId;
        for (var slot : menu.slots) {
            var st = slot.getItem();
            if (st == null || st.isEmpty()) continue;
            h = h * 31 + slot.index;
            h = h * 31 + GameUtil.rawName(st).hashCode();
        }
        return h;
    }

    private void showEarly(JsonObject msg, int answered) {
        if (answered == 0 || answered != screenContext()) return;
        if (msg.has("pending") && msg.get("pending").getAsBoolean()) return;
        AssistState.Step incoming = AssistState.Step.from(msg);
        if (!incoming.isPlayers()) return;
        String name = reportedSlotNames.get(incoming.slot());
        if (!targetMatches(incoming, name)) return;
        STATE.receiveStep(incoming, false);
        if (lag.on()) lag.shown(Lag.SHOWN_EARLY, incoming.label());
        acceptedContext = answered;
        acceptedSlotName = name;
        if (Location.skyBlock()) fillSign();
    }

    private void notePrefetch(JsonObject msg, int from, boolean replace) {
        List<Target> targets = new ArrayList<>();
        if (msg.has("ahead") && msg.get("ahead").isJsonArray()) {
            for (var e : msg.getAsJsonArray("ahead")) {
                if (e.isJsonObject()) targets.add(target(e.getAsJsonObject(), null));
            }
        } else if (msg.has("next") && msg.get("next").isJsonObject()) {
            JsonObject n = msg.getAsJsonObject("next");
            targets.add(target(n, n.has("sign") && n.get("sign").getAsBoolean() ? "sign" : "menu"));
        }
        if (targets.isEmpty()) {
            if (replace) prefetch = null;
            return;
        }
        prefetch = new Prefetch(targets.get(0), from, System.currentTimeMillis() + PREFETCH_TTL_MS,
                List.copyOf(targets.subList(1, targets.size())));
    }

    private static Target target(JsonObject n, String on) {
        List<String> names = new ArrayList<>();
        if (n.has("names") && n.get("names").isJsonArray()) {
            for (var e : n.getAsJsonArray("names")) names.add(e.getAsString());
        }
        String where = on != null ? on : n.has("on") && !n.get("on").isJsonNull() ? n.get("on").getAsString() : "menu";
        String title = n.has("title") && !n.get("title").isJsonNull() ? n.get("title").getAsString() : "";
        boolean prefix = n.has("prefix") && n.get("prefix").getAsBoolean();
        boolean inv = n.has("inv") && n.get("inv").getAsBoolean();
        String after = n.has("after") && !n.get("after").isJsonNull() ? n.get("after").getAsString() : "";
        return new Target(AssistState.Step.from(n), where, title.toLowerCase(Locale.ROOT), prefix, names, inv,
                after);
    }

    private void maybePrefetch() {
        Prefetch p = prefetch;
        if (p == null) return;
        if (!STATE.running() || System.currentTimeMillis() > p.until()) {
            prefetch = null;
            return;
        }
        Screen screen = GameUtil.currentScreen();
        if (screen instanceof ChatScreen) return;
        int context = screenContext();
        Target t = p.target();
        boolean landing = "landed".equals(t.on());
        if (landing && context != p.from()) {
            if (t.title().isEmpty() || screen == null || !titleMatches(t)) {
                prefetch = null;
                return;
            }
            landing = false;
        } else if (landing) {
            if (!clickLanded()) return;
        } else if (context == p.from()) {
            return;
        }
        int slot = -1;
        String name = null;
        if ("world".equals(t.on())) {
            if (screen != null) {
                prefetch = null;
                return;
            }
        } else if (screen == null) {
            return;
        } else if ("sign".equals(t.on())) {
            if (!(screen instanceof AbstractSignEditScreen) || !titleMatches(t, lastMenuTitle)) {
                prefetch = null;
                return;
            }
        } else {
            if (screen instanceof AbstractSignEditScreen || !titleMatches(t)
                    || (!t.after().isEmpty() && !t.after().equals(lastClickedName))) {
                prefetch = null;
                return;
            }
            var menu = GameUtil.handler();
            if (menu == null) return;
            if (t.step().slot() >= 0) {
                slot = t.step().slot();
                name = "";
                for (var s : menu.slots) {
                    if (s.index == slot) name = GameUtil.rawName(s.getItem());
                }
            }
            if (slot < 0) for (String want : t.names()) {
                for (var s : menu.slots) {
                    if (s.getItem().isEmpty() || (t.inv() && !(s.container instanceof Inventory))) continue;
                    String raw = GameUtil.rawName(s.getItem());
                    if (GameUtil.strip(raw).trim().equals(want)) {
                        slot = s.index;
                        name = raw;
                        break;
                    }
                }
                if (slot >= 0) break;
            }
            if (slot < 0) return;
        }
        prefetch = p.rest().isEmpty() ? null
                : new Prefetch(p.rest().get(0), context, System.currentTimeMillis() + PREFETCH_TTL_MS,
                p.rest().subList(1, p.rest().size()));
        if (landing) clickedSlot = -1;
        aheadSeq = reports.next() - 1;
        STATE.receiveStep(t.step().ahead(slot, STATE.step()), false);
        if (lag.on()) lag.shown(Lag.SHOWN_AHEAD, t.step().label());
        acceptedContext = context;
        acceptedSlotName = name;
    }

    private boolean clickLanded() {
        if (clickedSlot < 0 || clickedContext != screenContext()) return false;
        var menu = GameUtil.handler();
        if (menu == null || !menu.getCarried().isEmpty()) return false;
        return screenHash() != clickedHash;
    }

    private static boolean titleMatches(Target t) {
        return titleMatches(t, GameUtil.screenTitle().toLowerCase(Locale.ROOT));
    }

    private static boolean titleMatches(Target t, String title) {
        if (t.title().isEmpty()) return true;
        return t.prefix() ? title.startsWith(t.title()) : title.equals(t.title());
    }

    private int screenHash() {
        var menu = GameUtil.handler();
        if (menu == null) {
            Screen screen = GameUtil.currentScreen();
            return screen instanceof AbstractSignEditScreen ? 0x5349474E : GameUtil.screenTitle().hashCode();
        }
        int h = 31 * GameUtil.screenTitle().hashCode() + menu.containerId;
        for (var slot : menu.slots) {
            var st = slot.getItem();
            if (st == null || st.isEmpty()) continue;
            h = h * 31 + slot.index;
            h = h * 31 + GameUtil.rawName(st).hashCode();
            h = h * 31 + st.getCount();
            h = h * 31 + GameUtil.lore(st).hashCode();
        }
        return h;
    }

    private int screenContext() {
        Screen screen = GameUtil.currentScreen();
        if (screen == null || screen instanceof ChatScreen) return 0;
        return 31 * System.identityHashCode(screen) + GameUtil.screenTitle().hashCode();
    }

    private boolean targetMatches(AssistState.Step step, String name) {
        if (!step.isClick()) return true;
        GotoButton.Shown button = GotoButton.shown(GameUtil.currentScreen(), gotoOn());
        if (button != null && button.slot().index == step.slot()) return true;
        var menu = GameUtil.handler();
        if (menu == null || name == null || name.isEmpty()) return false;
        for (var slot : menu.slots) {
            if (slot.index == step.slot()) return name.equals(GameUtil.rawName(slot.getItem()));
        }
        return false;
    }

    private void onMessage(JsonObject msg) {
        String type = msg.has("type") ? msg.get("type").getAsString() : "";
        switch (type) {
            case "link_url" -> {
                String url = msg.get("url").getAsString();
                if (pendingLinkUuid == null || !pendingLinkUuid.equals(currentUuid())) return;
                boolean open = System.currentTimeMillis() < openLoginUntil;
                openLoginUntil = 0;
                URI uri = Hosts.parse(url);
                boolean trusted = Hosts.login(uri);
                if (uri == null || !trusted && !Hosts.DEV) {
                    chat("Couldn't open the link. Run /assist login to retry.");
                    return;
                }
                if (open && trusted && Compat.openUri(uri)) {
                    chat("Confirm your Minecraft name on " + uri.getHost() + ".");
                } else {
                    chat(Chat.link("[Open " + uri.getHost() + "]", url));
                }
            }
            case "bazaar_access" -> {
                accessArea = msg.get("area").getAsString();
            }
            case "link_complete" -> {
                if (pendingLinkUuid == null || !pendingLinkUuid.equals(currentUuid())) return;
                config.setToken(pendingLinkUuid, msg.get("session_token").getAsString());
                pendingLinkUuid = null;
                linkSent = false;
                justLinked = true;
                introFromServer = msg.has("intro") && msg.get("intro").getAsBoolean();
                authSent = false;
            }
            case "auth_ok" -> {
                authSent = true;
                STATE.linked(true);
                accessDue = msg.has("bazaar_setup") && msg.get("bazaar_setup").getAsBoolean();
                accessArea = "unknown";
                forceReport = true;
                authUuid = currentUuid();
                if (msg.has("deflate") && msg.get("deflate").getAsBoolean()) socket.deflate();
                reports.numbered(msg.has("seq") && msg.get("seq").getAsBoolean());
                lag.on(msg.has("lag") && msg.get("lag").getAsBoolean());
                if (msg.has("tpm") && msg.get("tpm").getAsBoolean()) tpm.onAuthOk();
                if (msg.has("idle_tick_ms")) tickEveryMs = Math.max(250, Math.min(10_000, msg.get("idle_tick_ms").getAsLong()));
                boolean running = msg.has("running") && msg.get("running").getAsBoolean();
                boolean resume = STATE.takeResume();
                if (running && System.currentTimeMillis() < stopHeldUntil) {
                    sendStop();
                    running = false;
                }
                stopHeldUntil = 0;
                STATE.running(running);
                if (running) {
                    STATE.status("Reconnected.");
                    chat("§aReconnected, carrying on.");
                } else if (resume) {
                    start(false);
                    chat("§aReconnected. Assist re-reads your orders first, then carries on.");
                } else {
                    STATE.status("Ready. Press " + startKey.getTranslatedKeyMessage().getString() + " to start.");
                    if (justLinked) {
                        if (!introFromServer) {
                            chat(startLine("Ready. "));
                        }
                        greeted = true;
                    }
                }
                justLinked = false;
            }
            case "tpm_challenge" -> tpm.onChallenge(msg);
            case "auth_err" -> {
                authSent = false;
                MenuKeys.receive(new JsonObject());
                STATE.disconnected();
                STATE.forgetResume();
                Locks.clear();
                String reason = msg.has("reason") ? msg.get("reason").getAsString() : "unknown";
                if (reason.contains("token")) config.clearToken(currentUuid());
                authBlocked = true;
                socket.close();
                STATE.status(reason + (reason.contains("banned") ? "." : ". Run /assist login to reconnect."));
                chat("§c" + STATE.status());
            }
            case "step" -> {
                MenuKeys.receive(msg);
                long seq = msg.has("seq") && !msg.get("seq").isJsonNull() ? msg.get("seq").getAsLong() : -1;
                int answered = reports.context(seq, reportedContext);
                if (seq >= 0 && STATE.running() && lag.on()) {
                    long arrived = msg.has(AssistSocket.ARRIVED) ? msg.get(AssistSocket.ARRIVED).getAsLong() : 0;
                    lag.answer(seq, arrived > 0 ? System.currentTimeMillis() - arrived : 0);
                }
                reports.heard(seq, System.currentTimeMillis());
                if (reports.stale(seq)) {
                    if (!discardStep && STATE.running() && seq > aheadSeq) {
                        notePrefetch(msg, answered, false);
                        showEarly(msg, answered);
                    }
                    return;
                }
                reports.answer(seq);
                if (discardStep) {
                    discardStep = false;
                    forceReport = true;
                    prefetch = null;
                    return;
                }
                if (msg.has("hud") && msg.get("hud").isJsonObject()) {
                    JsonObject hud = msg.getAsJsonObject("hud");
                    boolean wasRunning = STATE.running();
                    STATE.hud(hud);
                    if (wasRunning && !STATE.running()
                            && hud.has("stopped_reason") && !hud.get("stopped_reason").isJsonNull()) {
                        chat("§e" + STATE.status() + " " + startAgain());
                    }
                }
                if (seq >= 0 && seq <= aheadSeq) {
                    forceReport = true;
                    return;
                }
                AssistState.Step incoming = AssistState.Step.from(msg);
                String targetName = reportedSlotNames.get(incoming.slot());
                if (screenContext() != reportedContext || !targetMatches(incoming, targetName)) {
                    if (STATE.running()) notePrefetch(msg, answered, false);
                    forceReport = true;
                    return;
                }
                boolean pending = msg.has("pending") && msg.get("pending").getAsBoolean();
                recheckAt = msg.has("again_ms") && !msg.get("again_ms").isJsonNull()
                        ? System.currentTimeMillis() + Math.max(0, Math.min(5_000, msg.get("again_ms").getAsLong()))
                        : 0;
                STATE.receiveStep(incoming, pending);
                if (!pending && incoming.isPlayers() && lag.on()) lag.shown(Lag.SHOWN_ANSWER, incoming.label());
                acceptedContext = reportedContext;
                acceptedSlotName = targetName;
                if (!pending) notePrefetch(msg, reportedContext, !"wait".equals(incoming.kind()));
                if (!pending && Location.skyBlock()) fillSign();
                if (!pending && incoming.isPlayers()) uncover();
                if (msg.has("notice") && !msg.get("notice").isJsonNull()) {
                    STATE.notice(msg.get("notice").getAsString(), 5000);
                }
            }
            case "order_marks" -> STATE.marks(msg.has("marks") && msg.get("marks").isJsonArray()
                    ? msg.getAsJsonArray("marks") : null);
            case "orders_total" -> STATE.ordersTotal(msg);
            case "menu_labels" -> STATE.menuLabels(msg);
            case "locks" -> Locks.receive(msg);
            case "ah_items" -> STATE.ahItems(msg.has("names") && msg.get("names").isJsonArray()
                    ? msg.getAsJsonArray("names") : null);
            case "flip_price" -> {
                flipPrice = msg.has("text") && !msg.get("text").isJsonNull() ? msg.get("text").getAsString() : null;
                flipView = msg.has("view_id") && !msg.get("view_id").isJsonNull() ? msg.get("view_id").getAsInt() : 0;
            }
            case "gain" -> {
                if (msg.has("profit")) ProfitPops.spawn(msg.get("profit").getAsDouble());
                if (msg.has("goal_reached") && msg.get("goal_reached").getAsBoolean()) {
                    ProfitPops.banner("Goal reached");
                }
            }
            case "summary" -> {
                lastSummary = Report.from(msg, Report.Kind.SESSION);
                summaryAt = System.currentTimeMillis();
                summaryReopens = 0;
                summaryOpenUntil = summaryAt + SUMMARY_WAIT_MS;
            }
            case "flex_result" -> Flex.result(
                    msg.has("id") ? msg.get("id").getAsString() : null,
                    msg.has("ok") && msg.get("ok").getAsBoolean(),
                    msg.has("text") ? msg.get("text").getAsString() : null);
            case "passive_reminder" -> {
                if (GameUtil.currentScreen() instanceof ReportScreen screen)
                    screen.reminder(Report.Reminder.from(msg));
            }
            case "passive_summary" -> {
                lastPassive = Report.from(msg, Report.Kind.PASSIVE);
                passiveAt = System.currentTimeMillis();
                passiveReopens = 0;
                passiveOpenUntil = passiveAt + SUMMARY_WAIT_MS;
            }
            case "page" -> {
                page = Report.from(msg, Report.Kind.PAGE);
                pageReopens = 0;
                pageOpenUntil = System.currentTimeMillis() + SUMMARY_WAIT_MS;
            }
            case "message" -> {
                if (msg.has("restart") && msg.get("restart").getAsBoolean()) {
                    if (msg.has("retry_ms")) socket.expectRestart(msg.get("retry_ms").getAsLong());
                    else socket.expectRestart();
                }
                if (msg.has("text")) chat(msg.get("text").getAsString());
            }
            case "chat" -> {
                Component line = Chat.fromServer(msg);
                if (line != null) raw(line);
            }
            case "look" -> Style.receive(msg);
            case "toast" -> toast(msg);
            case "sound" -> sound(msg);
            case "helpers" -> helpers(msg);
            case "presence" -> onPresence(msg);
            case "settings" -> STATE.serverSettings(msg.has("rows") && msg.get("rows").isJsonArray()
                    ? msg.getAsJsonArray("rows") : null);
            case "commands" -> serverCommands(msg);
            default -> { }
        }
    }

    private void sendAuth(String uuid, String token) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "auth");
        o.addProperty("token", token);
        o.addProperty("mc_uuid", uuid);
        Minecraft mc = Minecraft.getInstance();
        o.addProperty("mc_username", mc.getUser() == null ? "" : mc.getUser().getName());
        o.addProperty("version", VersionCheck.current());
        o.addProperty("install", config.install());
        o.addProperty("utc_offset_min", utcOffsetMinutes());
        o.addProperty("npc_route", config.npcRoute);
        o.addProperty("misclick", config.blockMisclicks);
        o.addProperty("notify", config.comebackReminders);
        JsonObject on = new JsonObject();
        on.addProperty("autosign", signHelperOn());
        on.addProperty("tab_fill", config.tabFill);
        on.addProperty("autocommand", config.autocommand);
        on.addProperty("goto", config.gotoButton);
        config.menuSwitches.forEach(on::addProperty);
        o.add("helpers_on", on);
        o.addProperty("sign_mode", config.supersign ? "supersign" : config.signMode());
        JsonObject keys = new JsonObject();
        if (startKey != null && !startKey.isUnbound()) keys.addProperty("start", startKey.getTranslatedKeyMessage().getString());
        if (stopKey != null && !stopKey.isUnbound()) keys.addProperty("stop", stopKey.getTranslatedKeyMessage().getString());
        if (passiveKey != null && !passiveKey.isUnbound()) keys.addProperty("passive", passiveKey.getTranslatedKeyMessage().getString());
        if (commandKey != null && !commandKey.isUnbound()) keys.addProperty("command", keyName(commandKey));
        o.add("keys", keys);
        o.add("hooks", Hooks.get());
        o.add("mods", ModCompat.get());
        socket.send(o);
        STATE.status("Authenticating...");
        authAt = System.currentTimeMillis();
        authSent = true;
        authUuid = uuid;
    }

    public void requestLink(boolean open) {
        boolean linked = config.tokenFor(currentUuid()) != null;
        if (open && (linked || !Location.skyBlock())) return;
        long now = System.currentTimeMillis();
        if (linked && !authBlocked && pendingLinkUuid == null && now > relinkUntil) {
            relinkUntil = now + RELINK_MS;
            chat("This account is already linked. Run /assist login again for a new link.");
            return;
        }
        relinkUntil = 0;
        stopHeldUntil = 0;
        openLoginUntil = open ? System.currentTimeMillis() + 15_000 : 0;
        socket.close();
        STATE.reset();
        authSent = false;
        authBlocked = false;
        justLinked = false;
        pendingLinkUuid = currentUuid();
        authUuid = pendingLinkUuid;
        linkSent = false;
        STATE.status("Connecting to request a login link...");
        socket.connect();
    }

    private void sendLink() {
        JsonObject o = new JsonObject();
        o.addProperty("type", "link_request");
        o.addProperty("mc_uuid", pendingLinkUuid);
        o.addProperty("mc_username", Minecraft.getInstance().getUser().getName());
        o.addProperty("version", VersionCheck.current());
        o.addProperty("install", config.install());
        o.add("hooks", Hooks.get());
        linkSent = socket.send(o);
        STATE.status("Finish linking using the link in chat.");
    }

    public void logout() {
        socket.close();
        config.clearToken(currentUuid());
        Locks.clear();
        stopHeldUntil = 0;
        pendingLinkUuid = null;
        linkSent = false;
        authBlocked = false;
        STATE.reset();
        STATE.status("Sign in with /assist login for Bazaar tips and profit history.");
        authSent = false;
        justLinked = false;
        STATE.running(false);
        chat("Forgot this account's link.");
    }

    public void start() {
        if (!Location.skyBlock()) {
            chat("Join SkyBlock first.");
            return;
        }
        if (accessDue && STATE.linked() && socket.connected() && !STATE.running()) {
            if (GameUtil.currentScreen() == null || GameUtil.currentScreen() instanceof ChatScreen) {
                accessPending = true;
            } else {
                chat("Close the menu first.");
            }
            return;
        }
        start(true);
    }

    public void startFromSetup() {
        if (!Location.skyBlock() || !STATE.linked() || !socket.connected() || STATE.running()) {
            chat("Return to SkyBlock and reconnect before starting.");
            return;
        }
        setup("access", "done");
        accessDue = false;
        Compat.setScreen(null);
        start(true);
    }

    private void start(boolean announce) {
        if (announce) stopHeldUntil = 0;
        if (STATE.running()) {
            if (announce && STATE.finishing()) finish("off", false);
            return;
        }
        if (!STATE.linked() || !socket.connected()) {
            StatusCheck.Incident incident = STATE.incident();
            if (incident != null && !socket.connected() && config.tokenFor(currentUuid()) != null) chat(incidentLine(incident));
            else chat("§e" + STATE.status());
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("type", "start");
        o.addProperty("utc_offset_min", utcOffsetMinutes());
        if (!announce) o.addProperty("resume", true);
        socket.send(o);
        startedLocally();
    }

    private void startedLocally() {
        stopHeldUntil = 0;
        STATE.step(AssistState.Step.NONE);
        STATE.running(true);
        forceReport = true;
        discardStep = reports.waiting();
        prefetch = null;
    }

    public void finish(String text, boolean fromButton) {
        if (!Location.skyBlock()) {
            chat("Join SkyBlock first.");
            return;
        }
        if (!STATE.linked() || !socket.connected()) {
            chat("§e" + STATE.status());
            return;
        }
        String value = text == null ? "" : text.trim();
        JsonObject o = new JsonObject();
        o.addProperty("type", "finish");
        o.addProperty("text", value);
        o.addProperty("utc_offset_min", utcOffsetMinutes());
        if (fromButton) o.addProperty("source", "button");
        socket.send(o);
        forceReport = true;
    }

    private static int utcOffsetMinutes() {
        return ZoneId.systemDefault().getRules().getOffset(Instant.now()).getTotalSeconds() / 60;
    }

    private boolean sendStop() {
        JsonObject o = new JsonObject();
        o.addProperty("type", "stop");
        return socket.send(o);
    }

    public void stop() {
        sendLag(true);
        stopHeldUntil = sendStop() ? System.currentTimeMillis() + STOP_RESEND_MS : Long.MAX_VALUE;
        STATE.forgetResume();
        STATE.running(false);
        STATE.step(AssistState.Step.NONE);
        STATE.status("Paused. Press " + startKey.getTranslatedKeyMessage().getString() + " to start.");
        forceReport = true;
        discardStep = reports.waiting();
        prefetch = null;
        chat("Off. " + startAgain());
    }

    public String unlockKeyName() {
        return unlockKey == null ? "O" : unlockKey.getTranslatedKeyMessage().getString();
    }

    public boolean handleKey(KeyEvent event) {
        if (!Location.skyBlock()) return false;
        if (GameUtil.currentScreen() != null
                && GameUtil.currentScreen().getFocused() instanceof EditBox) return false;
        if (GameUtil.currentScreen() instanceof AbstractContainerScreen<?> menu && MenuKeys.press(menu, event)) return true;
        if (unlockKey != null && unlockKey.matches(event)
                && GameUtil.currentScreen() instanceof AbstractContainerScreen<?> menu && Locks.override(menu)) {
            return true;
        }
        if (startKey != null && startKey.matches(event)) { start(); return true; }
        if (stopKey != null && stopKey.matches(event)) { stop(); return true; }
        if (passiveKey != null && passiveKey.matches(event)) { passive(""); return true; }
        if (commandKey != null && commandKey.matches(event)) return commandKeyInMenu();
        return false;
    }

    private boolean commandKeyInMenu() {
        AssistState.Step step = STATE.step();
        if (!autocommandOn() || !STATE.running()
                || !(step.isCommand() || "close".equals(step.kind()))) return false;
        STATE.notice("Close the menu first.", 3000);
        return true;
    }

    public void showSummary() {
        if (lastSummary == null && lastPassive == null) {
            chat("Nothing to show yet. The summary appears when you stop assist after a run, or finish a passive setup or check in.");
            return;
        }
        long now = System.currentTimeMillis();
        if (lastSummary != null) {
            summaryReopens = 0;
            summaryOpenUntil = now + SUMMARY_WAIT_MS;
        }
        if (lastPassive != null) {
            passiveReopens = 0;
            passiveOpenUntil = now + SUMMARY_WAIT_MS;
        }
    }

    public void angle(String to) {
        if (to != null) {
            config.angle = to;
            config.save();
        }
        boolean npc = config.npcAngle();
        String now = to == null ? "The summary shows " : "The summary now shows ", other = "/assist angle " + (npc ? "player" : "npc");
        MutableComponent line = Component.literal(now + (npc
                ? "you and the NPC you're at. With no NPC near you, it shows just you." : "just you."));
        if (to == null) line.append(" ").append(Chat.button(other, other)).append(npc ? " shows just you." : " adds the NPC you're at.");
        else if (lastSummary != null || lastPassive != null)
            line.append(" See it: ").append(Chat.button("/assist summary", "/assist summary"));
        chat(line);
    }

    public void openReplay(String url, String id) {
        URI uri = Hosts.parse(url);
        if (!Hosts.site(uri)) return;
        boolean opened;
        try {
            opened = Compat.openUri(uri);
        } catch (RuntimeException e) {
            opened = false;
        }
        if (!opened) chat(Component.literal("Replay: ").append(Chat.link(Chat.shortUrl(url), url)));
        if (id == null || !STATE.linked() || !socket.connected()) return;
        JsonObject o = new JsonObject();
        o.addProperty("type", "share");
        o.addProperty("id", id);
        socket.send(o);
    }

    public boolean sendFlex(String id, String image) {
        if (id == null || !STATE.linked() || !socket.connected()) return false;
        JsonObject o = new JsonObject();
        o.addProperty("type", "flex");
        o.addProperty("id", id);
        o.addProperty("image", image);
        return socket.send(o);
    }

    public void requestSettings() {
        if (!STATE.linked() || !socket.connected()) return;
        JsonObject o = new JsonObject();
        o.addProperty("type", "settings_get");
        socket.send(o);
    }

    public void setting(String key, String value) {
        if (key == null || !STATE.linked() || !socket.connected()) return;
        JsonObject o = new JsonObject();
        o.addProperty("type", "setting");
        o.addProperty("key", key);
        o.addProperty("value", value == null ? "" : value);
        socket.send(o);
    }

    private void reportPresence() {
        String result = presence.result();
        if (result == null || !STATE.linked() || !socket.connected()) return;
        long generation = socket.generation();
        if (result.equals(sentPresenceResult) && generation == sentPresenceGeneration) return;
        JsonObject o = new JsonObject();
        o.addProperty("type", "presence_result");
        o.addProperty("result", result);
        o.addProperty("os", System.getProperty("os.name", ""));
        if (!socket.send(o)) return;
        sentPresenceResult = result;
        sentPresenceGeneration = generation;
    }

    private void onPresence(JsonObject msg) {
        JsonElement p = msg.get("presence");
        lastPresence = p != null && p.isJsonObject() ? p.getAsJsonObject() : null;
        if (!config.discordStatus || lastPresence == null) {
            presence.clear();
            return;
        }
        if (!presenceAway) presence.update(lastPresence);
        if (!config.discordNoticed && msg.has("notice") && msg.get("notice").isJsonPrimitive()) {
            config.discordNoticed = true;
            config.save();
            chat(msg.get("notice").getAsString());
        }
    }

    public void setDiscordStatus(boolean on) {
        config.discordStatus = on;
        config.discordNoticed = true;
        config.save();
        if (on && lastPresence != null && !presenceAway) presence.update(lastPresence);
        else presence.clear();
    }

    public void setup(String what, String value) {
        switch (what) {
            case "signs" -> {
                if (!"off".equals(value) && !allowed("autosign")) {
                    premium("autosign");
                    return;
                }
                signMode(value);
                if ("supersign".equals(value) && !config.tabFill) tabFill(true);
            }
            case "access" -> {}
            case "tab" -> tabFill("on".equals(value));
            case "route" -> setNpcRoute("npc".equals(value));
            default -> {
                return;
            }
        }
        if (!STATE.linked() || !socket.connected()) return;
        JsonObject o = new JsonObject();
        o.addProperty("type", "setup");
        o.addProperty("what", what);
        o.addProperty("value", value);
        socket.send(o);
    }

    public void setNpcRoute(boolean on) {
        config.npcRoute = on;
        config.save();
        if (!STATE.linked() || !socket.connected()) return;
        JsonObject o = new JsonObject();
        o.addProperty("type", "route");
        o.addProperty("npc", on);
        socket.send(o);
    }

    public void goal(String text) {
        if (!STATE.linked() || !socket.connected()) {
            chat("§e" + STATE.status());
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("type", "goal");
        o.addProperty("text", text == null ? "" : text);
        socket.send(o);
    }

    public void takeBreak() {
        send("break");
    }

    public void warmUp() {
        if (!Location.skyBlock()) {
            chat("Join SkyBlock first.");
            return;
        }
        if (send("warmup") && !STATE.running()) startedLocally();
    }

    public boolean passiveReminder(boolean enable) {
        if (!STATE.linked() || !socket.connected()) return false;
        JsonObject o = new JsonObject();
        o.addProperty("type", "passive_reminder");
        o.addProperty("action", enable ? "enable" : "check");
        return socket.send(o);
    }

    public void passive(String choice) {
        boolean run = choice == null || choice.isEmpty();
        if (run && !Location.skyBlock()) {
            chat("Join SkyBlock first.");
            return;
        }
        if (!STATE.linked() || !socket.connected()) {
            chat("§e" + STATE.status());
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("type", "passive");
        o.addProperty("choice", run ? "" : choice);
        o.addProperty("utc_offset_min", utcOffsetMinutes());
        socket.send(o);
        forceReport = true;
        if (run && !STATE.running()) startedLocally();
    }

    public void comebackReminders(boolean on, boolean fromSettings) {
        config.comebackReminders = on;
        config.save();
        if (!STATE.linked() || !socket.connected()) {
            if (!fromSettings) chat(on ? "Reminders to come back are on." : "No more reminders to come back.");
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("type", "notify");
        o.addProperty("on", on);
        if (fromSettings) o.addProperty("source", "settings");
        socket.send(o);
    }

    public void summaryClosed() {
        if (!STATE.linked() || !socket.connected()) return;
        JsonObject o = new JsonObject();
        o.addProperty("type", "summary_closed");
        socket.send(o);
    }

    private void serverCommands(JsonObject msg) {
        List<String> got = new ArrayList<>();
        if (msg.has("commands") && msg.get("commands").isJsonArray()) {
            for (JsonElement e : msg.getAsJsonArray("commands")) {
                if (e.isJsonObject() && e.getAsJsonObject().has("text")) {
                    got.add(e.getAsJsonObject().get("text").getAsString());
                } else if (e.isJsonPrimitive()) {
                    got.add(e.getAsString());
                }
            }
        }
        serverCommands.clear();
        serverCommands.addAll(got);
    }

    public List<String> serverCommands() {
        return serverCommands;
    }

    public void command(String args) {
        if (!STATE.linked() || !socket.connected()) {
            chat("§e" + STATE.status());
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("type", "command");
        o.addProperty("args", args == null ? "" : args.trim());
        o.addProperty("utc_offset_min", utcOffsetMinutes());
        socket.send(o);
    }

    private boolean send(String type) {
        if (!STATE.linked() || !socket.connected()) {
            chat("§e" + STATE.status());
            return false;
        }
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        o.addProperty("utc_offset_min", utcOffsetMinutes());
        socket.send(o);
        forceReport = true;
        return true;
    }

    private static void toast(JsonObject msg) {
        String title = msg.has("title") ? msg.get("title").getAsString() : Chat.NAME;
        String text = msg.has("text") ? msg.get("text").getAsString() : "";
        Minecraft.getInstance().execute(() -> {
            var toasts = Compat.toasts();
            if (toasts != null) {
                SystemToast.addOrUpdate(toasts, SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                        Component.literal(title), Component.literal(text));
            }
        });
    }

    private static void sound(JsonObject msg) {
        if (!msg.has("steps") || !msg.get("steps").isJsonArray()) return;
        var steps = msg.getAsJsonArray("steps");
        Minecraft.getInstance().execute(() -> {
            var sounds = Minecraft.getInstance().getSoundManager();
            for (JsonElement el : steps) {
                if (!el.isJsonObject()) continue;
                JsonObject step = el.getAsJsonObject();
                Identifier id = step.has("id") ? Identifier.tryParse(step.get("id").getAsString()) : null;
                if (id == null) continue;
                float pitch = step.has("pitch") ? step.get("pitch").getAsFloat() : 1f;
                float volume = step.has("volume") ? step.get("volume").getAsFloat() : 1f;
                int ticks = step.has("delay_ms") ? Math.round(step.get("delay_ms").getAsInt() / 50f) : 0;
                var instance = Port.get().uiSound(id, pitch, volume);
                if (ticks > 0) sounds.playDelayed(instance, ticks);
                else sounds.play(instance);
            }
        });
    }

    public void feedback(String text) {
        if (!STATE.linked() || !socket.connected()) {
            chat("§e" + STATE.status());
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("type", "feedback");
        o.addProperty("text", text == null ? "" : text);
        socket.send(o);
    }

    public void resetHud() {
        config.hudX = -1;
        config.hudY = 8;
        config.save();
        chat("Panel position reset. Drag it in a menu to move it.");
    }

    public void printHelp() {
        if (!Style.help().isEmpty()) {
            for (String line : Style.help()) chat(line.replace("{start}", keyName(startKey))
                    .replace("{stop}", keyName(stopKey)).replace("{passive}", keyName(passiveKey)));
            return;
        }
        chat("§e/assist help §7how Assist works");
        chat("§e/assist login §7link this account   §e/assist start §7or §e" + keyName(startKey) + " §7begin");
        chat("§e/assist hud reset §7restore the panel position");
        chat("§e/assist settings §7slot highlight, sign helpers, autocommand and the rest");
        chat("§e/assist goal 1b Hyperion §7save toward something   §e/assist goal clear §7drop it");
        chat("§e/assist finish 45min §7or §e25m §7sell everything off by then   §e/assist finish §7now");
        chat("§e/assist summary §7the last session and passive summary again");
        chat("§e/assist angle npc §7show the NPC you're at on the summary too   §e/assist angle player §7just you");
        chat("§e/assist update §7download the latest version");
        chat("§e/assist stop §7or §e" + keyName(stopKey) + " §7pause   §e/assist logout §7unlink");
        chat("§e/assist break §7stop for now, get told when to come back");
        chat("§e/assist warmup §7set bigger buy orders up now, flip once they've filled");
        chat("§e/assist passive §7or §e" + keyName(passiveKey) + " §7set up passive flips, or check up on them");
        chat("§e/assist notify off §7no more reminders to come back");
        chat("§e/assist reminders off §7no login reminders while logged out");
        chat("§e/assist feedback §7tell us what you think   §e/assist discord §7questions and bug reports");
    }

    private static String keyName(KeyMapping key) {
        return key == null ? "?" : key.getTranslatedKeyMessage().getString();
    }

    public KeyMapping key(String which) {
        return switch (which) {
            case "start" -> startKey;
            case "stop" -> stopKey;
            case "passive" -> passiveKey;
            case "command" -> commandKey;
            case "unlock" -> unlockKey;
            default -> null;
        };
    }

    public void discord() {
        String invite = "https://" + Hosts.home() + "/invite";
        chat(Component.literal("Discord: ").append(Chat.link(Chat.shortUrl(invite), invite)));
    }

    private static void chat(String text) {
        chat(Component.literal(text));
    }

    private static void raw(Component line) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            ChatComponent chat = Compat.chat();
            if (chat != null) chat.addClientSystemMessage(line);
        });
    }

    private static void chat(Component body) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            ChatComponent chat = Compat.chat();
            if (chat != null) chat.addClientSystemMessage(Chat.line(body));
        });
    }

    private static String currentUuid() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getUser() != null && mc.getUser().getProfileId() != null) {
            return mc.getUser().getProfileId().toString().replace("-", "").toLowerCase();
        }
        return mc.player == null ? "" : mc.player.getStringUUID().replace("-", "").toLowerCase();
    }
}
