package dev.lumen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/** Freecam moves the camera away. Freelook orbits your head. Your body keeps its direction. */
public class CameraControl {
    private boolean freecam, freelook, oldCulling, cullingSaved;
    private Vec3d pos = Vec3d.ZERO, velocity = Vec3d.ZERO, lastBody;
    private float yaw, pitch, lastHealth;
    private long lastFrame;

    public boolean freecam() { return freecam; }
    public boolean freelook() { return freelook; }
    public boolean active() { return freecam || freelook; }
    public float yaw() { return yaw; }
    public float pitch() { return pitch; }
    public Vec3d pos() { return pos; }

    private void begin(MinecraftClient client) {
        yaw = client.player.getYaw();
        pitch = client.player.getPitch();
        pos = client.player.getCameraPosVec(1f);
        velocity = Vec3d.ZERO;
        lastFrame = System.nanoTime();
        lastHealth = client.player.getHealth();
        lastBody = body(client);
        if (!cullingSaved) {
            oldCulling = client.chunkCullingEnabled;
            cullingSaved = true;
        }
    }

    public void reset() {
        freecam = freelook = false;
        if (cullingSaved) {
            MinecraftClient.getInstance().chunkCullingEnabled = oldCulling;
            cullingSaved = false;
        }
    }

    public void toggleFreecam() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        if (freecam) {
            reset();
        } else {
            freelook = false;
            begin(client);
            freecam = true;
        }
        Lumen.actionBar("Freecam " + (freecam ? "on" : "off"));
    }

    private static Vec3d body(MinecraftClient client) {
        return new Vec3d(client.player.getX(), client.player.getY(), client.player.getZ());
    }

    public void tick(MinecraftClient client) {
        if (!freecam) {
            boolean held = Lumen.freelookKey.isPressed() && client.currentScreen == null;
            if (held && !freelook) {
                begin(client);
                freelook = true;
            } else if (!held && freelook) {
                reset();
            }
            return;
        }
        // Freecam switches itself off if you are hurt or teleported.
        Vec3d now = body(client);
        float health = client.player.getHealth();
        if (health < lastHealth || now.squaredDistanceTo(lastBody) > 100 * 100) {
            reset();
            Lumen.actionBar("Freecam off");
            return;
        }
        lastHealth = health;
        lastBody = now;
    }

    public void look(double dx, double dy) {
        yaw += (float) dx * 0.15f;
        pitch = MathHelper.clamp(pitch + (float) dy * 0.15f, -90f, 90f);
    }

    public void scroll(double amount) {
        if (amount == 0) return;
        Config c = Lumen.config;
        if (freecam) {
            c.freecamSpeed = MathHelper.clamp(c.freecamSpeed * (amount > 0 ? 1.2 : 1 / 1.2), 1, 200);
            Lumen.actionBar("Freecam speed " + Math.round(c.freecamSpeed));
        } else {
            c.freelookDistance = MathHelper.clamp(c.freelookDistance - Math.signum(amount) * 0.5, 1, 20);
        }
    }

    /** Called every frame so movement is smooth at any frame rate. */
    public void frame(float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return;
        long now = System.nanoTime();
        double seconds = Math.min(0.1, (now - lastFrame) / 1.0e9);
        lastFrame = now;

        if (freecam) {
            move(client, seconds);
        } else {
            Vec3d eye = client.player.getCameraPosVec(tickDelta);
            Vec3d target = eye.subtract(Vec3d.fromPolar(pitch, yaw).multiply(Lumen.config.freelookDistance));
            if (!Lumen.config.freelookThroughWalls) {
                HitResult hit = client.world.raycast(new RaycastContext(eye, target,
                        RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, client.player));
                if (hit.getType() != HitResult.Type.MISS) {
                    target = hit.getPos().add(eye.subtract(hit.getPos()).normalize().multiply(0.2));
                }
            }
            pos = target;
        }
        // Without this, chunks vanish when the camera is inside a block.
        client.chunkCullingEnabled = oldCulling
                && !client.world.getBlockState(BlockPos.ofFloored(pos)).isOpaqueFullCube();
    }

    private void move(MinecraftClient client, double seconds) {
        double forward = 0, side = 0, up = 0;
        if (client.currentScreen == null) {
            if (client.options.forwardKey.isPressed()) forward++;
            if (client.options.backKey.isPressed()) forward--;
            if (client.options.leftKey.isPressed()) side++;
            if (client.options.rightKey.isPressed()) side--;
            if (client.options.jumpKey.isPressed()) up++;
            if (client.options.sneakKey.isPressed()) up--;
        }
        double rad = Math.toRadians(yaw);
        Vec3d wanted = new Vec3d(
                -Math.sin(rad) * forward + Math.cos(rad) * side,
                up,
                Math.cos(rad) * forward + Math.sin(rad) * side).normalize()
                .multiply(Lumen.config.freecamSpeed * (client.options.sprintKey.isPressed() ? 2 : 1));
        double blend = Lumen.config.freecamSmooth ? 1 - Math.exp(-seconds * 10) : 1;
        velocity = velocity.add(wanted.subtract(velocity).multiply(blend));
        pos = pos.add(velocity.multiply(seconds));
    }
}
