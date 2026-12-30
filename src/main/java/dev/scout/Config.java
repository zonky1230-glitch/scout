package dev.scout;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

public class Config {
    public boolean enabled = true;
    public boolean esp = true;
    public boolean tracers = true;
    public boolean alerts = true;
    public boolean underDetector = true;
    public boolean traceFinder = true;
    public boolean heatmap = true;
    public boolean logger = false;
    public boolean overlay = true;
    public boolean stopOnSus = true;
    public boolean coords = true;
    public double freecamSpeed = 10;

    public String rtpCommand = "/rtp";
    public int rtpDelaySeconds = 30;
    public int settleSeconds = 8;
    public int yLimit = 0;
    public int susScore = 6;
    public int minSigns = 2;
    public int maxRtps = 100;
    public String friends = "";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("scout.json");
    }

    public static Config load() {
        try {
            if (Files.exists(file())) {
                Config c = GSON.fromJson(Files.readString(file()), Config.class);
                if (c != null) return c;
            }
        } catch (Exception e) {
            System.err.println("[Scout] could not read config: " + e);
        }
        return new Config();
    }

    public void save() {
        try {
            Files.writeString(file(), GSON.toJson(this));
        } catch (Exception e) {
            System.err.println("[Scout] could not save config: " + e);
        }
    }

    public boolean isFriend(String name) {
        for (String f : friends.split("[,\\s]+")) {
            if (f.equalsIgnoreCase(name)) return true;
        }
        return false;
    }
}
