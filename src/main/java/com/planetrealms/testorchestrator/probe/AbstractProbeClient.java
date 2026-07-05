package com.planetrealms.testorchestrator.probe;

import com.planetrealms.testorchestrator.config.AppConfig;
import org.jetbrains.annotations.NotNull;

public abstract class AbstractProbeClient {
    protected final @NotNull AppConfig appConfig;
    protected final @NotNull ProbeInfrastructure infrastructure;

    protected AbstractProbeClient(
            @NotNull AppConfig appConfig,
            @NotNull ProbeInfrastructure infrastructure
    ) {
        this.appConfig = appConfig;
        this.infrastructure = infrastructure;
    }
}