package gg.mylittleplanet.testorchestrator.orchestrator;

import gg.mylittleplanet.testorchestrator.config.AppConfig;
import gg.mylittleplanet.testorchestrator.probe.BackendProbeClient;
import gg.mylittleplanet.testorchestrator.probe.ProxyProbeClient;
import org.jetbrains.annotations.NotNull;

public record TestContext(@NotNull AppConfig appConfig,
                          @NotNull ProxyProbeClient proxyProbeClient,
                          @NotNull BackendProbeClient backendProbeClient) {
}