package dev.scout;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** send command -> wait for teleport -> let chunks load -> scan -> report -> cooldown. */
public class RtpMacro {
    private enum State { OFF, SEND, WAIT_TELEPORT, SETTLE, SCAN, COOLDOWN }

    private static final int MIN_DELAY_SECONDS = 5;

    private State state = State.OFF;
    private int timer, sinceSend, retries, sent, serverWait;
    private static final Pattern WAIT = Pattern.compile("(\\d+)\\s*(s|sec|secs|seconds?|m|mins?|minutes?)\\b");
    private float lastHealth;
    private Vec3d lastPos;

    public boolean running() { return state != State.OFF; }

    public String status() { return state.name().toLowerCase().replace('_', ' '); }

    public void start() {
        state = State.SEND;
        retries = sent = serverWait = 0;
        lastPos = null;
        lastHealth = 0;
    }

    public void stop(String why) {
        if (state == State.OFF) return;
        state = State.OFF;
        if (why != null) Scout.message("Auto RTP stopped: " + why, false);
    }

    /** Picks up "please wait 30 seconds" style replies to the command. */
    public void onServerMessage(String message) {
        if (state != State.WAIT_TELEPORT || sinceSend > 100 || message.startsWith("[Scout]")) return;
        String text = message.toLowerCase(Locale.ROOT);
        if (!text.contains("wait") && !text.contains("cooldown") && !text.contains("again in")) return;
        Matcher m = WAIT.matcher(text);
        if (!m.find() || m.group(1).length() > 4) return;
        int seconds = Integer.parseInt(m.group(1)) * (m.group(2).startsWith("m") ? 60 : 1);
        // A teleport warm-up also says "wait", so keep listening for the teleport first.
        serverWait = Math.min(seconds, 3600) + 1;
        timer = 20 * (serverWait + 5);
    }

    public void tick(MinecraftClient client) {
        if (state == State.OFF) return;
        if (!Scout.config.enabled) { stop("Scout is off"); return; }

        float health = client.player.getHealth();
        if (health < lastHealth) { stop("you took damage"); return; }
        lastHealth = health;

        Vec3d pos = new Vec3d(client.player.getX(), client.player.getY(), client.player.getZ());
        boolean jumped = lastPos != null && pos.squaredDistanceTo(lastPos) > 100 * 100;
        lastPos = pos;
        sinceSend++;

        switch (state) {
            case SEND -> {
                String command = Scout.config.rtpCommand.trim();
                while (command.startsWith("/")) command = command.substring(1);
                if (command.isEmpty()) { stop("the command is empty"); return; }
                client.player.networkHandler.sendChatCommand(command);
                sinceSend = 0;
                serverWait = 0;
                timer = 20 * 30;
                state = State.WAIT_TELEPORT;
            }
            case WAIT_TELEPORT -> {
                if (jumped) {
                    retries = 0;
                    sent++;
                    timer = 20 * Math.max(1, Scout.config.settleSeconds);
                    state = State.SETTLE;
                } else if (--timer <= 0) {
                    if (++retries >= 3) stop("no teleport after 3 tries, check the command");
                    else state = State.COOLDOWN;
                }
            }
            case SETTLE -> {
                if (--timer <= 0) {
                    Scout.detector.startScan(client);
                    state = State.SCAN;
                }
            }
            case SCAN -> {
                if (!Scout.detector.scanning()) report(client);
            }
            case COOLDOWN -> {
                int delay = Math.max(MIN_DELAY_SECONDS, Scout.config.rtpDelaySeconds);
                if (sinceSend >= 20 * Math.max(delay, serverWait)) {
                    if (Scout.config.maxRtps > 0 && sent >= Scout.config.maxRtps) stop("reached the RTP limit");
                    else state = State.SEND;
                }
            }
            default -> { }
        }
    }

    private void report(MinecraftClient client) {
        int px = client.player.getBlockX() >> 4, pz = client.player.getBlockZ() >> 4;
        int r = client.options.getViewDistance().getValue();
        Detector.Info best = null;
        for (Detector.Info i : Scout.detector.chunks.values()) {
            if (Math.abs(i.x - px) > r || Math.abs(i.z - pz) > r || !i.flagged()) continue;
            if (best == null || i.score() > best.score()) best = i;
        }
        if (best == null) {
            Scout.message("Nothing detected here.", false);
            state = State.COOLDOWN;
            return;
        }
        Scout.message("SUS: " + (best.x * 16 + 8) + " / " + (best.z * 16 + 8) + " "
                + String.join(", ", best.reasons), true);
        if (Scout.config.stopOnSus) stop("found something");
        else state = State.COOLDOWN;
    }
}
