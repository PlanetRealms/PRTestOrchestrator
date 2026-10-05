package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.TestRequirements;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class QueueHoldsPlayersTest extends RegisterTest {

    private static final int LOBBY_INSTANCES = 2;

    final List<MinecraftBot> lobbyBots = new ArrayList<>();
    final List<MinecraftBot> queueBots = new ArrayList<>();

    protected int getTotalLobbyCapacity(@NotNull TestContext testContext) {
        final int softCap = testContext.appConfig()
                .balancing()
                .social()
                .softCap();
        return softCap * LOBBY_INSTANCES;
    }

    @Override
    public @NotNull TestRequirements getRequirements(@NotNull TestContext testContext) {
        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);

        return TestRequirements.builder()
                .requiredBots(totalLobbyCapacity + 1)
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

        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);

        for (MinecraftBot bot : connectedBots) {
            final var isExpectedServerFuture = testContext.proxyProbeClient().awaitPlayerServer(
                    bot.getUsername(),
                    server -> server.serverType() == ProtocolServerType.LOBBY || server.serverType() == ProtocolServerType.QUEUE,
                    java.time.Duration.ofSeconds(10)
            );

            if (!isExpectedServerFuture.join()) {
                final ProxyServer server = testContext.proxyProbeClient().findPlayerServer(bot.getUsername()).join();
                return TestResult.failure(
                        "Bot " + bot.getUsername()
                                + " is on unexpected server type: "
                                + (server != null ? server.serverType() : "null")
                );
            }

            final ProxyServer server = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();

            final ProtocolServerType serverType = server != null ? server.serverType() : null;

            if (serverType == ProtocolServerType.LOBBY) {
                lobbyBots.add(bot);
            } else if (serverType == ProtocolServerType.QUEUE) {
                queueBots.add(bot);
            }
        }

        if (lobbyBots.size() != totalLobbyCapacity) {
            return TestResult.failure(
                    "Expected " + totalLobbyCapacity
                            + " bots on lobby servers (across " + LOBBY_INSTANCES + " instances), but found "
                            + lobbyBots.size()
            );
        }

        final int expectedQueueBots = connectedBots.size() - totalLobbyCapacity;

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