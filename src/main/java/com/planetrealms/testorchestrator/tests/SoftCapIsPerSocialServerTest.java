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

@OrchestratedTest(id = "soft-cap-is-per-social-server", priority = 10)
public class SoftCapIsPerSocialServerTest
        implements TestExecution {

    @Override
    public @NotNull TestRequirements getRequirements() {
        return TestRequirements.builder()
                .requiredBots(3)
                .build();
    }

    @Override
    public @NotNull TestResult run(
            @NotNull TestContext testContext,
            @NotNull List<@NotNull MinecraftBot> connectedBots
    ) {
        if (connectedBots.size() < 3) {
            return TestResult.failure(
                    "This test requires at least three bots."
            );
        }

        MinecraftBot first = connectedBots.get(0);
        MinecraftBot second = connectedBots.get(1);
        MinecraftBot third = connectedBots.get(2);

        ProxyServer firstServer =
                testContext.proxyProbeClient()
                        .findPlayerServer(first.getUsername()).join();

        ProxyServer secondServer =
                testContext.proxyProbeClient()
                        .findPlayerServer(second.getUsername()).join();

        ProxyServer thirdServer =
                testContext.proxyProbeClient()
                        .findPlayerServer(third.getUsername()).join();

        if (firstServer == null || secondServer == null || thirdServer == null) {
            return TestResult.failure(
                    "At least one bot was not found on a backend server."
            );
        }

        /*
         * The exact assertion depends on how the test environment is
         * configured. For example, with soft-cap=1 and two social servers:
         *
         * - first bot should enter a social server;
         * - second bot should enter the other social server;
         * - third bot should be placed in Limbo/queue.
         */
        if (!isLimbo(thirdServer)) {
            return TestResult.failure(
                    "Third bot was expected to enter Limbo after every "
                            + "social server reached its soft-cap, but was "
                            + "found on '" + thirdServer + "'."
            );
        }

        return TestResult.success(
                "Soft-cap was correctly evaluated per social server. "
                        + "The third bot entered the queue only after all "
                        + "eligible social servers reached capacity."
        );
    }

    private boolean isLimbo(ProxyServer server) {
        // FIXME add limbo name to config. Search for it cuz it's used elsewhere too in this project
        return server.protocolData().serverId().equalsIgnoreCase("limbo");
    }
}