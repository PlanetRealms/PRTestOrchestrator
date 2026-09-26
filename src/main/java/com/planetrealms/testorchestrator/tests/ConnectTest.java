package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.OrchestratedTest;
import com.planetrealms.testorchestrator.test.TestExecution;
import com.planetrealms.testorchestrator.test.TestRequirements;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.util.List;

@OrchestratedTest(id = "can-connect", priority = 0)
public class ConnectTest implements TestExecution {

    @Override
    public @NotNull TestRequirements getRequirements(@NotNull TestContext testContext) {
        return TestRequirements.builder()
                .requiredBots(1)
                .build();
    }

    @Override
    public @NotNull TestResult run(@NotNull TestContext testContext, @NotNull List<@NotNull MinecraftBot> connectedBots) {
        for (final MinecraftBot bot : connectedBots) {
            final ProxyServer currentServer = testContext.proxyProbeClient().findPlayerServer(bot.getUsername()).join();

            if (currentServer == null) {
                return TestResult.failure(
                        "Bot '" + bot.getUsername() + "' was not found on any server."
                );
            }
        }

        return TestResult.success(
                "Bot successfully connected to the server and was found on the server."
        );
    }
}