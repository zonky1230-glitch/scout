package dev.lumen;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** Custom drawn menu with animated switches. */
public class MenuScreen extends Screen {
    private static final int W = 320, H = 246, ROW = 18;
    private static final int ACCENT = 0x7C8CFF;
    private static final String[] TABS = {"Ores", "ESP", "Camera", "Keys", "Seed"};
    private static int tab;

    private record Hit(int x, int y, int w, int h, Consumer<Double> click, boolean draggable) { }

    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Float> anim = new HashMap<>();
    private Hit dragging;
    private Ore editing;
    private KeyBinding binding;
    private float open;
    private long last = System.nanoTime();
    private float step;
    private int left, top;

    private TextFieldWidget seedField;

    public MenuScreen() { super(Text.literal("Lumen")); }

    @Override
    protected void init() {
        seedField = new TextFieldWidget(textRenderer, (width - W) / 2 + 12, (height - H) / 2 + 78, W - 24, 18,
                Text.literal("World seed"));
        seedField.setMaxLength(64);
        seedField.setText(Lumen.config.seed);
        seedField.setChangedListener(v -> Lumen.config.seed = v);
        seedField.visible = tab == 4;
        addDrawableChild(seedField);
    }

    private static int alpha(int rgb, float a) {
        return (Math.max(4, (int) (a * 255)) << 24) | (rgb & 0xFFFFFF);
    }

    private float ease(String key, boolean on) {
        float target = on ? 1 : 0;
        float v = anim.getOrDefault(key, target);
        v += (target - v) * step;
        anim.put(key, v);
        return v;
    }

    /** Rectangle with softened corners. */
    private void round(DrawContext g, int x, int y, int w, int h, int color) {
        g.fill(x + 2, y, x + w - 2, y + 1, color);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, color);
        g.fill(x, y + 2, x + w, y + h - 2, color);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, color);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
    }

    private void text(DrawContext g, String s, int x, int y, int rgb) {
        g.drawTextWithShadow(textRenderer, s, x, y, alpha(rgb, open));
    }

    @Override
    public void render(DrawContext g, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float seconds = Math.min(0.1f, (now - last) / 1.0e9f);
        last = now;
        step = 1 - (float) Math.exp(-seconds * 16);
        open += (1 - open) * step;

        hits.clear();
        Config c = Lumen.config;
        left = (width - W) / 2;
        top = (height - H) / 2 + (int) ((1 - open) * 14);

        round(g, left, top, W, H, alpha(0x12141C, 0.94f * open));
        text(g, "LUMEN", left + 12, top + 9, ACCENT);
        int tx = left + 58;
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            float a = ease("tab" + i, tab == i);
            round(g, tx, top + 5, 48, 16, alpha(ACCENT, (0.08f + 0.35f * a) * open));
            text(g, TABS[i], tx + 24 - textRenderer.getWidth(TABS[i]) / 2, top + 9, a > 0.5f ? 0xFFFFFF : 0x9AA0B4);
            hits.add(new Hit(tx, top + 5, 48, 16, v -> { tab = index; editing = null; binding = null; }, false));
            tx += 51;
        }

        int x = left + 12, y = top + 30;
        switch (tab) {
            case 0 -> ores(g, x, y);
            case 1 -> {
                toggle(g, x, y, "Ore ESP (X-ray)", () -> c.xray, v -> c.xray = v);
                toggle(g, x, y += ROW, "Outline boxes", () -> c.boxes, v -> c.boxes = v);
                toggle(g, x, y += ROW, "Filled boxes", () -> c.fill, v -> c.fill = v);
                toggle(g, x, y += ROW, "Tracers", () -> c.tracers, v -> c.tracers = v);
                toggle(g, x, y += ROW, "Only ores touching open space", () -> c.exposedOnly, v -> c.exposedOnly = v);
                slider(g, x, y += ROW + 6, "Range (chunks)", 1, 12, () -> c.range, v -> c.range = (int) Math.round(v));
                slider(g, x, y += ROW + 6, "Max boxes", 50, 1000, () -> c.maxBoxes,
                        v -> c.maxBoxes = (int) Math.round(v / 50) * 50);
                toggle(g, x, y += ROW + 2, "Limit ore height", () -> c.limitHeight, v -> c.limitHeight = v);
                heightRow(g, x, y += ROW, "Highest Y", () -> c.maxY, v -> c.maxY = Math.max(v, c.minY));
                heightRow(g, x, y += ROW, "Lowest Y", () -> c.minY, v -> c.minY = Math.min(v, c.maxY));
            }
            case 2 -> {
                toggle(g, x, y, "Freecam", () -> Lumen.camera.freecam(), v -> Lumen.camera.toggleFreecam());
                toggle(g, x, y += ROW, "Smooth freecam movement", () -> c.freecamSmooth, v -> c.freecamSmooth = v);
                slider(g, x, y += ROW + 6, "Freecam speed", 1, 100, () -> c.freecamSpeed, v -> c.freecamSpeed = v);
                toggle(g, x, y += ROW + 12, "Freelook sees through walls", () -> c.freelookThroughWalls,
                        v -> c.freelookThroughWalls = v);
                slider(g, x, y += ROW + 6, "Freelook distance", 1, 20, () -> c.freelookDistance,
                        v -> c.freelookDistance = v);
            }
            case 3 -> {
                keyRow(g, x, y, "Open menu", Lumen.menuKey);
                keyRow(g, x, y += ROW + 4, "Toggle ore ESP", Lumen.xrayKey);
                keyRow(g, x, y += ROW + 4, "Toggle freecam", Lumen.freecamKey);
                keyRow(g, x, y += ROW + 4, "Freelook (hold)", Lumen.freelookKey);
                text(g, "Click a key, then press the new one. Esc cancels.", x, y + ROW + 10, 0x6E7488);
            }
            default -> {
                toggle(g, x, y, "Predict diamonds and ancient debris", () -> c.predict, v -> c.predict = v);
                text(g, "World seed", x, y + 26, 0xC8CCDA);
                Predictor p = Lumen.scanner.predictor();
                String status = !c.xray ? "Turn on Ore ESP (X) to see predictions."
                        : !c.predict ? "Prediction is off."
                        : Predictor.seed().isEmpty() ? "Paste your seed above."
                        : p.failed() ? "Could not load game data. Check latest.log."
                        : p.ready() ? "Showing " + Lumen.scanner.predicted().size() + " predicted ores."
                        : "Loading game data...";
                text(g, status, x, y + 60, 0x9AA0B4);
                text(g, "Small thin boxes are predictions, not confirmed.", x, y + 78, 0x6E7488);
                text(g, "Server-specific ore seeds make them wrong.", x, y + 89, 0x6E7488);
            }
        }
        seedField.visible = tab == 4;
        seedField.setPosition(left + 12, top + 70);
        super.render(g, mouseX, mouseY, delta);
    }

    private void ores(DrawContext g, int x, int y) {
        Config c = Lumen.config;
        toggle(g, x, y, "Ore ESP (X-ray)", () -> c.xray, v -> c.xray = v);
        y += ROW + 2;
        text(g, "Stone", x, y - 2, 0x6E7488);
        text(g, "Deep", x + 30, y - 2, 0x6E7488);
        y += 7;
        for (Ore ore : Ore.values()) {
            float a = ease("ore" + ore.name(), c.shows(ore));
            switchAt(g, x, y + 2, a);
            hits.add(new Hit(x, y, 26, 16, v -> c.ores.put(ore.name(), !c.shows(ore)), false));
            boolean deepOn = ore.hasDeepslate() && c.showsDeep(ore);
            if (ore.hasDeepslate()) {
                switchAt(g, x + 30, y + 2, ease("deep" + ore.name(), c.showsDeep(ore)));
                hits.add(new Hit(x + 30, y, 26, 16, v -> c.deepOres.put(ore.name(), !c.showsDeep(ore)), false));
            }
            text(g, ore.label, x + 60, y + 4, c.shows(ore) || deepOn ? 0xFFFFFF : 0x8A90A4);
            round(g, x + 146, y + 2, 12, 12, alpha(c.color(ore), open));
            if (editing == ore) g.fill(x + 146, y + 15, x + 158, y + 16, alpha(0xFFFFFF, open));
            hits.add(new Hit(x + 144, y, 16, 16, v -> editing = editing == ore ? null : ore, false));
            y += 16;
        }
        int px = left + 180, py = top + 56;
        if (editing == null) {
            text(g, "Click a colour", px, py, 0x6E7488);
            text(g, "square to edit it.", px, py + 11, 0x6E7488);
            return;
        }
        Ore ore = editing;
        text(g, ore.label, px, py, 0xFFFFFF);
        round(g, px, py + 12, 120, 22, alpha(c.color(ore), open));
        String[] names = {"R", "G", "B"};
        int[] shifts = {16, 8, 0};
        int[] tints = {0xFF5C6C, 0x4BE38A, 0x5C9DFF};
        for (int i = 0; i < 3; i++) {
            int shift = shifts[i], sy = py + 46 + i * 22;
            int value = (c.color(ore) >> shift) & 255;
            text(g, names[i] + " " + value, px, sy, 0xC8CCDA);
            bar(g, px, sy + 11, 120, value / 255f, tints[i]);
            hits.add(new Hit(px, sy + 6, 120, 12, f -> c.colors.put(ore.name(),
                    (c.color(ore) & ~(255 << shift)) | ((int) Math.round(f * 255) << shift)), true));
        }
    }

    private void switchAt(DrawContext g, int x, int y, float a) {
        int off = 0x343848;
        int mixed = (int) (((off >> 16 & 255) * (1 - a)) + ((ACCENT >> 16 & 255) * a)) << 16
                | (int) (((off >> 8 & 255) * (1 - a)) + ((ACCENT >> 8 & 255) * a)) << 8
                | (int) (((off & 255) * (1 - a)) + ((ACCENT & 255) * a));
        round(g, x, y, 24, 12, alpha(mixed, open));
        round(g, x + 2 + Math.round(12 * a), y + 2, 8, 8, alpha(0xFFFFFF, open));
    }

    private void toggle(DrawContext g, int x, int y, String name, BooleanSupplier get, Consumer<Boolean> set) {
        float a = ease(name, get.getAsBoolean());
        switchAt(g, x, y + 2, a);
        text(g, name, x + 30, y + 4, a > 0.5f ? 0xFFFFFF : 0x8A90A4);
        hits.add(new Hit(x, y, 230, 16, v -> set.accept(!get.getAsBoolean()), false));
    }

    /** A number with -10, -1, +1 and +10 buttons, so exact heights are easy to set. */
    private void heightRow(DrawContext g, int x, int y, String name, IntSupplier get, IntConsumer set) {
        text(g, name + ": " + get.getAsInt(), x, y + 4, 0xC8CCDA);
        int[] steps = {-10, -1, 1, 10};
        for (int i = 0; i < steps.length; i++) {
            int amount = steps[i], bx = x + 140 + i * 38;
            String label = (amount > 0 ? "+" : "") + amount;
            round(g, bx, y + 1, 34, 14, alpha(ACCENT, 0.2f * open));
            text(g, label, bx + 17 - textRenderer.getWidth(label) / 2, y + 4, 0xFFFFFF);
            hits.add(new Hit(bx, y + 1, 34, 14,
                    v -> set.accept(Math.max(-64, Math.min(319, get.getAsInt() + amount))), false));
        }
    }

    private void bar(DrawContext g, int x, int y, int w, float fraction, int rgb) {
        round(g, x, y - 1, w, 5, alpha(0x343848, open));
        int filled = Math.round(w * Math.max(0, Math.min(1, fraction)));
        g.fill(x + 1, y, x + Math.max(1, filled), y + 3, alpha(rgb, open));
        round(g, x + Math.max(0, filled - 3), y - 3, 6, 9, alpha(0xFFFFFF, open));
    }

    private void slider(DrawContext g, int x, int y, String name, double min, double max,
                        DoubleSupplier get, DoubleConsumer set) {
        text(g, name + ": " + Math.round(get.getAsDouble()), x, y + 2, 0xC8CCDA);
        bar(g, x + 140, y + 5, 150, (float) ((get.getAsDouble() - min) / (max - min)), ACCENT);
        hits.add(new Hit(x + 140, y, 150, 14, f -> set.accept(min + f * (max - min)), true));
    }

    private void keyRow(DrawContext g, int x, int y, String name, KeyBinding key) {
        text(g, name, x, y + 5, 0xC8CCDA);
        round(g, x + 140, y, 150, 17, alpha(ACCENT, (binding == key ? 0.45f : 0.15f) * open));
        String label = binding == key ? "Press a key..." : key.getBoundKeyLocalizedText().getString();
        text(g, label, x + 215 - textRenderer.getWidth(label) / 2, y + 5, 0xFFFFFF);
        hits.add(new Hit(x + 140, y, 150, 17, v -> binding = key, false));
    }

    private static double fraction(Hit hit, double mouseX) {
        return Math.max(0, Math.min(1, (mouseX - hit.x()) / hit.w()));
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() != 0) return super.mouseClicked(click, doubled);
        for (Hit hit : List.copyOf(hits)) {
            if (click.x() >= hit.x() && click.x() < hit.x() + hit.w()
                    && click.y() >= hit.y() && click.y() < hit.y() + hit.h()) {
                if (hit.draggable()) dragging = hit;
                hit.click().accept(fraction(hit, click.x()));
                setFocused(null);
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (dragging == null) return super.mouseDragged(click, offsetX, offsetY);
        dragging.click().accept(fraction(dragging, click.x()));
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = null;
        super.mouseReleased(click);
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (binding != null) {
            if (input.key() != GLFW.GLFW_KEY_ESCAPE) {
                binding.setBoundKey(InputUtil.fromKeyCode(input));
                KeyBinding.updateKeysByCode();
                client.options.write();
            }
            binding = null;
            return true;
        }
        if (Lumen.menuKey.matchesKey(input)) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        Lumen.config.save();
        super.close();
    }

    @Override
    public boolean shouldPause() { return false; }
}
