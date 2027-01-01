package com.flipperx.assist.game;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class KeysCheck {
    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static MenuKeys.Button repeat, confirm;

    static final String SPECS = """
            {"fuse":{"switch":{"id":"fuse_keys","label":"Fusion keys"},
             "keys":{"fuse_repeat":{"label":"Repeat","default":"z"},"fuse_confirm":{"label":"Confirm","default":"key.keyboard.x"}},
             "buttons":[{"key":"fuse_repeat","title":"Fusion Box","name":"Repeat Previous Fusion"},
              {"key":"fuse_confirm","title":"Confirm Fusion","name":"Fusion","after":"Repeat Previous Fusion","counts":true},
              {"key":"fuse_repeat","title":"Other Menu","name":"Anything"},{"key":"nobody","title":"A","name":"B"}]},
             "broken":{"switch":5,"buttons":"no"}}
            """;

    static void step(String id, int done, int want, boolean ready) {
        MenuKeys.receive(JsonParser.parseString("""
                {"keys":{"use":"fuse","id":"%s","done":%d,"want":%d,"ready":%s}}
                """.formatted(id, done, want, ready)).getAsJsonObject());
    }

    static int view = 1;

    static void fuse(long now, boolean onStep) {
        MenuKeys.clicked(confirm, "Fusion", onStep, ++view, now);
    }

    static void repeat(long now) {
        MenuKeys.clicked(repeat, "Repeat Previous Fusion", false, ++view, now);
    }

    public static void main(String[] args) {
        MenuKeys.specs(JsonParser.parseString(SPECS));
        MenuKeys.Spec fuse = MenuKeys.read(JsonParser.parseString(SPECS).getAsJsonObject().getAsJsonObject("fuse"));
        repeat = fuse.on("Fusion Box");
        confirm = fuse.on("Confirm Fusion");
        check(fuse.buttons().size() == 2 && fuse.on("Other Menu") == null, "A key has one button");
        check(fuse.keys().get(0).normal().equals("key.keyboard.z") && fuse.keys().get(1).normal().equals("key.keyboard.x"), "Keys by letter or name");
        long t = 1_000_000;
        step("a", 0, 4, false);
        check(!MenuKeys.may(repeat, false, t) && !MenuKeys.may(confirm, false, t), "Nothing before the first fusion");
        check(MenuKeys.may(confirm, true, t), "Fusion, once the server points at it");
        fuse(t, true);
        check(MenuKeys.left(t) == 3, "A click counts before the chat says so");
        check(!MenuKeys.may(repeat, false, t), "No repeat until the first fusion is heard");

        step("a", 1, 4, true);
        check(MenuKeys.left(t) == 3, "The chat line takes the click's place");
        check(MenuKeys.may(repeat, false, t), "Repeat without waiting for the step");
        check(!MenuKeys.may(confirm, false, t), "Fusion only after Repeat");
        repeat(t + 100);
        check(MenuKeys.may(confirm, false, t + 200), "Fusion after Repeat without waiting for the step");
        fuse(t + 200, false);
        MenuKeys.clicked(confirm, "Fusion", false, view, t + 250);
        check(MenuKeys.left(t + 250) == 2, "A second click on the same menu is not a second fusion");

        repeat(t + 300);
        fuse(t + 400, false);
        repeat(t + 500);
        fuse(t + 600, false);
        check(MenuKeys.left(t + 600) == 0 && !MenuKeys.may(repeat, false, t + 700), "It stops at the number wanted");
        step("a", 3, 4, true);
        check(MenuKeys.left(t + 700) == 0, "Two were heard, one is on its way");
        check(MenuKeys.left(t + 3700) == 1, "One never heard of is asked for again");
        check(MenuKeys.report().get("n").getAsInt() == 4, "Every Fusion click is reported");

        step("b", 2, 9, true);
        check(MenuKeys.left(t) == 7 && MenuKeys.report().get("n").getAsInt() == 2, "A new step counts from what it has");
        MenuKeys.clicked(repeat, "Folf", false, ++view, t);
        check(!MenuKeys.may(confirm, false, t), "No Fusion after another shard was picked");
        fuse(t, false);
        check(MenuKeys.left(t) == 7, "Another recipe is not counted");
        repeat(t + 100);
        check(!MenuKeys.may(confirm, false, t + 200) && !MenuKeys.may(repeat, false, t + 200), "Repeat would make the other recipe");
        fuse(t + 300, true);
        check(MenuKeys.may(repeat, false, t + 400), "Ours again once the server pointed at Fusion");

        MenuKeys.receive(new JsonObject());
        check(MenuKeys.report() == null && MenuKeys.left(t) == 0, "Over with the step");
        System.out.println("keys ok");
    }
}
