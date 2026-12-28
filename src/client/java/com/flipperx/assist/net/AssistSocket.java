package com.flipperx.assist.net;

import com.flipperx.assist.AssistState;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.zip.Deflater;

public final class AssistSocket {
    public static final String ARRIVED = "_arrived_ms";
    private static final Gson GSON = new Gson();
    private final Function<Boolean, URI> endpoint;
    private int failed;
    private final Consumer<JsonObject> onMessage;
    private final Executor executor;
    private final AssistState state;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private WebSocket ws;
    private boolean connecting;
    private long generation;
    private long retryAt;
    private long backoffMs = 1000;
    private long restartUntil;
    private long restartFirstMs = 300;
    private long restartWaitMs = restartFirstMs;
    private static final long RESTART_RETRY_MS = 2000;
    private static final long RESTART_WINDOW_MS = 180_000;
    private CompletableFuture<?> sends = CompletableFuture.completedFuture(null);
    private Deflater deflater;
    private volatile long heardAt;

    public AssistSocket(Function<Boolean, URI> endpoint, AssistState state, Executor executor,
                        Consumer<JsonObject> onMessage) {
        this.endpoint = endpoint;
        this.state = state;
        this.executor = executor;
        this.onMessage = onMessage;
    }

    public synchronized boolean connected() {
        return ws != null && !ws.isInputClosed() && !ws.isOutputClosed();
    }

    public synchronized long generation() { return generation; }

    public long quietMs(long now) { return now - heardAt; }

    public synchronized void connect() {
        if (connecting || connected() || System.currentTimeMillis() < retryAt) return;
        connecting = true;
        long attempt = ++generation;
        http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10))
                .buildAsync(endpoint.apply(failed / 2 % 2 == 1), new Listener(attempt))
                .whenComplete((socket, error) -> {
                    note(error == null);
                    if (error != null) dropped(attempt);
                });
    }

    private synchronized void note(boolean ok) { failed = ok ? 0 : failed + 1; }

    public synchronized boolean send(JsonObject payload) {
        if (!connected()) return false;
        WebSocket target = ws;
        long attempt = generation;
        String json = GSON.toJson(payload);
        if (deflater != null) {
            ByteBuffer frame = compress(json);
            sends = sends.thenCompose(ignored -> target.sendBinary(frame, true));
        } else {
            sends = sends.thenCompose(ignored -> target.sendText(json, true));
        }
        sends.whenComplete((ignored, error) -> {
            if (error != null) dropped(attempt);
        });
        return true;
    }

    public synchronized void expectRestart() {
        restartUntil = System.currentTimeMillis() + RESTART_WINDOW_MS;
        restartWaitMs = restartFirstMs;
    }

    public synchronized void expectRestart(long firstMs) {
        restartFirstMs = Math.clamp(firstMs, 50, 10_000);
        expectRestart();
    }

    public synchronized void deflate() {
        if (deflater == null && connected()) deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
    }

    private ByteBuffer compress(String json) {
        deflater.setInput(json.getBytes(StandardCharsets.UTF_8));
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, json.length() / 4));
        byte[] buf = new byte[8192];
        int n;
        do {
            n = deflater.deflate(buf, 0, buf.length, Deflater.SYNC_FLUSH);
            out.write(buf, 0, n);
        } while (n == buf.length);
        return ByteBuffer.wrap(out.toByteArray());
    }

    private void endDeflater() {
        if (deflater != null) deflater.end();
        deflater = null;
    }

    public synchronized void close() {
        ++generation;
        connecting = false;
        WebSocket old = ws;
        ws = null;
        retryAt = 0;
        backoffMs = 1000;
        state.disconnected();
        sends = CompletableFuture.completedFuture(null);
        endDeflater();
        if (old != null) old.abort();
    }

    private synchronized void dropped(long attempt) {
        if (attempt != generation) return;
        ++generation;
        connecting = false;
        WebSocket old = ws;
        ws = null;
        state.disconnected();
        long now = System.currentTimeMillis();
        if (now < restartUntil) {
            retryAt = now + restartWaitMs + ThreadLocalRandom.current().nextLong(restartWaitMs / 2 + 1);
            restartWaitMs = Math.max(restartFirstMs, Math.min(restartWaitMs * 2, RESTART_RETRY_MS));
            backoffMs = 1000;
        } else {
            retryAt = now + backoffMs;
            backoffMs = Math.min(backoffMs * 2, 30_000);
        }
        sends = CompletableFuture.completedFuture(null);
        endDeflater();
        if (old != null) old.abort();
    }

    private final class Listener implements WebSocket.Listener {
        private final long attempt;
        private final StringBuilder partial = new StringBuilder();
        Listener(long attempt) { this.attempt = attempt; }

        @Override
        public void onOpen(WebSocket socket) {
            synchronized (AssistSocket.this) {
                if (attempt != generation) { socket.abort(); return; }
                ws = socket;
                heardAt = System.currentTimeMillis();
                connecting = false;
                backoffMs = 1000;
                sends = CompletableFuture.completedFuture(null);
                endDeflater();
            }
            socket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            heardAt = System.currentTimeMillis();
            partial.append(data);
            if (last) {
                String whole = partial.toString();
                partial.setLength(0);
                try {
                    JsonObject message = GSON.fromJson(whole, JsonObject.class);
                    if (message != null) message.addProperty(ARRIVED, System.currentTimeMillis());
                    if (message != null) executor.execute(() -> {
                        synchronized (AssistSocket.this) {
                            if (attempt != generation || socket != ws) return;
                            onMessage.accept(message);
                        }
                    });
                } catch (RuntimeException ignored) { }
            }
            socket.request(1);
            return null;
        }

        @Override public void onError(WebSocket socket, Throwable error) { dropped(attempt); }
        @Override public CompletionStage<?> onClose(WebSocket socket, int code, String reason) {
            if (code == 1012) expectRestart();
            dropped(attempt);
            return null;
        }
    }
}
