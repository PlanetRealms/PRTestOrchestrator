package com.planetrealms.testorchestrator.test;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public interface TestExecution {
    @NotNull TestRequirements getRequirements(@NotNull TestContext testContext);

    /**
     * Runs as soon as an individual bot joins, before connecting the next bot.
     * Tests that need authentication can complete it here, without leaving the
     * first bots waiting on AUTH while the remaining bots connect.
     */
    default @NotNull CompletableFuture<Void> onBotConnected(
            @NotNull TestContext testContext,
            @NotNull MinecraftBot bot
    ) {
        return CompletableFuture.completedFuture(null);
    }

    @NotNull TestResult run(@NotNull TestContext testContext, @NotNull List<@NotNull MinecraftBot> connectedBots) throws Exception;
}
