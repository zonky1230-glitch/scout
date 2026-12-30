package dev.scout;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import net.minecraft.text.Text;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class MenuScreen extends Screen {
    private int top;
    private boolean binding;
    private ButtonWidget keyButton;

    public MenuScreen() { super(Text.literal("Scout")); }

    @Override
    protected void init() {
        Config c = Scout.config;
        int left = width / 2 - 155, right = width / 2 + 5;
        top = Math.max(14, height / 2 - 120);

        toggle(left, top, "Scout (master)", () -> c.enabled, v -> c.enabled = v);
        toggle(right, top, "Auto RTP", () -> Scout.rtp.running(), v -> {
            if (v) Scout.rtp.start(); else Scout.rtp.stop("switched off");
        });
        toggle(left, top + 20, "Player ESP", () -> c.esp, v -> c.esp = v);
        toggle(right, top + 20, "Tracers", () -> c.tracers, v -> c.tracers = v);
        toggle(left, top + 40, "Alerts", () -> c.alerts, v -> c.alerts = v);
        toggle(right, top + 40, "Under-zero detector", () -> c.underDetector, v -> c.underDetector = v);
        toggle(left, top + 60, "Trace finder", () -> c.traceFinder, v -> c.traceFinder = v);
        toggle(right, top + 60, "Heatmap", () -> c.heatmap, v -> c.heatmap = v);
        toggle(left, top + 80, "Signal logger", () -> c.logger, v -> c.logger = v);
        toggle(right, top + 80, "On-screen list", () -> c.overlay, v -> c.overlay = v);
        toggle(left, top + 100, "Stop RTP when sus", () -> c.stopOnSus, v -> c.stopOnSus = v);
        addDrawableChild(ButtonWidget.builder(Text.literal("Scan now"), b -> {
            Scout.detector.startScan(client);
            close();
        }).dimensions(right, top + 100, 150, 20).build());

        toggle(left, top + 120, "Freecam", () -> Scout.freecam.active(), v -> Scout.freecam.set(v));
        binding = false;
        keyButton = ButtonWidget.builder(keyLabel(), b -> {
            binding = true;
            b.setMessage(Text.literal("Press a key (Esc cancels)"));
        }).dimensions(right, top + 120, 150, 20).build();
        addDrawableChild(keyButton);
        toggle(left, top + 140, "Coordinates", () -> c.coords, v -> c.coords = v);

        addDrawableChild(ButtonWidget.builder(strictness(c.minSigns), b -> {
            c.minSigns = c.minSigns % 3 + 1;
            b.setMessage(strictness(c.minSigns));
        }).dimensions(right, top + 160 - 20, 150, 20).build());

        field(left, top + 172, 150, "RTP command", c.rtpCommand, v -> c.rtpCommand = v);
        field(right, top + 172, 70, "Delay (s)", String.valueOf(c.rtpDelaySeconds),
                v -> c.rtpDelaySeconds = number(v, c.rtpDelaySeconds));
        field(right + 80, top + 172, 70, "Load wait (s)", String.valueOf(c.settleSeconds),
                v -> c.settleSeconds = number(v, c.settleSeconds));
        field(left, top + 202, 230, "Friends (comma separated)", c.friends, v -> c.friends = v);
        field(right + 80, top + 202, 70, "Max RTPs (0 = no limit)", String.valueOf(c.maxRtps),
                v -> c.maxRtps = number(v, c.maxRtps));

        addDrawableChild(ButtonWidget.builder(Text.literal("Done"), b -> close())
                .dimensions(right + 100, top - 14, 50, 13).build());
    }

    private static Text keyLabel() {
        return Text.literal("Freecam key: ").append(Scout.freecamKey.getBoundKeyLocalizedText());
    }

    private static Text strictness(int signs) {
        String name = signs <= 1 ? "Sensitive" : signs == 2 ? "Normal" : "Strict";
        return Text.literal("Flagging: " + name);
    }

    private static int number(String s, int fallback) {
        try { return Integer.parseInt(s.trim()); }
        catch (NumberFormatException e) { return fallback; }
    }

    private void toggle(int x, int y, String name, BooleanSupplier get, Consumer<Boolean> set) {
        addDrawableChild(ButtonWidget.builder(label(name, get.getAsBoolean()), b -> {
            set.accept(!get.getAsBoolean());
            b.setMessage(label(name, get.getAsBoolean()));
        }).dimensions(x, y, 150, 20).build());
    }

    private static Text label(String name, boolean on) {
        return Text.literal(name + ": " + (on ? "§aON" : "§cOFF"));
    }

    private void field(int x, int y, int w, String name, String value, Consumer<String> set) {
        TextFieldWidget f = new TextFieldWidget(textRenderer, x, y, w, 18, Text.literal(name));
        f.setMaxLength(256);
        f.setText(value);
        f.setChangedListener(set);
        addDrawableChild(f);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top - 11, 0xFFFFFFFF);
        int left = width / 2 - 155, right = width / 2 + 5, y = top + 162;
        context.drawTextWithShadow(textRenderer, "RTP command", left, y, 0xFFAAAAAA);
        context.drawTextWithShadow(textRenderer, "Delay (s)", right, y, 0xFFAAAAAA);
        context.drawTextWithShadow(textRenderer, "Load wait (s)", right + 80, y, 0xFFAAAAAA);
        context.drawTextWithShadow(textRenderer, "Friends (comma separated)", left, top + 192, 0xFFAAAAAA);
        context.drawTextWithShadow(textRenderer, "Max RTPs", right + 80, top + 192, 0xFFAAAAAA);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (binding) {
            binding = false;
            if (input.key() != GLFW.GLFW_KEY_ESCAPE) {
                Scout.freecamKey.setBoundKey(InputUtil.fromKeyCode(input));
                KeyBinding.updateKeysByCode();
                client.options.write();
            }
            keyButton.setMessage(keyLabel());
            return true;
        }
        if (Scout.menuKey.matchesKey(input)) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        Scout.config.save();
        super.close();
    }

    @Override
    public boolean shouldPause() { return false; }
}
