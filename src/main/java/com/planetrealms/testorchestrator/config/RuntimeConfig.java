package com.planetrealms.testorchestrator.config;

import io.github.cdimascio.dotenv.Dotenv;
import org.jetbrains.annotations.NotNull;

public record RuntimeConfig(
        @NotNull String proxyHost,
        int proxyPort,
        @NotNull String rabbitMqHost,
        int rabbitMqPort,
        @NotNull String rabbitMqUsername,
        @NotNull String rabbitMqPassword,
        long botConnectDelayMillis,
        int botConnectMaxAttempts,
        long botRateLimitRetryDelayMillis
) {

    private static final Dotenv DOTENV = Dotenv.configure()
            .ignoreIfMissing()
            .ignoreIfMalformed()
            .load();

    public static @NotNull RuntimeConfig fromEnvironment() {
        return new RuntimeConfig(
                required("PROXY_HOST"),
                integer("PROXY_PORT"),
                required("RABBITMQ_HOST"),
                integer("RABBITMQ_PORT"),
                required("RABBITMQ_USER"),
                required("RABBITMQ_PASSWORD"),
                nonNegativeLong("BOT_CONNECT_DELAY_MS", 10000),
                positiveInteger("BOT_CONNECT_MAX_ATTEMPTS", 3),
                nonNegativeLong("BOT_RATE_LIMIT_RETRY_DELAY_MS", 60000)
        );
    }

    private static @NotNull String required(String name) {
        String value = System.getenv(name);

        if (value == null || value.isBlank()) {
            value = DOTENV.get(name);
        }

        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Missing configuration value: " + name
                            + System.lineSeparator()
                            + "Set it as an environment variable or in .env"
            );
        }

        return value;
    }

    private static int integer(String name) {
        String value = required(name);

        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalStateException(
                    "Configuration value " + name + " must be an integer, got: " + value,
                    e
            );
        }
    }

    private static int positiveInteger(String name, int defaultValue) {
        String value = System.getenv(name);

        if (value == null || value.isBlank()) {
            value = DOTENV.get(name);
        }

        if (value == null || value.isBlank()) {
            return defaultValue;
        }

        try {
            final int result = Integer.parseInt(value);
            if (result < 1)
                throw new NumberFormatException("Non-positive value");

            return result;
        } catch (NumberFormatException exception) {
            throw new IllegalStateException(
                    "Configuration value " + name + " must be a positive integer, got: " + value,
                    exception
            );
        }
    }

    private static long nonNegativeLong(String name, long defaultValue) {
        String value = System.getenv(name);

        if (value == null || value.isBlank()) {
            value = DOTENV.get(name);
        }

        if (value == null || value.isBlank()) {
            return defaultValue;
        }

        try {
            final long result = Long.parseLong(value);
            if (result < 0)
                throw new NumberFormatException("Negative value");

            return result;
        } catch (NumberFormatException exception) {
            throw new IllegalStateException(
                    "Configuration value " + name + " must be a non-negative integer, got: " + value,
                    exception
            );
        }
    }

}