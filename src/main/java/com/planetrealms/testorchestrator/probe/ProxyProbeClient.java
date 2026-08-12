package com.planetrealms.testorchestrator.probe;


import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.PlayerQueueStatus;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testevents.proxy.impl.GetPlayerQueueStatusEvent;
import com.planetrealms.testevents.proxy.impl.GetPlayerServerEvent;
import com.planetrealms.testevents.proxy.impl.GetRegisteredServersEvent;
import com.planetrealms.testevents.proxy.impl.SendPlayerToServerEvent;
import com.planetrealms.testorchestrator.config.AppConfig;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

public final class ProxyProbeClient
        extends AbstractProbeClient {

    private static final Logger logger =
            LoggerFactory.getLogger(ProxyProbeClient.class);

    private static final long DEFAULT_POLL_INTERVAL_MILLIS = 500L;

    public ProxyProbeClient(
            @NotNull AppConfig appConfig,
            @NotNull ProbeInfrastructure infrastructure
    ) {
        super(appConfig, infrastructure);
    }

    public @NotNull CompletableFuture<@Nullable ProxyServer> sendPlayerToServer(
            @NotNull String username,
            @NotNull ProtocolServerType serverType
    ) {
        try {
            return infrastructure.proxyEventBus()
                    .postToServerAndWaitForResponse(
                            new SendPlayerToServerEvent(
                                    orchestratorId(),
                                    username,
                                    serverType
                            ),
                            targetProxyId()
                    )
                    .exceptionally(throwable -> {
                        logger.error(
                                "Failed to send player '{}' to server of type '{}'",
                                username,
                                serverType,
                                throwable
                        );
                        return null;
                    });
        } catch (Exception exception) {
            return CompletableFuture.failedFuture(
                    new RuntimeException(
                            "Failed to send player '"
                                    + username
                                    + "' to server of type '"
                                    + serverType
                                    + "'",
                            exception
                    )
            );
        }
    }

    public @NotNull CompletableFuture<ProxyServer> findPlayerServer(
            @NotNull String username
    ) {
        try {
            return infrastructure.proxyEventBus()
                    .postToServerAndWaitForResponse(
                            new GetPlayerServerEvent(
                                    orchestratorId(),
                                    username
                            ),
                            targetProxyId()
                    )
                    .exceptionally(throwable -> {
                        logger.error(
                                "Failed to find player server for '{}'",
                                username,
                                throwable
                        );
                        return null;
                    });
        } catch (Exception exception) {
            return CompletableFuture.failedFuture(
                    new RuntimeException(
                            "Failed to find player server for '"
                                    + username
                                    + "'",
                            exception
                    )
            );
        }
    }

    public @NotNull CompletableFuture<PlayerQueueStatus> getPlayerQueueStatus(
            @NotNull String username
    ) {
        try {
            return infrastructure.proxyEventBus()
                    .postToServerAndWaitForResponse(
                            new GetPlayerQueueStatusEvent(
                                    orchestratorId(),
                                    username
                            ),
                            targetProxyId()
                    )
                    .exceptionally(throwable -> {
                        logger.error(
                                "Failed to get queue status for '{}'",
                                username,
                                throwable
                        );
                        return null;
                    });
        } catch (Exception exception) {
            return CompletableFuture.failedFuture(
                    new RuntimeException(
                            "Failed to get queue status for '"
                                    + username
                                    + "'",
                            exception
                    )
            );
        }
    }

    public @NotNull CompletableFuture<Set<String>> getRegisteredServers() {
        try {
            return infrastructure.proxyEventBus()
                    .postToServerAndWaitForResponse(
                            new GetRegisteredServersEvent(
                                    orchestratorId()
                            ),
                            targetProxyId()
                    )
                    .exceptionally(throwable -> {
                        logger.error(
                                "Failed to get registered proxy servers",
                                throwable
                        );
                        return null;
                    });
        } catch (Exception exception) {
            return CompletableFuture.failedFuture(
                    new RuntimeException(
                            "Failed to get registered proxy servers",
                            exception
                    )
            );
        }
    }

    public @NotNull CompletableFuture<Boolean> awaitPlayerServer(
            @NotNull String username,
            @NotNull Predicate<ProxyServer> condition,
            @NotNull Duration timeout
    ) {
        long deadline =
                System.nanoTime()
                        + timeout.toNanos();

        return pollPlayerServer(
                username,
                condition,
                deadline
        );
    }

    private @NotNull CompletableFuture<Boolean> pollPlayerServer(
            @NotNull String username,
            @NotNull Predicate<ProxyServer> condition,
            long deadline
    ) {
        return findPlayerServer(username)
                .thenCompose(server -> {
                    if (server != null && condition.test(server)) {
                        return CompletableFuture.completedFuture(true);
                    }

                    if (System.nanoTime() >= deadline) {
                        return CompletableFuture.completedFuture(false);
                    }

                    return CompletableFuture
                            .runAsync(
                                    () -> {
                                    },
                                    CompletableFuture.delayedExecutor(
                                            DEFAULT_POLL_INTERVAL_MILLIS,
                                            TimeUnit.MILLISECONDS
                                    )
                            )
                            .thenCompose(ignored ->
                                    pollPlayerServer(
                                            username,
                                            condition,
                                            deadline
                                    )
                            );
                });
    }

    public @NotNull CompletableFuture<Boolean> awaitPlayerLeavesLimbo(
            @NotNull String username,
            @NotNull Duration timeout
    ) {
        return awaitPlayerServer(
                username,
                server -> !server.protocolData().serverId().equalsIgnoreCase("limbo"),
                timeout
        );
    }

    public @NotNull CompletableFuture<Boolean> awaitPlayerEntersLimbo(
            @NotNull String username,
            @NotNull Duration timeout
    ) {
        return awaitPlayerServer(
                username,
                server -> server.protocolData().serverId().equalsIgnoreCase("limbo"),
                timeout
        );
    }

    private @NotNull String orchestratorId() {
        return appConfig.rabbitMq()
                .orchestrator()
                .instanceId();
    }

    private @NotNull String targetProxyId() {
        return appConfig.rabbitMq()
                .orchestrator()
                .targetProxyServerId();
    }
}