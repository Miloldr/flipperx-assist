package com.flipperx.assist;

import com.flipperx.assist.game.AhMenus;

public final class CoflPause {
    private CoflPause() {}

    public static boolean active() {
        AssistState state = AssistClient.state();
        return state.running() || state.resumePending() || AhMenus.ours();
    }
}
