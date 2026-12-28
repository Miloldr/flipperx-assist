package com.flipperx.assist.game;

import java.util.Locale;
import java.util.Set;

public final class Commands {
    private static final Set<String> SENDS = Set.of("bz", "bazaar", "managebazaarorders", "ah", "ahs", "viewauction",
            "recipe", "viewrecipe", "viewstash", "pickupstash", "warp", "hub", "is", "craft", "call", "sbmenu",
            "sacks", "hb", "hotbar", "pets", "skyblock", "lobby", "l", "ec", "storage", "bank");
    private static final Set<String> OWN = Set.of("assist", "flipperx");

    private Commands() {}

    public static boolean sends(String command) {
        if (command == null || command.isBlank() || command.length() > 200) return false;
        for (int i = 0; i < command.length(); i++) if (command.charAt(i) < ' ' || command.charAt(i) == '\u00a7') return false;
        return SENDS.contains(first(command));
    }

    public static boolean clicks(String command) {
        String plain = command != null && command.startsWith("/") ? command.substring(1) : command;
        return sends(plain) || plain != null && OWN.contains(first(plain));
    }

    private static String first(String command) {
        int space = command.indexOf(' ');
        return (space < 0 ? command : command.substring(0, space)).toLowerCase(Locale.ROOT);
    }
}
