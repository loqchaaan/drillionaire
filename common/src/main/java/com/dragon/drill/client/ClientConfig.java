package com.dragon.drill.client;

import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * config/drillionaire-client.properties:
 * effectIntensity = 0 (only jackpots and banners) .. 3 (everything, lots of numbers); default 2.
 */
public final class ClientConfig {
    public static int effectIntensity = 2;

    private ClientConfig() {}

    public static void load() {
        Path file = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("drillionaire-client.properties");
        Properties p = new Properties();
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file)) {
                p.load(r);
                effectIntensity = Math.max(0, Math.min(3, Integer.parseInt(p.getProperty("effectIntensity", "2").trim())));
            } catch (IOException | NumberFormatException ignored) {
            }
            return;
        }
        p.setProperty("effectIntensity", Integer.toString(effectIntensity));
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file)) {
                p.store(w, "Drillionaire client. effectIntensity: 0 = only jackpots and banners, 1 = fewer numbers,"
                        + " 2 = normal, 3 = everything (flashes, shaking numbers, many numbers)");
            }
        } catch (IOException ignored) {
        }
    }
}
