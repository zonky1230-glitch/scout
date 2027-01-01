package dev.lumen;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class Config {
    public boolean xray = false;
    public boolean boxes = true;
    public boolean fill = true;
    public boolean tracers = false;
    public boolean exposedOnly = false;
    public boolean predict = false;
    public boolean limitHeight = false;
    public int minY = -64;
    public int maxY = 10;
    public Map<String, Boolean> deepOres = new HashMap<>();
    public String seed = "";
    public int range = 5;          // chunks
    public int maxBoxes = 300;
    public boolean freecamSmooth = true;
    public double freecamSpeed = 12;
    public boolean freelookThroughWalls = true;
    public double freelookDistance = 4;
    public Map<String, Boolean> ores = new HashMap<>();
    public Map<String, Integer> colors = new HashMap<>();

    public boolean shows(Ore ore) { return ores.getOrDefault(ore.name(), ore.defaultOn); }

    public boolean showsDeep(Ore ore) { return deepOres.getOrDefault(ore.name(), ore.defaultOn); }

    /** Whether this variant at this height passes the filters. */
    public boolean wants(Ore ore, boolean deep, int y) {
        if (limitHeight && (y < minY || y > maxY)) return false;
        return deep ? showsDeep(ore) : shows(ore);
    }

    public int color(Ore ore) { return colors.getOrDefault(ore.name(), ore.defaultColor); }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("lumen.json"); }

    public static Config load() {
        try {
            if (Files.exists(file())) {
                Config c = GSON.fromJson(Files.readString(file()), Config.class);
                if (c != null) {
                    if (c.ores == null) c.ores = new HashMap<>();
                    if (c.deepOres == null) c.deepOres = new HashMap<>();
                    if (c.colors == null) c.colors = new HashMap<>();
                    return c;
                }
            }
        } catch (Exception e) {
            System.err.println("[Lumen] could not read config: " + e);
        }
        return new Config();
    }

    public void save() {
        try {
            Files.writeString(file(), GSON.toJson(this));
        } catch (Exception e) {
            System.err.println("[Lumen] could not save config: " + e);
        }
    }
}
