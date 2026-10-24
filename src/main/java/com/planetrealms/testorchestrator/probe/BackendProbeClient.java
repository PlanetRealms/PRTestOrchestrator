package com.planetrealms.testorchestrator.probe;

import com.planetrealms.event.impl.rabbitmq.RabbitEvent;
import com.planetrealms.testevents.backend.PlayerSnapshot;
import com.planetrealms.testevents.backend.impl.GetPlayerSnapshotEvent;
import com.planetrealms.testevents.backend.impl.SetPlayerTestStateEvent;
import org.jetbrains.annotations.Nullable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import com.planetrealms.testorchestrator.config.AppConfig;
import org.jetbrains.annotations.NotNull;

public final class BackendProbeClient extends AbstractProbeClient {

    public BackendProbeClient(
            @NotNull AppConfig appConfig,
            @NotNull ProbeInfrastructure infrastructure
    ) {
        super(appConfig, infrastructure);
    }

    public void post(@NotNull RabbitEvent event) {
        infrastructure.getBackendEventBus().post(event);
    }

    public void postToServer(@NotNull RabbitEvent event, @NotNull String targetServerId) {
        infrastructure.getBackendEventBus().postToServer(event, targetServerId);
    }

    public void postToGroup(@NotNull RabbitEvent event, @NotNull String groupName) {
        infrastructure.getBackendEventBus().postToGroup(event, groupName);
    }

    public @NotNull CompletableFuture<PlayerSnapshot> getPlayerSnapshot(
            @NotNull String username, @NotNull String serverId) {
        return infrastructure.getBackendEventBus().postToServerAndWaitForResponse(
                new GetPlayerSnapshotEvent(appConfig.rabbitMq().orchestrator().instanceId(), username), serverId)
                .orTimeout(10, TimeUnit.SECONDS);
    }

    public @NotNull CompletableFuture<PlayerSnapshot> setPlayerTestState(
            @NotNull String username,
            @NotNull String serverId,
            @Nullable Long money,
            @Nullable Boolean paymentsEnabled,
            @Nullable Integer foodLevel,
            @Nullable Double health
    ) {
        return infrastructure.getBackendEventBus().postToServerAndWaitForResponse(
                new SetPlayerTestStateEvent(appConfig.rabbitMq().orchestrator().instanceId(),
                        username, money, paymentsEnabled, foodLevel, health), serverId)
                .orTimeout(10, TimeUnit.SECONDS);
    }
}
