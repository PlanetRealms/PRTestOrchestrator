package com.planetrealms.testorchestrator.orchestrator;

import com.planetrealms.testorchestrator.config.AppConfig;
import com.planetrealms.testorchestrator.config.InfraConfig;
import com.planetrealms.testorchestrator.probe.BackendProbeClient;
import com.planetrealms.testorchestrator.probe.ProxyProbeClient;
import org.jetbrains.annotations.NotNull;

public record TestContext(
        @NotNull AppConfig appConfig,
        @NotNull InfraConfig infraConfig,
        @NotNull ProxyProbeClient proxyProbeClient,
        @NotNull BackendProbeClient backendProbeClient
) {
}