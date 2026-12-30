package dev.scout;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Moves only the camera. The body stays where it is. */
public class Freecam {
    private boolean active, oldCulling;
    private long lastFrame;
    private float lastHealth;
    private Vec3d lastBody;
    public Vec3d pos = Vec3d.ZERO;
    public float yaw, pitch;

    public boolean active() { return active; }

    public void set(boolean on) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (on == active || (on && (client.player == null || !Scout.config.enabled))) return;
        active = on;
        if (on) {
            pos = client.player.getCameraPosVec(1f);
            yaw = client.player.getYaw();
            pitch = client.player.getPitch();
            lastHealth = client.player.getHealth();
            lastBody = body(client);
            lastFrame = System.nanoTime();
            oldCulling = client.chunkCullingEnabled;
        } else {
            client.chunkCullingEnabled = oldCulling;
        }
    }

    private static Vec3d body(MinecraftClient client) {
        return new Vec3d(client.player.getX(), client.player.getY(), client.player.getZ());
    }

    /** Turns off if you are hurt or teleported. */
    public void tick(MinecraftClient client) {
        if (!active) return;
        Vec3d now = body(client);
        float health = client.player.getHealth();
        if (!Scout.config.enabled || health < lastHealth || now.squaredDistanceTo(lastBody) > 100 * 100) {
            set(false);
            Scout.message("Freecam turned off", false);
            return;
        }
        lastHealth = health;
        lastBody = now;
    }

    public void look(double dx, double dy) {
        yaw += (float) dx * 0.15f;
        pitch = MathHelper.clamp(pitch + (float) dy * 0.15f, -90f, 90f);
    }

    /** Called every frame. */
    public void move() {
        MinecraftClient client = MinecraftClient.getInstance();
        long now = System.nanoTime();
        double seconds = Math.min(0.1, (now - lastFrame) / 1.0e9);
        lastFrame = now;
        boolean inBlock = client.world != null
                && client.world.getBlockState(BlockPos.ofFloored(pos)).isOpaqueFullCube();
        client.chunkCullingEnabled = oldCulling && !inBlock;
        if (client.currentScreen != null) return;

        double forward = 0, side = 0, up = 0;
        if (client.options.forwardKey.isPressed()) forward++;
        if (client.options.backKey.isPressed()) forward--;
        if (client.options.leftKey.isPressed()) side++;
        if (client.options.rightKey.isPressed()) side--;
        if (client.options.jumpKey.isPressed()) up++;
        if (client.options.sneakKey.isPressed()) up--;
        if (forward == 0 && side == 0 && up == 0) return;

        double rad = Math.toRadians(yaw);
        Vec3d dir = new Vec3d(
                -Math.sin(rad) * forward + Math.cos(rad) * side,
                up,
                Math.cos(rad) * forward + Math.sin(rad) * side).normalize();
        double speed = Scout.config.freecamSpeed * (client.options.sprintKey.isPressed() ? 2 : 1);
        pos = pos.add(dir.multiply(speed * seconds));
    }

    public void scroll(double amount) {
        if (amount == 0) return;
        double speed = Scout.config.freecamSpeed * (amount > 0 ? 1.25 : 0.8);
        Scout.config.freecamSpeed = MathHelper.clamp(speed, 1, 200);
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(net.minecraft.text.Text.literal(
                    "Freecam speed: " + Math.round(Scout.config.freecamSpeed) + " blocks/s"), true);
        }
    }
}
