package gg.mylittleplanet.testorchestrator.config;

import gg.mylittleplanet.testorchestrator.util.JsonUtils;
import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@UtilityClass
public final class AppConfigLoader {
    
    public static @NotNull AppConfig load(@NotNull String path) throws IOException {
        final String json = Files.readString(Path.of(path));
        return JsonUtils.GSON.fromJson(json, AppConfig.class);
    }
}