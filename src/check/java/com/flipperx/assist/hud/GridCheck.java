package com.flipperx.assist.hud;

import com.flipperx.assist.hud.GridGuide.Cell;
import com.flipperx.assist.hud.GridGuide.Plan;
import com.flipperx.assist.hud.GridGuide.Stack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class GridCheck {
    private static final int[] GRID = {10, 11, 12, 19, 20, 21, 28, 29, 30};
    private static final int MADE = 23;

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static final class Table {
        final String[] want = new String[9], have = new String[9];
        final int[] need = new int[9], count = new int[9];
        final List<String> keys = new ArrayList<>();
        final List<Integer> counts = new ArrayList<>();
        String hand = "";
        int held, max = 64, moves, per, left, evens, clicks, rights;

        Table() {
            for (int i = 0; i < 9; i++) want[i] = have[i] = "";
        }

        Table cell(int i, String key, int n) {
            want[i] = key;
            need[i] = n;
            return this;
        }

        Table bag(String key, int n) {
            keys.add(key);
            counts.add(n);
            return this;
        }

        Plan plan() {
            List<Cell> cells = new ArrayList<>();
            boolean ready = true;
            for (int i = 0; i < 9; i++) {
                cells.add(new Cell(GRID[i], want[i], need[i], have[i], count[i], max));
                ready &= want[i].equals(have[i]) && (want[i].isEmpty() || count[i] >= (per > 0 ? per : Math.min(need[i], max)));
            }
            List<Stack> bag = new ArrayList<>();
            List<Integer> free = new ArrayList<>();
            for (int i = 0; i < counts.size(); i++) {
                if (counts.get(i) > 0) bag.add(new Stack(100 + i, keys.get(i), counts.get(i), max));
                else free.add(100 + i);
            }
            free.add(200);
            return GridGuide.plan(cells, held > 0 ? new Stack(-1, hand, held, max) : null, bag, free, MADE, "made", ready);
        }

        int at(int slot) {
            for (int i = 0; i < 9; i++) if (GRID[i] == slot) return i;
            return -1;
        }

        void put(int slot, int n) {
            int i = at(slot), fits = Math.min(n, max - count[i]);
            have[i] = hand;
            count[i] += fits;
            held -= fits;
        }

        boolean step() {
            Plan p = plan();
            switch (p.line()) {
                case "take" -> {
                    int i = p.from().get(0) - 100;
                    hand = keys.get(i);
                    held = counts.get(i);
                    counts.set(i, 0);
                }
                case "add" -> {
                    int i = p.from().get(0) - 100;
                    counts.set(i, counts.get(i) + held);
                    held = 0;
                }
                case "drag", "one" -> {
                    int each = held / p.to().size();
                    for (int slot : p.to()) put(slot, each);
                }
                default -> { return false; }
            }
            return true;
        }

        boolean play() {
            for (moves = 0; moves < 80; moves++) {
                Plan p = plan();
                clicks += "some".equals(p.line()) ? p.count() : 1;
                if ("some".equals(p.line())) rights = Math.max(rights, p.count());
                switch (p.line()) {
                    case "take_made" -> {
                        if (per <= 0) return held == 0;
                        left--;
                        for (int i = 0; i < 9; i++) {
                            if (want[i].isEmpty()) continue;
                            count[i] -= per;
                            need[i] = per * left;
                            if (count[i] <= 0) have[i] = "";
                        }
                        if (left <= 0) return held == 0;
                    }
                    case "even", "even_one" -> {
                        int i = at(p.to().get(0));
                        bag(have[i], count[i]);
                        have[i] = "";
                        count[i] = 0;
                        evens++;
                    }
                    case "take" -> {
                        int i = p.from().get(0) - 100;
                        hand = keys.get(i);
                        held = counts.get(i);
                        counts.set(i, 0);
                    }
                    case "add" -> {
                        int i = p.from().get(0) - 100;
                        counts.set(i, counts.get(i) + held);
                        held = 0;
                    }
                    case "drag", "one" -> {
                        int each = held / p.to().size();
                        check(each > 0, "A drag has one for every lit slot");
                        for (int slot : p.to()) put(slot, each);
                    }
                    case "some" -> put(p.to().get(0), p.count());
                    case "back" -> {
                        int i = p.to().get(0) - 100;
                        if (i >= 0 && i < counts.size() && keys.get(i).equals(hand)) counts.set(i, counts.get(i) + held);
                        else bag(hand, held);
                        held = 0;
                    }
                    default -> { return false; }
                }
            }
            return false;
        }
    }

    private static Table anvil() {
        Table t = new Table();
        for (int i : new int[]{0, 1, 2, 6, 7, 8}) t.cell(i, "claw", 16);
        return t.cell(4, "feather", 16);
    }

    private static final int[] LEGS = {0, 1, 2, 3, 5, 6, 8};

    private static Table leggings(int n) {
        Table t = new Table();
        for (int i : LEGS) t.cell(i, "frag", 10 * n);
        t.per = 10;
        t.left = n;
        return t;
    }

    public static void main(String[] args) {
        Table t = anvil().bag("claw", 64).bag("claw", 32).bag("feather", 16);
        Plan p = t.plan();
        check(p.line().equals("take") && p.from().equals(List.of(100)), "The bigger of two stacks that are both too small");
        check(t.play() && t.moves <= 9, "The Zog Anvil of Dec 30 in " + t.moves + " moves");

        t = anvil().bag("claw", 64).bag("feather", 16);
        t.hand = "claw";
        t.held = 32;
        p = t.plan();
        check(p.line().equals("drag") && p.to().equals(List.of(10, 11, 12, 28, 29, 30)) && p.count() == 6, "Six slots for a held stack");
        t.held = 2;
        check(t.plan().line().equals("drag") && t.plan().to().size() == 2, "Two left go in two slots when no stack takes them");
        t.counts.set(0, 40);
        check(t.plan().line().equals("add") && t.plan().from().equals(List.of(100)), "Two left go on the stack that has room");

        t = anvil();
        t.hand = "feather";
        t.held = 16;
        check(t.plan().line().equals("one") && t.plan().to().equals(List.of(20)), "One slot for the feathers");
        t.hand = "stone";
        check(!t.plan().says(), "Nothing is said about an item that is not ours");
        t.hand = "made";
        t.held = 1;
        check(t.plan().line().equals("put_made") && t.plan().to().equals(List.of(200)), "The finished item in the hand is put away");

        t = anvil().bag("claw", 64);
        t.have[3] = "claw";
        t.count[3] = 5;
        p = t.plan();
        check(p.line().equals("wrong") && p.wrong().equals(List.of(19)), "A slot that stays empty has something in it");

        t = new Table().cell(0, "boots", 1).cell(1, "boots", 1).cell(4, "gem", 4).bag("boots", 1).bag("boots", 1).bag("gem", 30);
        t.max = 64;
        check(t.play(), "Pieces of gear go in one by one");

        t = leggings(6);
        for (int i : LEGS) {
            t.have[i] = "frag";
            t.count[i] = i == 6 ? 36 : 64;
        }
        check(t.plan().line().equals("take_made"), "Whole stacks put in by hand: the finished ones first");
        check(t.play() && t.left == 0 && t.moves <= 30, "Six leggings from whole stacks in " + t.moves + " moves, " + t.evens + " slots emptied");
        System.out.println("Six leggings from whole stacks: " + t.moves + " moves");

        t = leggings(6).bag("frag", 64).bag("frag", 64);
        t.hand = "frag";
        t.held = 64;
        check(t.plan().line().equals("drag") && t.plan().to().size() == 7, "Fewer than the whole batch takes: still over all seven");
        for (int i = 0; i < 40 && !t.plan().line().equals("take_made"); i++) {
            check(!t.plan().line().equals("some"), "Never one by one for want of the rest");
            if (!t.step()) break;
        }
        check(t.plan().line().equals("take_made"), "What there is makes some of them");

        t = leggings(2);
        int[] odd = {15, 20, 24, 20, 24, 13, 24};
        for (int i = 0; i < 7; i++) {
            t.have[LEGS[i]] = "frag";
            t.count[LEGS[i]] = odd[i];
        }
        check(t.plan().line().equals("take_made"), "One can be made: taken before anything is moved");
        check(t.play() && t.left == 0, "Uneven slots are evened out");

        t = leggings(6);
        for (int i = 0; i < 6; i++) t.bag("frag", 64);
        t.bag("frag", 36);
        check(t.play() && t.left == 0, "Six leggings from the inventory");
        System.out.println("Six leggings from the inventory: " + t.moves + " moves");

        Random r = new Random(7);
        int stuck = 0, most = 0, runs = 40_000;
        long moves = 0, clicks = 0;
        int rights = 0;
        for (int run = 0; run < runs; run++) {
            t = new Table();
            int kinds = 1 + r.nextInt(3), at = 0;
            for (int k = 0; k < kinds; k++) {
                int slots = 1 + r.nextInt(Math.min(6, 9 - at - (kinds - k - 1))), need = 1 + r.nextInt(64), total = slots * need;
                for (int i = 0; i < slots; i++) t.cell(at++, "item" + k, need);
                if (r.nextInt(3) == 0) total += r.nextInt(40);
                while (total > 0) {
                    int n = r.nextBoolean() ? Math.min(64, total) : 1 + r.nextInt(Math.min(64, total));
                    t.bag("item" + k, n);
                    total -= n;
                }
            }
            if (!t.play()) stuck++;
            most = Math.max(most, t.moves);
            moves += t.moves;
            clicks += t.clicks;
            rights = Math.max(rights, t.rights);
        }
        check(stuck == 0, "Every grid can be filled by following the guide, " + stuck + " of " + runs + " could not");
        System.out.println("Grid checks passed. " + runs + " grids, " + moves * 10 / runs / 10.0 + " moves on average, " + most + " at most, " + clicks * 10 / runs / 10.0 + " clicks, right clicks in a row " + rights);
        stuck = most = rights = 0;
        int longs = 0;
        clicks = 0;
        for (int run = 0; run < runs; run++) {
            t = new Table();
            int slots = 2 + r.nextInt(8), need = 2 + r.nextInt(63), total = slots * need;
            for (int i = 0; i < slots; i++) {
                t.cell(i, "item", need);
                int n = Math.min(Math.min(total, 64), r.nextInt(3) == 0 ? 0 : r.nextInt(65));
                if (n > 0) t.have[i] = "item";
                t.count[i] = n;
                total -= n;
            }
            while (total > 0) {
                int n = r.nextBoolean() ? Math.min(64, total) : 1 + r.nextInt(Math.min(64, total));
                t.bag("item", n);
                total -= n;
            }
            if (!t.play()) stuck++;
            most = Math.max(most, t.moves);
            clicks += t.clicks;
            rights = Math.max(rights, t.rights);
            if (t.rights > 5) longs++;
        }
        check(stuck == 0, "Every uneven grid can be evened out, " + stuck + " of " + runs + " could not");
        System.out.println("Uneven grids: " + clicks * 10 / runs / 10.0 + " clicks on average, " + most + " moves at most, right clicks in a row " + rights + ", over 5 in " + longs * 1000 / runs / 10.0 + "%");
    }
}
