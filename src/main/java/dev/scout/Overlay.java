package dev.scout;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

public class Overlay {
    public static void draw(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        Config c = Scout.config;
        if (!c.enabled || !c.overlay || client.player == null) return;

        int y = 4;
        String head = "Scout" + (Scout.rtp.running() ? " | RTP: " + Scout.rtp.status() : "")
                + (Scout.detector.scanning() ? " | scanning" : "");
        context.drawTextWithShadow(client.textRenderer, head, 4, y, 0xFF55FFFF);
        for (Detector.Info i : Scout.detector.top(5)) {
            y += 10;
            String line = i.rating() + "  " + (i.x * 16 + 8) + " / " + (i.z * 16 + 8) + "  "
                    + i.reasons.stream().limit(3).reduce((a, b) -> a + ", " + b).orElse("");
            context.drawTextWithShadow(client.textRenderer, line, 4, y, color(i));
        }
    }

    static int color(Detector.Info i) {
        return switch (i.rating()) {
            case "CONFIRMED" -> 0xFFFF5555;
            case "LIKELY" -> 0xFFFFAA00;
            default -> 0xFFFFFF55;
        };
    }
}
