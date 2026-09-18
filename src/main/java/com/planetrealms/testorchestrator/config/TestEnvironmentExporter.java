package com.planetrealms.testorchestrator.config;

import lombok.experimental.UtilityClass;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@UtilityClass
public final class TestEnvironmentExporter {

    public static void export(
            @NotNull AppConfig config,
            @NotNull Path output
    ) throws IOException {
        final AppConfig.RabbitMqConfig rabbitMq = config.rabbitMq();
        final AppConfig.ExchangesConfig exchanges = rabbitMq.exchanges();
        final AppConfig.SocialBalancingConfig social = config.balancing().social();

        final String contents = """
                PR_TEST_PROXY_HOST=%s
                PR_TEST_PROXY_PORT=%d

                PR_TEST_RABBITMQ_HOST=%s
                PR_TEST_RABBITMQ_PORT=%d
                PR_TEST_RABBITMQ_USERNAME=%s
                PR_TEST_RABBITMQ_PASSWORD=%s

                PR_TEST_BACKEND_EVENTS_EXCHANGE=%s
                PR_TEST_PROXY_EVENTS_EXCHANGE=%s

                PR_TEST_SOCIAL_SOFT_CAP=%d
                PR_TEST_SOCIAL_LOAD_WEIGHT=%s
                PR_TEST_SOCIAL_FRIEND_WEIGHT=%s
                PR_TEST_SOCIAL_PLANET_MEMBER_WEIGHT=%s
                """.formatted(
                config.topology().proxyHost(),
                config.topology().proxyPort(),

                rabbitMq.host(),
                rabbitMq.port(),
                rabbitMq.username(),
                rabbitMq.password(),

                exchanges.backendEventsExchange(),
                exchanges.proxyEventsExchange(),

                social.softCap(),
                social.loadWeight(),
                social.friendWeight(),
                social.planetMemberWeight()
        );

        final Path parent = output.getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        Files.writeString(output, contents);
    }
}