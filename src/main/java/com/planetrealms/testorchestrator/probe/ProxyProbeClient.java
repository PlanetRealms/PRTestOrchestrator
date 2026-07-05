package com.planetrealms.testorchestrator.probe;

import com.planetrealms.testevents.proxy.GetPlayerServerEvent;
import com.planetrealms.testorchestrator.config.AppConfig;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class ProxyProbeClient extends AbstractProbeClient {

    public ProxyProbeClient(
            @NotNull AppConfig appConfig,
            @NotNull ProbeInfrastructure infrastructure
    ) {
        super(appConfig, infrastructure);
    }

    public @Nullable String findPlayerServer(@NotNull String username) {
        try {
            System.out.println("POST EVENT NOW!");
            return infrastructure.proxyEventBus()
                    .postToServerAndWaitForResponse(
                            new GetPlayerServerEvent(
                                    appConfig.rabbitMq().orchestrator().instanceId(),
                                    username
                            ),
                            appConfig.rabbitMq().orchestrator().targetProxyServerId()
                    )
                    .join();
        } catch (Exception exception) {
            throw new RuntimeException(
                    "Failed to find player server for username '" + username + "'",
                    exception
            );
        }
    }
}