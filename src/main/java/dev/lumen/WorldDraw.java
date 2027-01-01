package dev.lumen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

public class WorldDraw {
    private static final int MAX_TRACERS = 60;

    public static void draw() {
        MinecraftClient client = MinecraftClient.getInstance();
        Config c = Lumen.config;
        if (!c.xray || client.player == null) return;

        CameraControl cam = Lumen.camera;
        Vec3d from = cam.active()
                ? cam.pos().add(Vec3d.fromPolar(cam.pitch(), cam.yaw()))
                : client.player.getCameraPosVec(1f).add(client.player.getRotationVec(1f));

        int tracers = 0;
        for (OreScanner.Found f : Lumen.scanner.visible()) {
            int rgb = c.color(f.ore()) & 0xFFFFFF;
            if (c.boxes) {
                DrawStyle style = c.fill
                        ? DrawStyle.filledAndStroked(0xFF000000 | rgb, 2f, 0x38000000 | rgb)
                        : DrawStyle.stroked(0xFF000000 | rgb, 2f);
                GizmoDrawing.box(new Box(f.pos()), style).ignoreOcclusion();
            }
            if (c.tracers && tracers++ < MAX_TRACERS) {
                GizmoDrawing.line(from, Vec3d.ofCenter(f.pos()), 0xC0000000 | rgb, 1.2f).ignoreOcclusion();
            }
        }

        // Predictions are smaller, thin, unfilled boxes.
        for (OreScanner.Found f : Lumen.scanner.predicted()) {
            int argb = 0xFF000000 | (c.color(f.ore()) & 0xFFFFFF);
            GizmoDrawing.box(new Box(f.pos()).contract(0.22), DrawStyle.stroked(argb, 1.2f)).ignoreOcclusion();
            if (c.tracers && tracers++ < MAX_TRACERS) {
                GizmoDrawing.line(from, Vec3d.ofCenter(f.pos()), 0x70000000 | (argb & 0xFFFFFF), 0.8f)
                        .ignoreOcclusion();
            }
        }
    }
}
