package com.planetrealms.testorchestrator.test;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public interface TestExecution {
    default @NotNull String getId() {
        return getClass().getSimpleName();
    }

    @NotNull TestRequirements getRequirements(@NotNull TestContext testContext);
    @NotNull TestResult run(@NotNull TestContext testContext, @NotNull List<@NotNull MinecraftBot> connectedBots) throws Exception;
}