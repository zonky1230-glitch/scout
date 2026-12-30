package dev.scout;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

public class WorldDraw {
    public static void draw() {
        MinecraftClient client = MinecraftClient.getInstance();
        Config c = Scout.config;
        if (!c.enabled || client.world == null || client.player == null) return;

        // Tracers start just in front of the camera so they appear at the crosshair.
        Vec3d from = Scout.freecam.active()
                ? Scout.freecam.pos.add(Vec3d.fromPolar(Scout.freecam.pitch, Scout.freecam.yaw))
                : client.player.getCameraPosVec(1f).add(client.player.getRotationVec(1f));

        for (PlayerEntity p : client.world.getPlayers()) {
            if (p == client.player || c.isFriend(p.getName().getString())) continue;
            if (c.esp) {
                GizmoDrawing.box(p.getBoundingBox(), DrawStyle.stroked(0xFFFF5555, 2f)).ignoreOcclusion();
            }
            if (c.tracers) {
                Vec3d to = new Vec3d(p.getX(), p.getY() + 1, p.getZ());
                GizmoDrawing.line(from, to, 0xFFFF5555, 1.5f).ignoreOcclusion();
            }
        }

        if (!c.heatmap) return;
        double y = Math.floor(client.player.getY()) - 1;
        for (Detector.Info i : Scout.detector.top(30)) {
            Box box = new Box(i.x * 16, y, i.z * 16, i.x * 16 + 16, y + 0.2, i.z * 16 + 16);
            int color = Overlay.color(i);
            GizmoDrawing.box(box, DrawStyle.filledAndStroked(color, 2f, (color & 0x00FFFFFF) | 0x50000000))
                    .ignoreOcclusion();
        }
    }
}
