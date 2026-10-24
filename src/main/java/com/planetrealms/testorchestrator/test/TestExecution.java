package com.planetrealms.testorchestrator.test;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public interface TestExecution {
    /**
     * Called as soon as a bot has joined, before connecting the next one.
     * Use this to complete time-sensitive setup (such as authentication).
     */
    default void onBotConnected(@NotNull TestContext testContext, @NotNull MinecraftBot bot) throws Exception {
    }

    @NotNull TestRequirements getRequirements(@NotNull TestContext testContext);
    @NotNull TestResult run(@NotNull TestContext testContext, @NotNull List<@NotNull MinecraftBot> connectedBots) throws Exception;
}