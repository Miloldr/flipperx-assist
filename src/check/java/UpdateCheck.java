import com.flipperx.assist.net.VersionCheck;
import com.flipperx.assist.update.Updater;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CompletionException;
import java.util.zip.*;

public class UpdateCheck {
    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    static byte[] jar(String id, String version) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("com/flipperx/Placeholder.class"));
            zip.write(new byte[]{1, 2, 3});
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(("{\"id\":\"" + id + "\",\"version\":\"" + version + "\"}").getBytes(StandardCharsets.UTF_8));
        }
        return out.toByteArray();
    }
    static byte[] entries(String[][] files) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String[] f : files) {
                zip.putNextEntry(new ZipEntry(f[0]));
                zip.write(f[1] == null ? new byte[]{1, 2, 3} : f[1].getBytes(StandardCharsets.UTF_8));
            }
        }
        return out.toByteArray();
    }
    static String sha(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
    static String downloadFailure(VersionCheck.Release release, Path dir) {
        try {
            Updater.download(release, dir, "bzassist/check").join();
            return "no failure";
        } catch (CompletionException e) {
            return Updater.reason(e);
        }
    }
    static String tampered(String sha) {
        return (sha.charAt(0) == '0' ? "1" : "0") + sha.substring(1);
    }
    static boolean refused(Runnable r) {
        try {
            r.run();
            return false;
        } catch (Updater.UpdateException e) {
            return true;
        }
    }
    public static void main(String[] args) throws Exception {
        VersionCheck.Release release = VersionCheck.parse(
                "{\"version\":\"0.1.16\",\"url\":\"https://flipperx.digital/assistmod\",\"download\":\"/public/assistmod\","
                        + "\"sha256\":\"ab\",\"size\":10}");
        check(release.download().toString().equals("https://api.flipperx.digital/public/assistmod"),
                "Download path did not resolve against the API host: " + release.download());
        check(release.installable(), "A full answer was not installable");
        check(VersionCheck.parse("{\"version\":\"0.1.16\",\"download\":\"https://example.com/x.jar\",\"sha256\":\"ab\"}")
                .download() == null, "A download on another host was accepted");
        VersionCheck.Release old = VersionCheck.parse("{\"version\":\"0.1.16\",\"url\":\"https://flipperx.digital/assistmod\"}");
        check(!old.installable() && old.size() == -1, "An answer without a download was installable");
        check(VersionCheck.parse("{\"version\":null}") == null, "No version still made a release");

        byte[] good = jar("bzassist", "0.1.16");
        Updater.verify(good, sha(good), "0.1.16");
        Updater.verify(good, sha(good).toUpperCase(), "0.1.16");
        String goodSha = sha(good);
        String wrongSha = tampered(goodSha);
        check(refused(() -> Updater.verify(good, wrongSha, "0.1.16")), "A wrong checksum was accepted");
        check(refused(() -> Updater.verify(good, null, "0.1.16")), "A missing checksum was accepted");
        check(refused(() -> Updater.verify(good, sha(good), "0.1.17")), "A jar of another version was accepted");
        byte[] other = jar("somethingelse", "0.1.16");
        check(refused(() -> Updater.verify(other, sha(other), "0.1.16")), "A jar of another mod was accepted");
        byte[] junk = "not a zip".getBytes(StandardCharsets.UTF_8);
        check(refused(() -> Updater.verify(junk, sha(junk), "0.1.16")), "A file that is not a jar was accepted");
        byte[] sneaky = jar("bzassist", "../../evil");
        check(refused(() -> Updater.verify(sneaky, sha(sneaky), "../../evil")), "A version that walks out of the folder was accepted");

        Path dir = Files.createTempDirectory("bzassist-update-check");
        try {
            Path installed = dir.resolve("bazaar-assist-0.1.15.jar");
            Files.write(installed, jar("bzassist", "0.1.15"));
            Files.write(dir.resolve("bazaar-assist-0.1.14.jar.pending"), jar("bzassist", "0.1.14"));
            Files.write(dir.resolve("bazaar-assist-0.1.16.jar.pending"), jar("bzassist", "0.1.16"));
            Files.write(dir.resolve("bazaar-assist-0.1.17.jar.pending"), jar("bzassist", "0.1.17"));
            Files.write(dir.resolve("bazaar-assist-0.1.18.jar.pending"), junk);
            Files.write(dir.resolve("bazaar-assist-0.1.19.jar.part"), good);
            Path newest = Updater.newestPending(dir, "0.1.15");
            check(newest != null && newest.getFileName().toString().equals("bazaar-assist-0.1.17.jar.pending"),
                    "Picked the wrong pending update: " + newest);
            try (var files = Files.list(dir)) {
                List<String> left = files.map(p -> p.getFileName().toString()).sorted().toList();
                check(left.equals(List.of("bazaar-assist-0.1.15.jar", "bazaar-assist-0.1.17.jar.pending")),
                        "Stale or broken pending files were left behind: " + left);
            }
            check(Updater.newestPending(dir, "0.1.17") == null, "A pending update no newer than the running jar was kept");

            Path staged = Updater.stage(dir, "0.1.16", good);
            check(staged.getFileName().toString().equals("bazaar-assist-0.1.16.jar.pending"), "Staged under the wrong name");
            check(Updater.pendingVersion().equals("0.1.16"), "Staging did not record the version");
            Path target = Updater.targetFor(staged);
            check(target.getFileName().toString().equals("bazaar-assist-0.1.16.jar"), "Wrong install name: " + target);

            Updater.apply(installed, staged, target);
            check(!Files.exists(installed) && !Files.exists(staged), "The old jar or the staged file was left behind");
            check(Arrays.equals(Files.readAllBytes(target), good), "The installed jar is not the downloaded one");

            Path stuck = dir.resolve("bazaar-assist-0.1.16-locked.jar");
            Files.createDirectories(stuck.resolve("inside"));
            Path next = Updater.stage(dir, "0.1.17", jar("bzassist", "0.1.17"));
            Path nextTarget = Updater.targetFor(next);
            Updater.apply(stuck, next, nextTarget);
            check(Files.exists(nextTarget) && !Files.exists(next),
                    "An old jar that could not be removed stopped the new one going in");
            check(Files.exists(stuck), "The locked old jar was not simply left for the next start");
            Files.delete(stuck.resolve("inside"));
            Files.delete(stuck);

            Files.write(dir.resolve("bazaar-assist-0.1.15.jar"), jar("bzassist", "0.1.15"));
            Files.write(dir.resolve("bzassist-0.1.16.jar"), jar("bzassist", "0.1.16"));
            Files.write(dir.resolve("bazaar-assist-0.1.17 (1).jar"), jar("bzassist", "0.1.17"));
            Files.write(dir.resolve("bazaar-assist-0.1.18.jar"), jar("bzassist", "0.1.18"));
            Files.write(dir.resolve("bazaar-assist-renamed.jar"), jar("somethingelse", "0.0.1"));
            Files.write(dir.resolve("othermod-0.0.1.jar"), jar("bzassist", "0.0.1"));
            Updater.pruneOlder(nextTarget, "0.1.17");
            try (var files = Files.list(dir)) {
                List<String> left = files.map(p -> p.getFileName().toString()).sorted().toList();
                check(left.equals(List.of("bazaar-assist-0.1.17 (1).jar", "bazaar-assist-0.1.17.jar",
                                "bazaar-assist-0.1.18.jar", "bazaar-assist-renamed.jar", "othermod-0.0.1.jar")),
                        "Pruning removed the wrong jars: " + left);
            }

            Path leftBehind = dir.resolve("bazaar-assist-0.1.16.jar");
            Files.write(leftBehind, jar("bzassist", "0.1.16"));
            var open = Files.getPosixFilePermissions(dir);
            Files.setPosixFilePermissions(dir, java.nio.file.attribute.PosixFilePermissions.fromString("r-xr-xr-x"));
            Updater.pruneOlder(nextTarget, "0.1.17");
            check(Files.exists(leftBehind) && "0.1.16".equals(Updater.oldVersion()) && Updater.oldWhy() != null,
                    "A jar that could not be deleted was not noted");
            Files.setPosixFilePermissions(dir, open);
            Updater.pruneAgain();
            check(!Files.exists(leftBehind), "The jar left behind was not deleted later");

            byte[] served = jar("bzassist", "0.1.19");
            List<String> agents = Collections.synchronizedList(new ArrayList<>());
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/public/assistmod", exchange -> {
                agents.add(exchange.getRequestHeaders().getFirst("User-Agent"));
                exchange.sendResponseHeaders(200, served.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(served);
                }
            });
            server.createContext("/missing", exchange -> {
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
            });
            server.start();
            try {
                URI base = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
                Updater.download(new VersionCheck.Release("0.1.19", VersionCheck.page(), base.resolve("/public/assistmod"),
                        sha(served), served.length), dir, "bzassist/0.1.18").join();
                check(Arrays.equals(Files.readAllBytes(dir.resolve("bazaar-assist-0.1.19.jar.pending")), served),
                        "The downloaded jar was not staged");
                check(Updater.pendingVersion().equals("0.1.19"), "The download did not record its version");
                check(agents.equals(List.of("bzassist/0.1.18")), "The download did not name itself: " + agents);

                String bad = downloadFailure(new VersionCheck.Release("0.1.19", VersionCheck.page(),
                        base.resolve("/public/assistmod"), tampered(sha(served)), served.length), dir);
                check(bad.contains("checksum"), "A tampered download gave: " + bad);
                String cut = downloadFailure(new VersionCheck.Release("0.1.19", VersionCheck.page(),
                        base.resolve("/public/assistmod"), sha(served), served.length + 1), dir);
                check(cut.contains("bytes"), "A short download gave: " + cut);
                String missing = downloadFailure(new VersionCheck.Release("0.1.19", VersionCheck.page(),
                        base.resolve("/missing"), sha(served), served.length), dir);
                check(missing.contains("404"), "A missing file gave: " + missing);
                check(Files.exists(dir.resolve("bazaar-assist-0.1.19.jar.pending")),
                        "A failed download removed the update that was already staged");
            } finally {
                server.stop(0);
            }
        } finally {
            try (var files = Files.walk(dir)) {
                files.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
        Path mods = Files.createTempDirectory("bzassist-failure-check").resolve("mods");
        Path otherMods = mods.getParent().resolve("other").resolve("mods");
        Files.createDirectories(mods);
        Files.createDirectories(otherMods);
        try {
            Path running = mods.resolve("bazaar-assist-0.1.20.jar");
            Files.write(running, jar("bzassist", "0.1.20"));
            check(Updater.failure(running, "0.1.20", null, null) == null, "No update tried still read as a failure");
            check(Updater.failure(running, "0.1.20", "0.1.20", mods) == null, "An update that went in read as a failure");
            check(Updater.failure(running, "0.1.21", "0.1.20", mods) == null, "An older tried version read as a failure");

            Files.write(mods.resolve("bazaar-assist-0.1.21.jar.pending"), jar("bzassist", "0.1.21"));
            check(Arrays.equals(Updater.failure(running, "0.1.20", "0.1.21", mods), new String[]{"not_installed", "0.1.21"}),
                    "A pending file the close tried to install was not reported");
            check(Arrays.equals(Updater.failure(running, "0.1.20", null, null), new String[]{"not_run", "0.1.21"}),
                    "A pending file no close got to was not reported");
            check(Updater.moveIn(mods.resolve("bazaar-assist-0.1.21.jar.pending")), "The pending jar did not move in");
            check(Files.exists(running) && Files.exists(mods.resolve("bazaar-assist-0.1.21.jar"))
                    && !Files.exists(mods.resolve("bazaar-assist-0.1.21.jar.pending")), "Moving in left the wrong files");
            check(Updater.failure(running, "0.1.20", null, null) == null, "A jar moved in still read as a failure");
            check(!Updater.moveIn(mods.resolve("bazaar-assist-0.1.21.jar.pending")), "A missing pending jar moved in");
            Files.delete(mods.resolve("bazaar-assist-0.1.21.jar"));

            check(Arrays.equals(Updater.failure(running, "0.1.20", "0.1.21", mods), new String[]{"lost", "0.1.21"}),
                    "An installed jar that vanished was not reported");
            Files.write(otherMods.resolve("bazaar-assist-0.1.21.jar"), jar("bzassist", "0.1.21"));
            check(Updater.failure(running, "0.1.20", "0.1.21", otherMods) == null,
                    "Another game folder that did update made this one read as failed");
            check(Arrays.equals(Updater.failure(running, "0.1.20", "0.1.21", mods), new String[]{"lost", "0.1.21"}),
                    "The update's own folder was skipped as another game folder");

            Files.write(mods.resolve("bazaar-assist-0.1.21.jar"), jar("bzassist", "0.1.21"));
            Files.write(mods.resolve("othermod.jar"), jar("somethingelse", "9.9.9"));
            check(Arrays.equals(Updater.failure(running, "0.1.20", "0.1.21", mods), new String[]{"shadowed", "0.1.21"}),
                    "A newer jar the loader passed over was not reported");

            check(Updater.where(Path.of("C:\\Users\\Some One\\AppData\\Roaming\\.minecraft\\mods\\x.jar")).equals("minecraft"),
                    "A plain .minecraft jar was not named");
            check(Updater.where(Path.of("/home/a/.lunarclient/profiles/vanilla/26.2/mods/x.jar")).equals("lunar"),
                    "A Lunar jar was not named");
            check(Updater.where(Path.of("/tmp/cache/x.jar")).equals("other-notmods"),
                    "A jar outside any mods folder was not marked");
        } finally {
            try (var files = Files.walk(mods.getParent())) {
                files.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
        byte[] first = entries(new String[][]{{"META-INF/MANIFEST.MF", "one"}, {"a.class", null}, {"fabric.mod.json", "{}"}});
        byte[] second = entries(new String[][]{{"fabric.mod.json", "{}"}, {"META-INF/MANIFEST.MF", "two"}, {"a.class", null}});
        byte[] edited = entries(new String[][]{{"a.class", "x"}, {"fabric.mod.json", "{}"}});
        check(Updater.contentSha256(first).equals("e5c85ca96a7ac19f8d8a930f374d2908147c1fb6314e8055da9666765cef0e49"),
                "The content hash does not match the backend's");
        check(Updater.contentSha256(first).equals(Updater.contentSha256(second)), "Entry order or manifest changed the content hash");
        check(!sha(first).equals(sha(second)), "The two test jars came out the same");
        check(!Updater.contentSha256(first).equals(Updater.contentSha256(edited)), "An edited class kept the content hash");
        System.out.println("UpdateCheck passed");
    }
}
