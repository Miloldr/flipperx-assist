package com.flipperx.assist.hud;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class GridGuide {
    private GridGuide() {}

    public record Cell(int slot, String want, int need, String have, int count, int max) {
        boolean blank() { return have.isEmpty(); }
        boolean wrong() { return !blank() && !have.equals(want); }
        int spare() { return count - Math.min(need, max); }
        int missing() { return want.isEmpty() || wrong() ? 0 : Math.max(0, Math.min(need, max) - count); }
    }

    public record Stack(int slot, String key, int count, int max) {}

    public record Plan(String line, String item, int count, List<Integer> from, List<Integer> to, List<Integer> wrong) {
        static final Plan NONE = new Plan("", "", 0, List.of(), List.of(), List.of());

        public boolean result() { return "take_made".equals(line); }
        public boolean says() { return !line.isEmpty(); }
    }

    public static Plan plan(List<Cell> cells, Stack hand, List<Stack> bag, List<Integer> free, int madeSlot, String made,
                            boolean ready) {
        List<Integer> wrong = new ArrayList<>();
        for (Cell c : cells) if (c.wrong()) wrong.add(c.slot());
        if (hand == null || hand.count() <= 0) return empty(cells, bag, wrong, madeSlot, made, ready);
        if (hand.key().equals(made)) return new Plan("put_made", made, 0, List.of(), room(hand, bag, free, cells), wrong);
        List<Cell> open = open(cells, hand.key());
        if (!open.isEmpty()) return place(open, hand, bag, wrong);
        boolean ours = cells.stream().anyMatch(c -> c.want().equals(hand.key()));
        if (!ours) return new Plan("", "", 0, List.of(), List.of(), wrong);
        return new Plan("back", hand.key(), 0, List.of(), room(hand, bag, free, cells), wrong);
    }

    private static Plan empty(List<Cell> cells, List<Stack> bag, List<Integer> wrong, int madeSlot, String made,
                              boolean ready) {
        if (!wrong.isEmpty()) return new Plan("wrong", "", wrong.size(), List.of(), List.of(), wrong);
        for (Cell c : cells) {
            if (c.missing() <= 0) continue;
            int total = 0, held = 0;
            for (Cell o : open(cells, c.want())) total += o.missing();
            for (Stack s : bag) if (s.key().equals(c.want())) held += s.count();
            if (!ready && held < total) {
                Plan even = even(cells, c.want(), total - held, wrong);
                if (even != null) return even;
            }
            Stack best = null;
            for (Stack s : bag) {
                if (!s.key().equals(c.want())) continue;
                boolean enough = s.count() >= total, had = best != null && best.count() >= total;
                if (best == null || (enough ? !had || s.count() < best.count() : !had && s.count() > best.count())) best = s;
            }
            if (best != null) return new Plan("take", c.want(), best.count(), List.of(best.slot()), List.of(), wrong);
        }
        return ready ? new Plan("take_made", made, 0, List.of(), List.of(madeSlot), wrong) : Plan.NONE;
    }

    private static Plan even(List<Cell> cells, String key, int lacking, List<Integer> wrong) {
        List<Cell> over = new ArrayList<>();
        for (Cell c : cells) if (c.want().equals(key) && c.have().equals(key) && c.spare() > 0) over.add(c);
        over.sort(Comparator.comparingInt(Cell::spare).reversed());
        List<Integer> from = new ArrayList<>();
        for (Cell c : over) {
            if (lacking <= 0) break;
            from.add(c.slot());
            lacking -= c.spare();
        }
        return lacking > 0 || from.isEmpty() ? null : new Plan(from.size() == 1 ? "even_one" : "even", key, from.size(), List.of(), from, wrong);
    }

    public static boolean adds(Stack hand, List<Stack> bag, String key) {
        return hand != null && hand.key().equals(key) || bag.stream().anyMatch(s -> s.key().equals(key));
    }

    private static Plan place(List<Cell> open, Stack hand, List<Stack> bag, List<Integer> wrong) {
        int held = hand.count(), spare = held, others = 0;
        for (Cell c : open) spare -= c.missing();
        for (Stack s : bag) if (s.key().equals(hand.key())) others += s.count();
        spare = Math.max(0, spare + others);
        if (held < open.size()) {
            for (Stack s : bag) {
                if (held > 1 && s.key().equals(hand.key()) && s.count() + held <= s.max())
                    return new Plan("add", hand.key(), held, List.of(s.slot()), List.of(), wrong);
            }
            List<Cell> least = new ArrayList<>(open);
            least.sort(Comparator.comparingInt(Cell::missing).reversed());
            return lit(least.subList(0, held), hand, wrong);
        }
        if (over(open, held) <= spare) return lit(open, hand, wrong);
        List<Cell> most = new ArrayList<>(open);
        most.sort(Comparator.comparingInt(Cell::missing).reversed());
        for (int n = Math.min(held, most.size()); n > 0; n--) {
            if (over(most.subList(0, n), held) <= spare) return lit(most.subList(0, n), hand, wrong);
        }
        Cell least = most.get(most.size() - 1);
        return new Plan("some", hand.key(), Math.min(least.missing(), held), List.of(), List.of(least.slot()), wrong);
    }

    private static int over(List<Cell> cells, int held) {
        int each = held / cells.size(), over = 0;
        for (Cell c : cells) over += Math.max(0, Math.min(each, c.max() - c.count()) - c.missing());
        return over;
    }

    private static Plan lit(List<Cell> cells, Stack hand, List<Integer> wrong) {
        List<Integer> to = cells.stream().map(Cell::slot).toList();
        return new Plan(to.size() == 1 ? "one" : "drag", hand.key(), to.size(), List.of(), to, wrong);
    }

    private static List<Cell> open(List<Cell> cells, String key) {
        List<Cell> out = new ArrayList<>();
        for (Cell c : cells) if (c.want().equals(key) && c.missing() > 0) out.add(c);
        return out;
    }

    private static List<Integer> room(Stack hand, List<Stack> bag, List<Integer> free, List<Cell> cells) {
        for (Stack s : bag) if (s.key().equals(hand.key()) && s.count() + hand.count() <= s.max()) return List.of(s.slot());
        if (!free.isEmpty()) return List.of(free.get(0));
        for (Cell c : cells) if (c.have().equals(hand.key()) && c.count() + hand.count() <= c.max()) return List.of(c.slot());
        return List.of();
    }
}
