package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.OrchestratedTest;
import com.planetrealms.testorchestrator.test.TestRequirements;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

// FIXME: Needs to respect the amount of lobby servers, not just soft cap.
//  If there are 2 lobby servers and soft cap is 3, then 6 players should be
//  allowed in lobbies, not just 3.
//  Maybe create multiple config files and test all of them?
@OrchestratedTest(id = "queue-holds-players", priority = 2)
public class QueueHoldsPlayersTest extends RegisterTest {

    final List<MinecraftBot> lobbyBots = new ArrayList<>();
    final List<MinecraftBot> queueBots = new ArrayList<>();

    @Override
    public @NotNull TestRequirements getRequirements(@NotNull TestContext testContext) {
        final int softCap = testContext.appConfig()
                .balancing()
                .social()
                .softCap();

        if (softCap > 3 || softCap < 1) 
            throw new IllegalStateException(
                    "Soft cap must be between 1 and 3 for this test, but was: " + softCap
            );

        return TestRequirements.builder()
                .requiredBots(softCap * 2)
                .build();
    }

    @Override
    public @NotNull TestResult run(
            @NotNull TestContext testContext,
            @NotNull List<@NotNull MinecraftBot> connectedBots
    ) {
        final var result = super.run(testContext, connectedBots);
        if (!result.success()) 
            return result;

        lobbyBots.clear();
        queueBots.clear();

        final int softCap = testContext.appConfig()
                .balancing()
                .social()
                .softCap();

        for (MinecraftBot bot : connectedBots) {
            final ProxyServer server = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();

            final ProtocolServerType serverType = server.serverType();

            if (serverType == ProtocolServerType.LOBBY) {
                lobbyBots.add(bot);
            } else if (serverType == ProtocolServerType.QUEUE) {
                queueBots.add(bot);
            } else {
                return TestResult.failure(
                        "Bot " + bot.getUsername()
                                + " is on unexpected server type: "
                                + serverType
                );
            }
        }

        if (lobbyBots.size() != softCap) {
            return TestResult.failure(
                    "Expected " + softCap
                            + " bots on lobby servers, but found "
                            + lobbyBots.size()
            );
        }

        final int expectedQueueBots = connectedBots.size() - softCap;

        if (queueBots.size() != expectedQueueBots) {
            return TestResult.failure(
                    "Expected " + expectedQueueBots
                            + " bots in queue, but found "
                            + queueBots.size()
            );
        }

        return TestResult.success(
                "All bots are in expected servers: "
                        + lobbyBots.size()
                        + " in lobby, "
                        + queueBots.size()
                        + " in queue."
        );
    }
}