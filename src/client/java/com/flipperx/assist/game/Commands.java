package com.flipperx.assist.game;

import java.util.Locale;
import java.util.Set;

public final class Commands {
    private static final Set<String> NEVER = Set.of("pay", "trade", "coopadd", "coopkick", "coopsalvage",
            "msg", "message", "tell", "w", "whisper", "r", "reply", "me", "say", "shout", "chat", "boop",
            "p", "party", "pc", "pchat", "g", "guild", "gc", "gchat", "oc", "ochat", "ac", "achat", "cc", "coopchat",
            "f", "friend", "friends");
    private static final Set<String> OWN = Set.of("assist", "flipperx");

    private Commands() {}

    public static boolean sends(String command) {
        if (command == null || command.isBlank() || command.length() > 200) return false;
        for (int i = 0; i < command.length(); i++) if (command.charAt(i) < ' ' || command.charAt(i) == '\u00a7') return false;
        String first = first(command);
        return !first.isEmpty() && !NEVER.contains(first) && !OWN.contains(first);
    }

    public static boolean clicks(String command) {
        String plain = command != null && command.startsWith("/") ? command.substring(1) : command;
        return sends(plain) || plain != null && OWN.contains(first(plain));
    }

    private static String first(String command) {
        int space = command.indexOf(' ');
        String word = space < 0 ? command : command.substring(0, space);
        return word.substring(word.lastIndexOf(':') + 1).toLowerCase(Locale.ROOT);
    }
}
