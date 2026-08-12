package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.OrchestratedTest;
import com.planetrealms.testorchestrator.test.TestExecution;
import com.planetrealms.testorchestrator.test.TestRequirements;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.List;

@OrchestratedTest(
        id = "queue-releases-after-social-capacity-opens",
        priority = 20
)
public class QueueReleasesAfterCapacityTest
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
        MinecraftBot first = connectedBots.get(0);
        MinecraftBot second = connectedBots.get(1);
        MinecraftBot queued = connectedBots.get(2);

        ProxyServer queuedServer =
                testContext.proxyProbeClient()
                        .findPlayerServer(queued.getUsername()).join();

        if (!"limbo".equalsIgnoreCase(queuedServer.protocolData().serverId())) {
            return TestResult.failure(
                    "Expected third bot to be queued in Limbo, but it was "
                            + "found on '" + queuedServer.protocolData().serverId() + "'."
            );
        }

        /*
         * Replace this with the actual bot-disconnect API from your
         * MinecraftBot implementation.
         */
        first.disconnect();

        /*
         * Replace this with your framework's polling/eventual assertion
         * utility. A fixed sleep would be less reliable.
         */
        boolean released =
                testContext.proxyProbeClient()
                        .awaitPlayerServer(
                                queued.getUsername(),
                                server -> !server.protocolData().serverId().equalsIgnoreCase("limbo"),
                                Duration.ofSeconds(15)
                        ).join();

        if (!released) {
            return TestResult.failure(
                    "Queued bot was not released after social-server "
                            + "capacity became available."
            );
        }

        return TestResult.success(
                "Queued bot was released after a social backend became "
                        + "available."
        );
    }
}