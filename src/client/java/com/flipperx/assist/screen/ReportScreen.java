package com.flipperx.assist.screen;

import com.flipperx.assist.AssistClient;
import com.flipperx.assist.config.ModConfig;
import com.flipperx.assist.game.Compat;
import com.flipperx.assist.hud.AssistHud;
import com.flipperx.assist.net.Hosts;
import com.flipperx.assist.port.Port;
import com.flipperx.assist.ui.Blocks;
import com.flipperx.assist.ui.Blocks.Button;
import com.flipperx.assist.ui.Blocks.Buttons;
import com.flipperx.assist.ui.Blocks.Hit;
import com.flipperx.assist.ui.Draw;
import com.flipperx.assist.ui.Scene;
import com.flipperx.assist.ui.Style;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

public final class ReportScreen extends Screen {
    private static final long REMINDER_WAIT_MS = 8000;

    private final Report r;
    private final long openedAt = System.currentTimeMillis();
    private final ResultDialog dialog = new ResultDialog();
    private final List<Hit> hits = new ArrayList<>();
    private Report.Reminder reminder;
    private boolean byPlayer, details, checkingLink, dragging;
    private long requestedAt;
    private int flexStage;

    public ReportScreen(Report report) {
        super(Component.literal(switch (report.kind()) {
            case SESSION -> "Session summary";
            case PASSIVE -> "Passive check in";
            case PAGE -> "Bazaar Assist";
        }));
        r = report;
        reminder = report.reminder();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public void extractBackground(GuiGraphicsExtractor g) {
        Port port = Port.get();
        extractBackground(g, port.mouseX(g), port.mouseY(g), port.partialTick(g));
    }

    public void extractRenderState(GuiGraphicsExtractor g) {
        Port port = Port.get();
        extractRenderState(g, port.mouseX(g), port.mouseY(g), port.partialTick(g));
    }

    private int margin() {
        return Math.min(Style.size("margin"), Math.max(10, width / 16));
    }

    private int column() {
        return Math.min(Style.size("column"), width - margin() * 2);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int end = margin() + column();
        if (!r.world()) g.fill(0, 0, width, height, AssistHud.argb(Style.color("shade"), Style.share("menu_shade") * appear()));
        Draw.shade(g, width, height, end * 6 / 10, Math.min(width, end + (width - end) / 2),
                Style.share("shade_alpha") * appear());
    }

    private float appear() {
        if (ModConfig.get().reducedMotion) return 1f;
        return AssistHud.easeOut3(Math.min(1f, (System.currentTimeMillis() - openedAt) / 240f));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int mx = mouseX, my = mouseY;
        if (flexStage > 0 || dialog.open()) mouseX = mouseY = -1;
        if (flexStage == 1) flexStage = 2;
        long t = ModConfig.get().reducedMotion || flexStage > 0 ? 3000 : System.currentTimeMillis() - openedAt;
        float a = t >= 3000 ? 1f : appear();
        float count = AssistHud.easeOut3(Math.min(1f, Math.max(0f, (t - 120f) / 900f)));
        hits.clear();
        int x = margin(), w = column();
        Scene.aim(x + w, width, height);

        List<Button> side = details ? List.of() : live(r.side());
        Blocks foot = details ? Blocks.of(new Buttons(List.of(new Button(Style.text("page.back", "Back"), "back", "", true, true))))
                : r.foot().map(this::live);
        int sideW = Blocks.natural(font, side), footH = foot.height(font, w);
        boolean stacked = !side.isEmpty() && x + w + 12 + sideW > width - x;
        int under = stacked ? Draw.BUTTON_H + 4 : 0;
        int room = height - 16 - footH - under - 8;
        Blocks head = (details ? r.details() : r.head()).map(this::live).fit(font, w, room);
        int need = head.height(font, w) + footH + under + 8;
        int edge = Math.clamp((height - need) / 2, 8, Math.max(8, height / 9));
        int footY = height - edge - under - footH;

        head.draw(g, font, x, Math.max(8, Math.min(edge + 6, footY - 8 - head.height(font, w))), w, a, count, mouseX, mouseY, hits);
        if (flexStage == 0) {
            foot.draw(g, font, x, footY, w, a, 1f, mouseX, mouseY, hits);
            if (!side.isEmpty()) {
                int sy = height - edge - Draw.BUTTON_H;
                Blocks.buttons(g, font, side, stacked ? x : width - x - sideW, sy, stacked ? w : sideW, a, mouseX, mouseY, hits);
            }
        }
        dialog.draw(g, font, mx, my);
    }

    private Blocks.Block live(Blocks.Block b) {
        return b instanceof Buttons s ? new Buttons(live(s.items())) : b;
    }

    private List<Button> live(List<Button> items) {
        List<Button> out = new ArrayList<>();
        for (Button b : items) {
            switch (b.action()) {
                case "details" -> { if (r.details() != null) out.add(b); }
                case "sell" -> { if (r.sells()) out.add(b); }
                case "replay" -> { if (Hosts.site(Hosts.parse(r.shareUrl()))) out.add(b); }
                case "link" -> { if (Hosts.opens(Hosts.parse(b.value()))) out.add(b); }
                case "flex" -> {
                    if (r.flex() != null) out.add(new Button(Flex.label(r.flex()), "flex", "", b.main(), Flex.pressable(r.flex())));
                }
                case "reminder" -> {
                    if (reminder == null) continue;
                    String label = requestedAt > 0 ? "Checking..." : checkingLink ? "Check Discord link" : reminder.label();
                    out.add(new Button(label, "reminder", "", b.main(), requestedAt == 0 && !reminder.enabled()));
                }
                default -> out.add(b);
            }
        }
        return out;
    }

    private void press(Button b) {
        AssistClient client = AssistClient.get();
        switch (b.action()) {
            case "close" -> onClose();
            case "details" -> details = true;
            case "back" -> details = false;
            case "sell" -> dialog.show("Start guided sale?", "You may cancel orders and sell instantly.",
                    "You could earn less than the listed price.", "Start guide", () -> {
                if (client != null) client.finish("", true);
                onClose();
            });
            case "replay" -> dialog.show("Open replay in browser?", "View this session on " + Hosts.home() + ".",
                    "This opens your default browser.", "Open replay", () -> {
                if (client != null) client.openReplay(r.shareUrl(), r.shareId());
            });
            case "link" -> {
                URI uri = Hosts.parse(b.value());
                if (Hosts.opens(uri)) dialog.show("Open this page?", uri.getHost(), "This opens your default browser.",
                        "Open", () -> Compat.openUri(uri));
            }
            case "flex" -> dialog.post(r.flex(), () -> { if (Flex.press(r.flex())) flexStage = 1; });
            case "reminder" -> requestReminder(client);
            case "tell" -> {
                if (client == null) return;
                if (b.ask().isBlank()) client.command(b.value());
                else dialog.show(b.label(), b.ask(), "", b.label(), () -> client.command(b.value()));
            }
            default -> { }
        }
    }

    public void reminder(Report.Reminder state) {
        if (state == null) return;
        reminder = state;
        checkingLink = false;
        requestedAt = 0;
    }

    private void requestReminder(AssistClient client) {
        if (client == null) return;
        URI uri = Hosts.parse(reminder.url());
        if (uri != null && !checkingLink) {
            dialog.show("Link Discord", "Open your settings and link Discord there.",
                    "Return here to check the link.", "Open settings",
                    () -> { if (Hosts.site(uri)) checkingLink = Compat.openUri(uri); });
        } else if (client.passiveReminder(!checkingLink && !reminder.retry())) {
            requestedAt = System.currentTimeMillis();
        } else {
            reminder(new Report.Reminder("Offline. Retry", null, false, true));
        }
    }

    @Override
    public void tick() {
        if (requestedAt > 0 && System.currentTimeMillis() - requestedAt >= REMINDER_WAIT_MS)
            reminder(new Report.Reminder("No response. Retry", null, false, true));
        if (flexStage == 2) {
            flexStage = 0;
            Flex.capture(r.flex());
        }
    }

    @Override
    protected void init() {
        super.init();
        byPlayer = false;
        if (r.world()) {
            Scene.aim(margin() + column(), width, height);
            Scene.open();
        }
        Scene.hideHud();
        AssistClient client = AssistClient.get();
        if (client == null) return;
        switch (r.kind()) {
            case SESSION -> client.summaryShown();
            case PASSIVE -> client.passiveShown();
            case PAGE -> client.pageShown();
        }
    }

    @Override
    public void onClose() {
        byPlayer = true;
        super.onClose();
    }

    @Override
    public void removed() {
        Scene.close();
        if (flexStage != 0) Flex.cancel();
        AssistClient client = AssistClient.get();
        if (client != null) {
            switch (r.kind()) {
                case SESSION -> { if (byPlayer || !client.summaryPushedOff()) client.summaryClosed(); }
                case PASSIVE -> { if (!byPlayer) client.passivePushedOff(); }
                case PAGE -> { if (byPlayer || !client.pagePushedOff()) client.pageClosed(r.id()); }
            }
        }
        super.removed();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x(), my = event.y();
        if (Compat.button(event.button()) != 0 || flexStage > 0) return true;
        if (dialog.open()) {
            dialog.click(mx, my);
            return true;
        }
        for (Hit h : hits) {
            if (!h.contains(mx, my)) continue;
            press(h.button());
            return true;
        }
        dragging = r.world() && Scene.drags();
        return dragging || super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!dragging || flexStage > 0 || dialog.open()) return super.mouseDragged(event, dx, dy);
        Scene.drag(dx, dy, width);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!dragging) return super.mouseReleased(event);
        dragging = false;
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (dialog.open() || details) {
            if (event.key() == Compat.KEY_ESCAPE) {
                if (dialog.open()) dialog.close();
                else details = false;
            }
            return true;
        }
        boolean held = event.hasControlDown() || event.hasControlDownWithQuirk() || event.hasAltDown();
        if (r.kind() != Report.Kind.SESSION || Compat.isModifierKey(event.key()) || held) return super.keyPressed(event);
        AssistClient client = AssistClient.get();
        if (client != null && client.handleKey(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
