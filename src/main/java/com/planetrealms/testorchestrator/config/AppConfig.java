package com.planetrealms.testorchestrator.config;

import org.jetbrains.annotations.NotNull;

public record AppConfig(
        @NotNull TopologyConfig topology,
        @NotNull RabbitMqConfig rabbitMq,
        @NotNull BalancingConfig balancing
) {

    public record TopologyConfig(
            @NotNull String proxyHost,
            int proxyPort
    ) {
    }

    public record RabbitMqConfig(
            @NotNull String username,
            @NotNull String password,
            @NotNull String host,
            int port,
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