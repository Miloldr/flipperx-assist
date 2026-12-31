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
        int held, max = 64, moves;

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
                ready &= want[i].equals(have[i]) && (want[i].isEmpty() || count[i] >= Math.min(need[i], max));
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

        boolean play() {
            for (moves = 0; moves < 60; moves++) {
                Plan p = plan();
                switch (p.line()) {
                    case "take_made" -> { return held == 0; }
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

        Random r = new Random(7);
        int stuck = 0, most = 0, runs = 40_000;
        long moves = 0;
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
        }
        check(stuck == 0, "Every grid can be filled by following the guide, " + stuck + " of " + runs + " could not");
        System.out.println("Grid checks passed. " + runs + " grids, " + moves * 10 / runs / 10.0 + " moves on average, " + most + " at most");
    }
}
