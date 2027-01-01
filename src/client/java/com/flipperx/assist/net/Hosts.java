package com.flipperx.assist.net;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

public final class Hosts {
    public static final String SITE = "bazaarassist.com";
    public static final String OLD_SITE = "flipperx.digital";
    public static final boolean DEV = System.getProperty("bzassist.dev") != null;
    private static final Set<String> SITES = Set.of(SITE, "www." + SITE, OLD_SITE, "www." + OLD_SITE);
    private static final Set<String> APIS = Set.of("api." + SITE, "api." + OLD_SITE);
    private static final Set<String> LINKS = Set.of("discord.gg", "discord.com", "status." + OLD_SITE,
            "status." + SITE, "github.com", "modrinth.com");

    private static volatile String home = OLD_SITE;

    private Hosts() {}

    public static String home() {
        return home;
    }

    public static void home(String host) {
        home = SITE.equals(host) ? SITE : OLD_SITE;
    }

    public static String api(String path) {
        return DEV ? "http://127.0.0.1:8000" + path : "https://api." + OLD_SITE + path;
    }

    public static URI socket(boolean backup) {
        return URI.create(DEV ? "ws://127.0.0.1:8000/ws/assist" : "wss://bot." + (backup ? SITE : OLD_SITE) + "/ws/assist");
    }

    public static boolean login(URI uri) {
        return plain(uri) && SITES.contains(host(uri)) && "/assist/link".equals(uri.getRawPath());
    }

    public static boolean site(URI uri) {
        return plain(uri) && SITES.contains(host(uri));
    }

    public static boolean opens(URI uri) {
        return site(uri) || plain(uri) && LINKS.contains(host(uri));
    }

    public static boolean picture(URI uri) {
        return DEV || plain(uri) && (APIS.contains(host(uri)) || SITES.contains(host(uri)));
    }

    public static URI parse(String url) {
        try {
            return url == null ? null : URI.create(url);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean plain(URI uri) {
        return uri != null && "https".equals(uri.getScheme()) && uri.getHost() != null
                && uri.getRawUserInfo() == null && uri.getPort() == -1;
    }

    private static String host(URI uri) {
        return uri.getHost().toLowerCase(Locale.ROOT);
    }
}
