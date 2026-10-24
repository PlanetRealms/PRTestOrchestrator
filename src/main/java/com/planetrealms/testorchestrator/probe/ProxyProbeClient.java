package com.planetrealms.testorchestrator.probe;


import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testevents.proxy.ServerSnapshot;
import com.planetrealms.testevents.proxy.PlayerQueueSnapshot;
import com.planetrealms.testevents.proxy.impl.GetServerSnapshotsEvent;
import com.planetrealms.testevents.proxy.impl.GetPlayerQueueStateEvent;
import com.planetrealms.testevents.proxy.impl.GetRegisteredServersEvent;
import java.util.List;
import java.util.Set;
import com.planetrealms.testevents.proxy.impl.GetPlayerServerEvent;
import com.planetrealms.testevents.proxy.impl.SendPlayerToServerEvent;
import com.planetrealms.testorchestrator.config.AppConfig;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

public final class ProxyProbeClient extends AbstractProbeClient {

    private static final Logger logger = LoggerFactory.getLogger(ProxyProbeClient.class);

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
            return infrastructure.getProxyEventBus()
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
            return infrastructure.getProxyEventBus()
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

    public @NotNull CompletableFuture<Boolean> awaitPlayerServer(
            @NotNull String username,
            @NotNull Predicate<ProxyServer> condition,
            @NotNull Duration timeout
    ) {
        final long deadline = System.nanoTime() + timeout.toNanos();

        return this.pollPlayerServer(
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
        return this.findPlayerServer(username)
                .thenCompose(server -> {
                    if (server != null && condition.test(server)) 
                        return CompletableFuture.completedFuture(true);

                    if (System.nanoTime() >= deadline) 
                        return CompletableFuture.completedFuture(false);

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

    public @NotNull CompletableFuture<List<ServerSnapshot>> getServerSnapshots(@Nullable ProtocolServerType filter) {
        return infrastructure.getProxyEventBus().postToServerAndWaitForResponse(
                new GetServerSnapshotsEvent(orchestratorId(), filter), targetProxyId())
                .orTimeout(10, TimeUnit.SECONDS);
    }

    public @NotNull CompletableFuture<Set<String>> getRegisteredServerIds(@Nullable List<ProtocolServerType> types) {
        return infrastructure.getProxyEventBus().postToServerAndWaitForResponse(
                new GetRegisteredServersEvent(orchestratorId(), types), targetProxyId())
                .orTimeout(10, TimeUnit.SECONDS);
    }

    public @NotNull CompletableFuture<PlayerQueueSnapshot> getPlayerQueueState(@NotNull String username) {
        return infrastructure.getProxyEventBus().postToServerAndWaitForResponse(
                new GetPlayerQueueStateEvent(orchestratorId(), username), targetProxyId())
                .orTimeout(10, TimeUnit.SECONDS);
    }
}
