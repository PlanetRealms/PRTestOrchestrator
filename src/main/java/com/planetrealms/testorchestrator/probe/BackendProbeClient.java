package com.planetrealms.testorchestrator.probe;

import com.planetrealms.event.impl.rabbitmq.RabbitEvent;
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
        infrastructure.backendEventBus().post(event);
    }

    public void postToServer(@NotNull RabbitEvent event, @NotNull String targetServerId) {
        infrastructure.backendEventBus().postToServer(event, targetServerId);
    }

    public void postToGroup(@NotNull RabbitEvent event, @NotNull String groupName) {
        infrastructure.backendEventBus().postToGroup(event, groupName);
    }
}