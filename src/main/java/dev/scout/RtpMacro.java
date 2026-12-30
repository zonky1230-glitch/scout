package dev.scout;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

/** send command -> wait for teleport -> let chunks load -> scan -> report -> cooldown. */
public class RtpMacro {
    private enum State { OFF, SEND, WAIT_TELEPORT, SETTLE, SCAN, COOLDOWN }

    private static final int MIN_DELAY_SECONDS = 5;

    private State state = State.OFF;
    private int timer, sinceSend;
    private float lastHealth;
    private Vec3d lastPos;

    public boolean running() { return state != State.OFF; }

    public String status() { return state.name().toLowerCase().replace('_', ' '); }

    public void start() {
        state = State.SEND;
        lastPos = null;
        lastHealth = 0;
    }

    public void stop(String why) {
        if (state == State.OFF) return;
        state = State.OFF;
        if (why != null) Scout.message("Auto RTP stopped: " + why, false);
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
                timer = 20 * 30;
                state = State.WAIT_TELEPORT;
            }
            case WAIT_TELEPORT -> {
                if (jumped) {
                    timer = 20 * Math.max(1, Scout.config.settleSeconds);
                    state = State.SETTLE;
                } else if (--timer <= 0) {
                    stop("no teleport within 30s, check the command");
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
                if (sinceSend >= 20 * delay) state = State.SEND;
            }
            default -> { }
        }
    }

    private void report(MinecraftClient client) {
        int px = client.player.getBlockX() >> 4, pz = client.player.getBlockZ() >> 4;
        int r = client.options.getViewDistance().getValue();
        Detector.Info best = null;
        for (Detector.Info i : Scout.detector.chunks.values()) {
            if (Math.abs(i.x - px) > r || Math.abs(i.z - pz) > r) continue;
            if (best == null || i.score() > best.score()) best = i;
        }
        boolean sus = best != null
                && (best.score() >= Scout.config.susScore || best.rating().equals("CONFIRMED"));
        if (!sus) {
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
