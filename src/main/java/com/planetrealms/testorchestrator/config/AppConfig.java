package com.planetrealms.testorchestrator.config;

import org.jetbrains.annotations.NotNull;

public record AppConfig(
        @NotNull PathsConfig paths,
        @NotNull RabbitMqConfig rabbitMq,
        @NotNull BalancingConfig balancing
) {

    public record PathsConfig(
            @NotNull String infraDirectory,
            @NotNull String infraConfigFile
    ) {
    }

    public record RabbitMqConfig(
            @NotNull ExchangesConfig exchanges,
            @NotNull OrchestratorConfig orchestrator
    ) {
    }

    public record ExchangesConfig(
            @NotNull String backendEventsExchange,
            @NotNull String proxyEventsExchange
    ) {
    }

    public record OrchestratorConfig(
            @NotNull String instanceId,
            long queueTtlMillis,
            @NotNull String backendQueueSuffix,
            @NotNull String proxyQueueSuffix,
            @NotNull String targetProxyServerId
    ) {
    }

    public record BalancingConfig(
            @NotNull SocialBalancingConfig social
    ) {
    }

    public record SocialBalancingConfig(
            int softCap,
            double loadWeight,
            double friendWeight,
            double planetMemberWeight
    ) {
    }
}