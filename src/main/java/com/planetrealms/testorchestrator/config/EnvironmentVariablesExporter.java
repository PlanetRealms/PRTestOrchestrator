package com.planetrealms.testorchestrator.config;

import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

@UtilityClass
public final class EnvironmentVariablesExporter {
    private static final Logger LOGGER = Logger.getLogger(EnvironmentVariablesExporter.class.getName());
    private static final String VARIABLES_DIRECTORY = "variables";
    private static final String OUTPUT_FILE_NAME = "test-environment";

    public static void export(@NotNull AppConfig config) throws IOException {
        final AppConfig.ExchangesConfig exchanges = config.rabbitMq().exchanges();
        final AppConfig.SocialBalancingConfig social = config.balancing().social();

        final Path infraDirectory = Path.of(config.paths().infraDirectory())
                .normalize();

        if (!infraDirectory.isAbsolute()) {
            throw new IllegalArgumentException(
                    "paths.infraDirectory must be an absolute path: " + infraDirectory
            );
        }

        if (!Files.isDirectory(infraDirectory)) {
            throw new IOException(
                    "Infra directory does not exist: " + infraDirectory
            );
        }

        final Path variablesDirectory = infraDirectory.resolve(VARIABLES_DIRECTORY);
        Files.createDirectories(variablesDirectory);

        final Path output = variablesDirectory.resolve(OUTPUT_FILE_NAME);

        final String contents = """
                test_mode=true
                
                test_proxy_events_exchange=%s
                test_backend_events_exchange=%s
                
                test_soft_cap=%d
                test_load_weight=%s
                test_friend_weight=%s
                test_planet_member_weight=%s
                """.formatted(
                exchanges.proxyEventsExchange(),
                exchanges.backendEventsExchange(),
                social.softCap(),
                social.loadWeight(),
                social.friendWeight(),
                social.planetMemberWeight()
        );

        LOGGER.info("Exporting test environment variables to: " + output);

        Files.writeString(output, contents);
    }
}