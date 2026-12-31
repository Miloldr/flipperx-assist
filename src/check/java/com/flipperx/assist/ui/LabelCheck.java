package com.flipperx.assist.ui;

import com.google.gson.JsonParser;

public class LabelCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static Label with(Label base, String json) {
        return base.with(JsonParser.parseString(json).getAsJsonObject());
    }

    public static void main(String[] args) {
        Label need = Label.plain("+{n}", "top_left").look("need", 100).back(80);
        check(need.filled(Label.values("n", "5")).equals("+5") && need.show() && need.backAlpha() == 80, "The number as it is");
        Label own = with(need, "{\"text\":\"{have}/{need}\",\"size\":900,\"at\":\"count\",\"font\":\"minecraft:uniform\",\"bold\":1,\"back\":\"#102030\"}");
        check(own.filled(Label.values("have", "15", "need", "20", "n", "5")).equals("15/20"), "Its own words");
        check(own.size() == 400 && own.bold() && own.backAlpha() == 80 && own.back().equals("#102030"), "Kept in its limits, the rest as before");
        check(!with(need, "{\"show\":0}").show() && with(need, "{\"size\":\"big\",\"text\":{}}").equals(need), "Hidden, and nonsense left out");
        check(need.with(null) == need, "Nothing sent changes nothing");
        float[] count = Label.plain("{n}", "count").box(11, 7), under = Label.plain("{n} left", "under").box(30, 7);
        check(count[0] == 5 && count[1] == 9, "A count stands where Minecraft has it");
        check(under[0] == -7 && under[1] == 20, "Under the slot, in the middle");
        float[] moved = with(Label.plain("x", "above"), "{\"x\":3,\"y\":-2}").box(10, 7);
        check(moved[0] == 6 && moved[1] == -13, "Moved by pixels");
        System.out.println("LabelCheck passed");
    }
}
