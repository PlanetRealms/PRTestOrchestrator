package com.planetrealms.testorchestrator.probe;


import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testevents.proxy.request.GetPlayerServerRequest;
import com.planetrealms.testevents.proxy.request.GetRegisteredServersRequest;
import com.planetrealms.testevents.proxy.request.SendPlayerToServerRequest;
import com.planetrealms.testorchestrator.config.AppConfig;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Set;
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

    /**
     * Probe the test RPC exchange before starting any bots. A timeout here means
     * the proxy test listener, exchange, or request contract is unavailable.
     */
    public @NotNull CompletableFuture<Set<String>> getRegisteredServers() {
        return infrastructure.getProxyMessageBus().request(
                new GetRegisteredServersRequest(orchestratorId(), null),
                targetProxyId()
        );
    }

    public @NotNull CompletableFuture<@Nullable ProxyServer> sendPlayerToServer(
            @NotNull String username,
            @NotNull ProtocolServerType serverType
    ) {
        try {
            return infrastructure.getProxyMessageBus()
                    .request(
                            new SendPlayerToServerRequest(
                                    orchestratorId(),
                                    username,
                                    serverType
                            ),
                            targetProxyId()
                    )
                    .whenComplete((_, throwable) -> {
                        if (throwable != null)
                            logger.error(
                                    "Failed to send player '{}' to server of type '{}'",
                                    username,
                                    serverType,
                                    throwable
                            );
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
            return infrastructure.getProxyMessageBus()
                    .request(
                            new GetPlayerServerRequest(
                                    orchestratorId(),
                                    username
                            ),
                            targetProxyId()
                    )
                    .whenComplete((_, throwable) -> {
                        if (throwable != null)
                            logger.error(
                                    "Failed to find player server for '{}'",
                                    username,
                                    throwable
                            );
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
}