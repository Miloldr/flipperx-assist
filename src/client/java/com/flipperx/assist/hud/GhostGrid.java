package com.flipperx.assist.hud;

import com.flipperx.assist.AssistState.Ghost;
import com.flipperx.assist.AssistState.Step;
import com.flipperx.assist.game.GameUtil;
import com.flipperx.assist.hud.GridGuide.Cell;
import com.flipperx.assist.hud.GridGuide.Plan;
import com.flipperx.assist.hud.GridGuide.Stack;
import com.flipperx.assist.mixin.AbstractContainerScreenAccessor;
import com.flipperx.assist.ui.Style;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class GhostGrid {
    private GhostGrid() {}

    private static final int COVER = 0x8B8B8B, SHUT = 0x3C3C3C;
    private static final Pattern ODD = Pattern.compile("[^\\x20-\\x7e]+"), GAPS = Pattern.compile("\\s+");
    private static final int KEYS_KEPT = 400;
    private static final Map<String, String> KEYS = new HashMap<>();
    private static final Map<String, String> WORDS = Map.ofEntries(
            Map.entry("take", "Click the {item}"),
            Map.entry("drag", "Hold left click and drag over the {n} lit slots"),
            Map.entry("one", "Click the lit slot"),
            Map.entry("even", "Shift click the {n} lit slots to empty them"),
            Map.entry("add", "Click the other {item} to add these"),
            Map.entry("some", "Right click the lit slot {n} times"),
            Map.entry("right", "Right click the lit slot"),
            Map.entry("back", "Put the rest back in the lit slot"),
            Map.entry("even_one", "Shift click the lit slot to empty it"),
            Map.entry("wrong", "Take out the item with the red edge"),
            Map.entry("take_made", "Shift click the {made} to take it"),
            Map.entry("put_made", "Put the {made} in your inventory"));

    private static Plan plan = Plan.NONE;
    private static Object planned;
    private static Set<String> adds = Set.of();
    private static Step step = Step.NONE;
    private static final long KEEP_LINE_MS = 700;
    private static String kept = "";
    private static long keptAt;

    public static boolean guide(AbstractContainerScreen<?> menu, Step now, boolean on) {
        plan = Plan.NONE;
        planned = null;
        if (!on || now.grid().madeSlot() < 0 || Style.size("grid_guide") == 0
                || !GameUtil.strip(menu.getTitle().getString()).trim().equalsIgnoreCase(now.grid().title())) return false;
        Map<Integer, Ghost> want = new HashMap<>();
        for (Ghost ghost : now.ghosts()) want.put(ghost.slot(), ghost);
        List<Cell> cells = new ArrayList<>();
        List<Stack> bag = new ArrayList<>();
        List<Integer> free = new ArrayList<>();
        String made = key(now.grid().made());
        boolean ready = false;
        for (Slot slot : menu.getMenu().slots) {
            ItemStack st = slot.getItem();
            String have = st.isEmpty() ? "" : key(GameUtil.itemName(st));
            if (slot.container instanceof Inventory) {
                if (slot.getContainerSlot() >= 36) continue;
                if (st.isEmpty()) free.add(slot.index);
                else bag.add(new Stack(slot.index, have, st.getCount(), st.getMaxStackSize()));
            } else if (slot.index == now.grid().madeSlot()) {
                ready = have.equals(made);
            } else if (want.containsKey(slot.index)) {
                Ghost ghost = want.get(slot.index);
                cells.add(new Cell(slot.index, key(ghost.name()), ghost.count(), have, st.getCount(),
                        st.isEmpty() ? 64 : st.getMaxStackSize()));
            } else if (now.grid().blank().contains(slot.index)) {
                cells.add(new Cell(slot.index, "", 0, have, st.getCount(), 64));
            }
        }
        ItemStack held = menu.getMenu().getCarried();
        Stack hand = held.isEmpty() ? null
                : new Stack(-1, key(GameUtil.itemName(held)), held.getCount(), held.getMaxStackSize());
        plan = GridGuide.plan(cells, hand, bag, free, now.grid().madeSlot(), made, ready);
        adds = new java.util.HashSet<>();
        for (Cell cell : cells) if (!cell.want().isEmpty() && GridGuide.adds(hand, bag, cell.want())) adds.add(cell.want());
        planned = menu;
        step = now;
        return true;
    }

    public static String line() {
        long now = System.currentTimeMillis();
        if (planned == null || planned != GameUtil.shownScreen()) return "";
        if (!plan.says()) return now - keptAt < KEEP_LINE_MS ? kept : "";
        keptAt = now;
        return kept = words();
    }

    private static String words() {
        String name = "some".equals(plan.line()) && plan.count() == 1 ? "right" : plan.line();
        String text = step.grid().words().getOrDefault(name, Style.text("grid." + name, WORDS.getOrDefault(name, "")));
        return text.replace("{item}", shown(plan.item())).replace("{n}", Integer.toString(plan.count()))
                .replace("{made}", step.grid().made());
    }

    public static String under() {
        return step.grid().words().getOrDefault("under", "");
    }

    private static String shown(String key) {
        for (Ghost ghost : step.ghosts()) if (key(ghost.name()).equals(key)) return GameUtil.strip(ghost.name()).trim();
        return step.grid().made();
    }

    public static boolean draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, Step now) {
        boolean guided = planned == menu;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) menu;
        int left = acc.bzassist$getLeftPos(), top = acc.bzassist$getTopPos();
        List<int[]> faded = new ArrayList<>(), wrong = new ArrayList<>(), old = new ArrayList<>();
        List<Object[]> counts = new ArrayList<>();
        Set<String> wanted = new java.util.HashSet<>();
        boolean aiming = guided && !plan.to().isEmpty() && !plan.result();
        int over = Style.size("grid_missing");
        for (Ghost ghost : now.ghosts()) {
            Slot slot = menuSlot(menu, ghost.slot());
            if (slot == null) continue;
            int x = left + slot.x, y = top + slot.y;
            ItemStack have = slot.getItem();
            if (have.isEmpty()) {
                ItemIcon.draw(g, ghost.look(), ghost.itemId(), ghost.icon(), x, y, 0xFFFFFFFF);
                faded.add(new int[]{x, y, aiming && !plan.to().contains(slot.index) ? 1 : 0});
                if (ghost.count() > 1) counts.add(new Object[]{x, y, Integer.toString(ghost.count()), "text", "count"});
                wanted.add(key(ghost.name()));
            } else if (!key(GameUtil.itemName(have)).equals(key(ghost.name()))) {
                wrong.add(new int[]{x, y});
            } else if (have.getCount() < Math.min(ghost.count(), have.getMaxStackSize())
                    && (!guided || adds.contains(key(ghost.name())))) {
                if (over == 4) counts.add(new Object[]{x, y, Integer.toString(ghost.count()), "need", "count"});
                else if (over > 0) counts.add(new Object[]{x, y, "+" + (Math.min(ghost.count(), have.getMaxStackSize()) - have.getCount()),
                        "need", over == 1 ? "top_left" : over == 2 ? "top_right" : "bottom_left"});
                wanted.add(key(ghost.name()));
            }
        }
        for (int blank : guided ? now.grid().blank() : Set.<Integer>of()) {
            Slot slot = menuSlot(menu, blank);
            if (slot != null && !slot.getItem().isEmpty()) wrong.add(new int[]{left + slot.x, top + slot.y});
        }
        g.nextStratum();
        if (guided) {
            int shut = Style.size("grid_blank");
            for (int blank : now.grid().blank()) {
                Slot slot = menuSlot(menu, blank);
                if (shut > 0 && slot != null && slot.getItem().isEmpty()) {
                    int x = left + slot.x, y = top + slot.y;
                    g.fill(x - 1, y - 1, x + 17, y + 17, AssistHud.argb(SHUT, Style.share("grid_blank")));
                }
            }
        }
        for (int[] f : faded) {
            g.fill(f[0], f[1], f[0] + 16, f[1] + 16, AssistHud.argb(COVER, Style.share(f[2] == 1 ? "grid_dim" : "grid_fade")));
        }
        for (int[] w : wrong) ring(g, w[0] - 1, w[1] - 1, w[0] + 17, w[1] + 17, AssistHud.argb(Style.color("wrong"), 1f));
        int take = Style.size("grid_take");
        List<int[]> lit = new ArrayList<>();
        Slot first = null;
        for (Slot slot : menu.getMenu().slots) {
            boolean mine = slot.container instanceof Inventory && slot.getContainerSlot() < 36 && !slot.getItem().isEmpty();
            boolean on;
            if (guided) {
                on = plan.to().contains(slot.index) || take > 0 && plan.from().contains(slot.index)
                        || take == 2 && !plan.from().isEmpty() && mine && key(GameUtil.itemName(slot.getItem())).equals(plan.item());
            } else {
                on = false;
                if (mine && wanted.contains(key(GameUtil.itemName(slot.getItem())))) old.add(new int[]{left + slot.x, top + slot.y});
            }
            if (!on) continue;
            if (first == null) first = slot;
            lit.add(new int[]{left + slot.x, top + slot.y});
            if (slot.getItem().getCount() > 1)
                counts.add(new Object[]{left + slot.x, top + slot.y, Integer.toString(slot.getItem().getCount()), "text", "count"});
        }
        if (first != null) AssistHud.renderHighlightArea(g, menu, left + first.x, top + first.y, lit, false, 0, 0);
        if (!old.isEmpty()) AssistHud.renderDepositSlots(g, old);
        g.nextStratum();
        for (Object[] c : counts) {
            number(g, (String) c[2], (Integer) c[0], (Integer) c[1], (String) c[4], Style.color((String) c[3]),
                    "count".equals(c[4]) ? 1f : Style.share("grid_number"), "need".equals(c[3]));
        }
        return first != null;
    }

    public static void number(GuiGraphicsExtractor g, String text, int x, int y, String at, int rgb, float scale, boolean plate) {
        var font = Minecraft.getInstance().font;
        float w = font.width(text) * scale, h = 8 * scale;
        boolean right = !at.endsWith("left"), low = !at.startsWith("top");
        float tx = right ? x + 17 - w : x, ty = low ? y + 17 - h : y;
        if (plate && Style.size("grid_plate") > 0) {
            int px = right ? (int) Math.floor(tx) - 1 : x - 1, py = low ? (int) Math.floor(ty) - 1 : y - 1;
            g.fill(px, py, px + (int) Math.ceil(w) + 1, py + (int) Math.ceil(h) + 1, AssistHud.argb(0x000000, Style.share("grid_plate")));
        }
        g.pose().pushMatrix();
        g.pose().translate(tx, ty);
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, AssistHud.argb(rgb, 1f), true);
        g.pose().popMatrix();
    }

    private static Slot menuSlot(AbstractContainerScreen<?> menu, int index) {
        for (Slot slot : menu.getMenu().slots) {
            if (slot.index == index && !(slot.container instanceof Inventory)) return slot;
        }
        return null;
    }

    private static String key(String name) {
        if (name == null || name.isEmpty()) return "";
        if (KEYS.size() > KEYS_KEPT) KEYS.clear();
        return KEYS.computeIfAbsent(name, n -> GAPS.matcher(ODD.matcher(GameUtil.strip(n)).replaceAll(" ")).replaceAll(" ")
                .trim().toLowerCase(Locale.ROOT));
    }

    static void ring(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y0 + 1, argb);
        g.fill(x0, y1 - 1, x1, y1, argb);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, argb);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, argb);
    }
}
