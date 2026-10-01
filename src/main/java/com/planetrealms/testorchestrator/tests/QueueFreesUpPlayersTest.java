package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

import java.time.Duration;

public class QueueFreesUpPlayersTest extends QueueHoldsPlayersTest {

    @Override
    public @NotNull TestResult run(
            @NotNull TestContext testContext,
            @NotNull List<@NotNull MinecraftBot> connectedBots
    ) {
        final var result = super.run(testContext, connectedBots);
        if (!result.success())
            return result;

        if (lobbyBots.isEmpty() || queueBots.isEmpty()) 
            return TestResult.failure(
                    "No lobby or queue bots to test the transition."
            );

        final var remainingBots = new ArrayList<>(connectedBots);

        int expectedQueueSize = queueBots.size();

        for (MinecraftBot lobbyBot : new ArrayList<>(lobbyBots)) {
            expectedQueueSize--;

            final TestResult transitionResult = freeUpOneSpot(
                    remainingBots,
                    lobbyBot,
                    expectedQueueSize,
                    testContext
            );

            if (!transitionResult.success()) {
                return TestResult.failure(
                        "Failed to free up a spot in the lobby after disconnecting bot "
                                + lobbyBot.getUsername()
                                + ": "
                                + transitionResult.message()
                );
            }
        }

        final var finalLobbyBots = new ArrayList<MinecraftBot>();
        final var finalQueueBots = new ArrayList<MinecraftBot>();

        for (MinecraftBot bot : remainingBots) {
            final ProxyServer server = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();

            if (server == null) {
                return TestResult.failure("Bot " + bot.getUsername() + " was not found on any server after queue transition.");
            }

            final ProtocolServerType serverType = server.serverType();

            if (serverType == ProtocolServerType.LOBBY) {
                finalLobbyBots.add(bot);
            } else if (serverType == ProtocolServerType.QUEUE) {
                finalQueueBots.add(bot);
            } else {
                return TestResult.failure(
                        "Bot " + bot.getUsername()
                                + " is on unexpected server type after queue transition: "
                                + serverType
                );
            }
        }

        if (!finalQueueBots.isEmpty()) {
            return TestResult.failure(
                    "Expected no bots in the queue after freeing up spots, but found "
                            + finalQueueBots.size()
                            + " in queue."
            );
        }

        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext, connectedBots.size());

        if (finalLobbyBots.size() != totalLobbyCapacity && remainingBots.size() >= totalLobbyCapacity) {
            return TestResult.failure(
                    "Expected " + totalLobbyCapacity
                            + " bots in the lobby after freeing up spots, but found "
                            + finalLobbyBots.size()
                            + " in lobby."
            );
        }

        return TestResult.success(
                "All bots were successfully transitioned from the queue to the lobby "
                        + "after spots were freed up. Final lobby bots: "
                        + finalLobbyBots.size()
                        + ", Final queue bots: "
                        + finalQueueBots.size()
        );
    }

    private TestResult freeUpOneSpot(
            @NotNull List<MinecraftBot> remainingBots,
            @NotNull MinecraftBot botToDisconnect,
            int expectedQueueSize,
            @NotNull TestContext testContext
    ) {
        botToDisconnect.disconnect().join();
        remainingBots.remove(botToDisconnect);

        if (expectedQueueSize >= 0 && !queueBots.isEmpty()) {
            MinecraftBot expectedAdvancingBot = null;
            for (MinecraftBot qBot : queueBots) {
                if (remainingBots.contains(qBot)) {
                    expectedAdvancingBot = qBot;
                    break;
                }
            }

            if (expectedAdvancingBot != null) {
                final Boolean transitioned = testContext.proxyProbeClient().awaitPlayerServer(
                        expectedAdvancingBot.getUsername(),
                        server -> server != null && server.serverType() == ProtocolServerType.LOBBY,
                        Duration.ofSeconds(10)
                ).join();

                if (!Boolean.TRUE.equals(transitioned)) {
                    return TestResult.failure(
                            "Bot " + expectedAdvancingBot.getUsername()
                                    + " did not transition to LOBBY server within timeout after "
                                    + botToDisconnect.getUsername()
                                    + " disconnected."
                    );
                }
            }
        }

        int lobbySize = 0;
        int queueSize = 0;

        for (MinecraftBot bot : remainingBots) {
            final ProxyServer server = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();

            if (server == null) {
                return TestResult.failure("Bot " + bot.getUsername() + " was not found on any server.");
            }

            final ProtocolServerType serverType = server.serverType();

            if (serverType == ProtocolServerType.LOBBY) {
                lobbySize++;
            } else if (serverType == ProtocolServerType.QUEUE) {
                queueSize++;
            } else {
                return TestResult.failure(
                        "Bot " + bot.getUsername()
                                + " is on unexpected server type after disconnecting "
                                + botToDisconnect.getUsername()
                                + ": "
                                + serverType
                );
            }
        }

        if (queueSize != expectedQueueSize) {
            return TestResult.failure(
                    "Expected " + expectedQueueSize
                            + " bots in the queue after disconnecting "
                            + botToDisconnect.getUsername()
                            + ", but found "
                            + queueSize
                            + " in queue. Lobby currently contains "
                            + lobbySize
                            + " bots."
            );
        }

        return TestResult.success(
                "A bot from the queue successfully moved to the lobby after "
                        + botToDisconnect.getUsername()
                        + " disconnected. Lobby: "
                        + lobbySize
                        + ", Queue: "
                        + queueSize
                        + "."
        );
    }
}