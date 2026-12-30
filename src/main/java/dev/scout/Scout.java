package dev.scout;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.util.ActionResult;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class Scout implements ClientModInitializer {
    public static Config config;
    public static final Detector detector = new Detector();
    public static final RtpMacro rtp = new RtpMacro();
    public static final Freecam freecam = new Freecam();
    public static KeyBinding menuKey, freecamKey;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("scout", "main"));
        freecamKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.scout.freecam", GLFW.GLFW_KEY_G, category));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.scout.menu", GLFW.GLFW_KEY_RIGHT_SHIFT,
                category));

        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (world.isClient()) detector.ownAction(pos);
            return ActionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world.isClient()) {
                detector.ownAction(hit.getBlockPos());
                detector.ownAction(hit.getBlockPos().offset(hit.getSide()));
            }
            return ActionResult.PASS;
        });
        ClientReceiveMessageEvents.GAME.register((text, overlay) -> rtp.onServerMessage(text.getString()));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new MenuScreen());
            }
            if (client.world == null || client.player == null) {
                detector.reset();
                freecam.set(false);
                rtp.stop(null);
                return;
            }
            while (freecamKey.wasPressed()) freecam.set(!freecam.active());
            freecam.tick(client);
            detector.tick(client);
            rtp.tick(client);
        });

        HudElementRegistry.addLast(Identifier.of("scout", "overlay"), (context, tickCounter) -> Overlay.draw(context));
    }

    public static void message(String text, boolean ping) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        client.player.sendMessage(Text.literal("[Scout] " + text), false);
        if (ping) client.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 1f, 1f);
    }
}
