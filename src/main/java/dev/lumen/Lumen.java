package dev.lumen;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class Lumen implements ClientModInitializer {
    public static Config config;
    public static final OreScanner scanner = new OreScanner();
    public static final CameraControl camera = new CameraControl();
    public static KeyBinding menuKey, xrayKey, freecamKey, freelookKey;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("lumen", "main"));
        menuKey = key("key.lumen.menu", GLFW.GLFW_KEY_RIGHT_SHIFT, category);
        xrayKey = key("key.lumen.xray", GLFW.GLFW_KEY_X, category);
        freecamKey = key("key.lumen.freecam", GLFW.GLFW_KEY_G, category);
        freelookKey = key("key.lumen.freelook", GLFW.GLFW_KEY_LEFT_ALT, category);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new MenuScreen());
            }
            if (client.world == null || client.player == null) {
                camera.reset();
                scanner.reset();
                return;
            }
            while (xrayKey.wasPressed()) {
                config.xray = !config.xray;
                config.save();
                actionBar("Ore ESP " + (config.xray ? "on" : "off"));
            }
            while (freecamKey.wasPressed()) camera.toggleFreecam();
            camera.tick(client);
            scanner.tick(client);
        });
    }

    private static KeyBinding key(String id, int code, KeyBinding.Category category) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(id, code, category));
    }

    public static void actionBar(String text) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) client.player.sendMessage(Text.literal(text), true);
    }
}
