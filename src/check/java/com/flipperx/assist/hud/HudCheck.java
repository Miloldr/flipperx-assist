package com.flipperx.assist.hud;

import com.flipperx.assist.AssistState;
import com.flipperx.assist.AssistState.Step;
import com.google.gson.JsonParser;

public class HudCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static Step step(String json) {
        return Step.from(JsonParser.parseString(json).getAsJsonObject());
    }

    public static void main(String[] args) {
        AssistState state = new AssistState();
        Step order = step("""
                {"kind":"click","slot":16,"click":"right","label":"Right click Create Sell Offer",
                 "cue":{"button":"Right click","action":"Create Sell Offer","detail":"2 of 7 Umber Plates"}}
                """);
        Step loading = step("""
                {"kind":"wait","label":"Loading amounts"}
                """);
        AssistState both = new AssistState();
        both.running(true);
        both.receiveStep(step("""
                {"kind":"click","slot":31,"label":"Click the price","spots":[{"slot":33,"click":true}]}
                """), false);
        check(both.stillLit(31) && both.stillLit(33) && !both.stillLit(29), "Price and duration are lit together");
        both.targetClicked(33);
        check(both.stillLit(31) && !both.stillLit(33) && !both.showTarget(), "A click on one leaves the other lit");
        both.current(false);
        check(!both.stillLit(31), "Nothing is lit on another menu");

        state.running(true);
        state.receiveStep(order, false);
        state.targetClicked();
        long start = state.dimSince();
        check(start > 0 && !state.showTarget() && state.current(), "Hide the target but retain input guards");
        check(AssistHud.stepAlpha(start, start) == 1f, "Start at full opacity");
        float halfway = AssistHud.stepAlpha(start, start + 50);
        check(halfway < 1f && halfway > 0.4f, "Fade over multiple frames");
        check(AssistHud.stepAlpha(start, start + 100) == 0.4f, "Reach 40% after 100ms");
        state.receiveStep(loading, true);
        state.current(true);
        check(!state.showTarget() && state.dimSince() == start, "A pending reply cannot relight the old slot");
        check(state.step() == order && AssistHud.stepAlpha(start, start + 5000) == 0.4f,
                "Keep the original instruction through long waits");
        state.receiveStep(order, false);
        check(state.showTarget() && AssistHud.stepAlpha(state.dimSince(), start + 5010) == 1f,
                "Even an identical instruction returns at full opacity");
        state.current(false);
        check(!state.showTarget() && state.dimSince() != 0, "A changed menu dims the step without a click");
        state.receiveStep(loading, false);
        check(state.dimSince() == 0 && state.step() == loading, "Display a real wait immediately");
        state.receiveStep(step("""
                {"kind":"click","slot":32,"guard":{"clicks":2,"id":"craft"}}
                """), false);
        state.targetClicked();
        check(state.showTarget(), "Keep the target for repeated clicks");
        state.receiveStep(order, false);
        state.targetClicked();
        state.slow(true);
        check(AssistHud.shown(state).label().equals("Slow connection.") && state.step() == order,
                "A long wait says so and keeps the step");
        state.receiveStep(order, false);
        check(AssistHud.shown(state) == order, "The next step takes the line away");
        state.slow(true);
        state.disconnected();
        check(AssistHud.shown(state) == Step.NONE, "Offline is not a slow connection");
        state.running(true);
        state.receiveStep(order, false);
        state.targetClicked();
        state.disconnected();
        check(state.dimSince() == 0 && !state.showTarget(), "Disconnect clears the transition");
    }
}
