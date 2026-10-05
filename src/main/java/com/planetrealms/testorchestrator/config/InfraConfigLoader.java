package com.planetrealms.testorchestrator.config;

import com.planetrealms.testorchestrator.util.JsonUtils;
import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@UtilityClass
public final class InfraConfigLoader {

    public static @NotNull InfraConfig loadFromFile(@NotNull Path path) throws IOException {
        if (!Files.exists(path)) {
            throw new IOException("Infra config file not found: " + path);
        }
        final String json = Files.readString(path);
        final InfraConfig config = JsonUtils.GSON.fromJson(json, InfraConfig.class);
        return config != null ? config : new InfraConfig(null);
    }

    public static @NotNull InfraConfig loadFromFile(@NotNull String filePath) throws IOException {
        return loadFromFile(Path.of(filePath));
    }
}
