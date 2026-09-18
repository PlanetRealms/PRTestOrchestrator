package com.planetrealms.testorchestrator.config;

import com.planetrealms.testorchestrator.util.JsonUtils;
import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

@UtilityClass
public final class AppConfigLoader {

    public static @NotNull AppConfig load(@NotNull String path) throws IOException {
        final String json = Files.readString(Path.of(path));
        return JsonUtils.GSON.fromJson(json, AppConfig.class);
    }

    public static @NotNull AppConfig loadFromClasspath(@NotNull String resourceName) throws IOException {
        try (InputStream stream = AppConfigLoader.class.getClassLoader().getResourceAsStream(resourceName)) {
            if (stream == null) {
                throw new IOException("Resource not found on classpath: " + resourceName);
            }
            final String json = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            return JsonUtils.GSON.fromJson(json, AppConfig.class);
        }
    }
}