package dev.miron.cosmicfx;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("cosmicfx");
    public static final Path SOUNDS = DIR.resolve("sounds");

    public static Config get = new Config();

    public boolean rings = true;
    public boolean stars = true;
    public boolean sparks = true;
    public int style = 0; // 0 — кристаллы, 1 — созвездия
    public boolean onSelf = true;
    public boolean onMobs = true;
    public int ringColor = 0;
    public int starColor = 1;
    public int sparkColor = 0;
    public int ringCount = 3;
    public int sparkCount = 24;
    public boolean menuSound = true;
    public boolean hitSound = true;
    public int volume = 70;
    public String menuFile = ""; // пусто = встроенный щелчок
    public String hitFile = "";

    public static void load() {
        try {
            Files.createDirectories(SOUNDS);
            Path file = DIR.resolve("config.json");
            if (Files.exists(file)) {
                Config read = GSON.fromJson(Files.readString(file), Config.class);
                if (read != null) get = read;
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("[CosmicFX] Не удалось прочитать настройки: " + e);
        }
    }

    public static void save() {
        try {
            Files.createDirectories(DIR);
            Files.writeString(DIR.resolve("config.json"), GSON.toJson(get));
        } catch (IOException e) {
            System.err.println("[CosmicFX] Не удалось сохранить настройки: " + e);
        }
    }
}
