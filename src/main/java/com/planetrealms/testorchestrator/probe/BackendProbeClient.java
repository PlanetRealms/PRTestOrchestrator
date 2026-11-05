package com.planetrealms.testorchestrator.probe;

import com.planetrealms.event.impl.rabbitmq.RabbitMessage;
import com.planetrealms.testorchestrator.config.AppConfig;
import org.jetbrains.annotations.NotNull;

public final class BackendProbeClient extends AbstractProbeClient {

    public BackendProbeClient(
            @NotNull AppConfig appConfig,
            @NotNull ProbeInfrastructure infrastructure
    ) {
        super(appConfig, infrastructure);
    }

    public void broadcast(@NotNull RabbitMessage message) {
        infrastructure.getBackendMessageBus().broadcast(message);
    }

    public void send(@NotNull RabbitMessage message, @NotNull String targetServerId) {
        infrastructure.getBackendMessageBus().send(message, targetServerId);
    }

    public void sendToGroup(@NotNull RabbitMessage message, @NotNull String groupName) {
        infrastructure.getBackendMessageBus().sendToGroup(message, groupName);
    }
}