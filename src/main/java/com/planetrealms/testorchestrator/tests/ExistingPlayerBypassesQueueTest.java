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

@OrchestratedTest(
        id = "existing-player-is-never-queued",
        priority = 30
)
public class ExistingPlayerBypassesQueueTest implements TestExecution {

    @Override
    public @NotNull TestRequirements getRequirements() {
        return TestRequirements.builder()
                .requiredBots(2)
                .build();
    }

    @Override
    public @NotNull TestResult run(
            @NotNull TestContext testContext,
            @NotNull List<@NotNull MinecraftBot> connectedBots
    ) {
        MinecraftBot player = connectedBots.getFirst();

        ProxyServer before = testContext.proxyProbeClient()
                .findPlayerServer(player.getUsername()).join();

        if (before == null || before.protocolData().serverId().equalsIgnoreCase("limbo")) {
            return TestResult.failure(
                    "Player was not initially connected to a social backend."
            );
        }

        /*
         * Replace this with the actual server-switch operation used by your
         * bot framework.
         */
        testContext.proxyProbeClient().sendPlayerToServer(
                player.getUsername(),
                before.protocolData().serverType()
        );

        ProxyServer after =
                testContext.proxyProbeClient()
                        .findPlayerServer(player.getUsername()).join();

        if (after.protocolData().serverId().equalsIgnoreCase("limbo")) {
            return TestResult.failure(
                    "Existing player was incorrectly placed in the queue."
            );
        }

        return TestResult.success(
                "Existing player switched servers without entering the queue."
        );
    }
}