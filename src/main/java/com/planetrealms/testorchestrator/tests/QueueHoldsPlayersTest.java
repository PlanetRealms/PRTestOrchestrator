package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.TestRequirements;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class QueueHoldsPlayersTest extends RegisterTest {

    final List<MinecraftBot> lobbyBots = new ArrayList<>();
    final List<MinecraftBot> queueBots = new ArrayList<>();

    protected int getTotalLobbyCapacity(@NotNull TestContext testContext, int botCount) {
        final int softCap = testContext.appConfig()
                .balancing()
                .social()
                .softCap();

        int lobbyServerCount = 1;
        if (botCount > 0) {
            final Set<String> lobbyServers = new HashSet<>();
            for (int i = 0; i < botCount; i++) {
                final String username = "PR_BOT_2_" + i;
                final ProxyServer server = testContext.proxyProbeClient()
                        .findPlayerServer(username)
                        .join();
                if (server != null && server.serverType() == ProtocolServerType.LOBBY) {
                    lobbyServers.add(server.serverId());
                }
            }
            if (!lobbyServers.isEmpty()) {
                lobbyServerCount = lobbyServers.size();
            }
        }

        return softCap * lobbyServerCount;
    }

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

        for (MinecraftBot bot : connectedBots) {
            final ProxyServer server = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();

            if (server == null) {
                return TestResult.failure("Bot " + bot.getUsername() + " was not found on any server.");
            }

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

        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext, connectedBots.size());

        if (lobbyBots.size() != totalLobbyCapacity && connectedBots.size() >= totalLobbyCapacity) {
            return TestResult.failure(
                    "Expected " + totalLobbyCapacity
                            + " bots on lobby servers across active instances, but found "
                            + lobbyBots.size()
            );
        }

        final int expectedQueueBots = Math.max(0, connectedBots.size() - totalLobbyCapacity);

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