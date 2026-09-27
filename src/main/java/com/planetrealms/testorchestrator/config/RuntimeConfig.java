package com.planetrealms.testorchestrator.config;

import org.jetbrains.annotations.NotNull;

public record RuntimeConfig(
        @NotNull String proxyHost,
        int proxyPort,
        @NotNull String rabbitMqHost,
        int rabbitMqPort,
        @NotNull String rabbitMqUsername,
        @NotNull String rabbitMqPassword
) {

    // FIXME ALLOW TO RUN THIS LOCALLY WITHOUT REQUIRING ENVIRONMENT VARIABLES
    public static @NotNull RuntimeConfig fromEnvironment() {
        return new RuntimeConfig(
                require("PROXY_HOST"),
                Integer.parseInt(require("PROXY_PORT")),
                require("RABBITMQ_HOST"),
                Integer.parseInt(require("RABBITMQ_PORT")),
                require("RABBITMQ_USER"),
                require("RABBITMQ_PASSWORD")
        );
    }

    private static @NotNull String require(@NotNull String name) {
        final String value = System.getenv(name);

        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Missing required environment variable: " + name
            );
        }

        return value;
    }
}