package dev.scout;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.world.World;

public class Overlay {
    public static void draw(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        Config c = Scout.config;
        if (!c.enabled || client.player == null) return;
        if (c.coords) coords(context, client);
        if (!c.overlay) return;

        int y = 4;
        String head = "Scout" + (Scout.rtp.running() ? " | RTP: " + Scout.rtp.status() : "")
                + (Scout.detector.scanning() ? " | scanning" : "");
        context.drawTextWithShadow(client.textRenderer, head, 4, y, 0xFF55FFFF);
        for (Detector.Info i : Scout.detector.top(5)) {
            y += 10;
            String line = (i.rating().equals("CONFIRMED") ? "CONFIRMED" : "LIKELY") + "  " + (i.x * 16 + 8) + " / " + (i.z * 16 + 8) + "  "
                    + i.reasons.stream().limit(3).reduce((a, b) -> a + ", " + b).orElse("");
            context.drawTextWithShadow(client.textRenderer, line, 4, y, color(i));
        }
    }

    private static void coords(DrawContext context, MinecraftClient client) {
        var p = client.player;
        boolean nether = client.world.getRegistryKey() == World.NETHER;
        boolean end = client.world.getRegistryKey() == World.END;
        String body = String.format("XYZ %d %d %d  %s", p.getBlockX(), p.getBlockY(), p.getBlockZ(),
                p.getHorizontalFacing().asString());
        if (!end) {
            double k = nether ? 8 : 0.125;
            body += String.format("  (%s %d %d)", nether ? "Overworld" : "Nether",
                    (int) Math.floor(p.getX() * k), (int) Math.floor(p.getZ() * k));
        }
        int y = context.getScaledWindowHeight() - 12;
        context.drawTextWithShadow(client.textRenderer, body, 4, y, 0xFFFFFFFF);
        if (Scout.freecam.active()) {
            var cam = Scout.freecam.pos;
            context.drawTextWithShadow(client.textRenderer, String.format("Camera %d %d %d",
                    (int) Math.floor(cam.x), (int) Math.floor(cam.y), (int) Math.floor(cam.z)), 4, y - 10, 0xFF55FFFF);
        }
    }

    /** White-pink for slightly sus, deep red for very sus. */
    static int color(Detector.Info i) {
        double t = i.rating().equals("CONFIRMED") ? 1
                : Math.max(0, Math.min(1, (i.score() - Scout.config.susScore) / (2.0 * Math.max(1, Scout.config.susScore))));
        int fade = (int) (220 * (1 - t));
        return 0xFF000000 | (255 << 16) | (fade << 8) | fade;
    }
}
