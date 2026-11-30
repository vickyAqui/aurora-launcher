package com.aurorastudios.vicky.scoreboard;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

import com.google.gson.Gson;
import net.minecraft.client.Minecraft;

/** Preferencias locais do painel de times (arquivo simples em config/). */
public final class AuroraScoreboardConfig {
    private static final Gson GSON = new Gson();
    private static final String FILE_NAME = "aurora_vicky_scoreboard.json";

    private static Config data = load();

    private AuroraScoreboardConfig() {
    }

    public static boolean isEnabled() {
        return data.enabled;
    }

    public static boolean isLeftSide() {
        return data.leftSide;
    }

    public static void setEnabled(boolean enabled) {
        data.enabled = enabled;
    }

    public static void setLeftSide(boolean leftSide) {
        data.leftSide = leftSide;
    }

    public static void resetDefaults() {
        data.enabled = true;
        data.leftSide = false;
    }

    public static void save() {
        try {
            File file = configFile();
            if (file == null) return;
            File parent = file.getParentFile();
            if (parent != null) parent.mkdirs();
            try (FileWriter writer = new FileWriter(file)) {
                GSON.toJson(data, writer);
            }
        } catch (IOException ignored) {
        }
    }

    private static Config load() {
        try {
            File file = configFile();
            if (file != null && file.isFile()) {
                Config loaded = GSON.fromJson(new FileReader(file), Config.class);
                if (loaded != null) return loaded;
            }
        } catch (Exception ignored) {
        }
        return new Config();
    }

    private static File configFile() {
        Minecraft mc = Minecraft.m_91087_();
        if (mc == null || mc.f_91069_ == null) return null;
        return new File(mc.f_91069_, "config" + File.separator + FILE_NAME);
    }

    private static final class Config {
        private boolean enabled = true;
        private boolean leftSide = false;
    }
}
