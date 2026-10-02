package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

// FIXME: Needs to respect the amount of lobby servers, not just soft cap.
//  If there are 2 lobby servers and soft cap is 3, then 6 players should be
//  allowed in lobbies, not just 3.
//  Maybe create multiple config files and test all of them?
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

            final ProtocolServerType serverType = server != null ? server.serverType() : null;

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

        final int softCap = testContext.appConfig()
                .balancing()
                .social()
                .softCap();

        if (finalLobbyBots.size() != softCap) {
            return TestResult.failure(
                    "Expected " + softCap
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

        // Await until at least one of the remaining bots transitions to LOBBY
        // or until expectedQueueSize is reached.
        final Duration timeout = Duration.ofSeconds(10);
        final long deadline = System.currentTimeMillis() + timeout.toMillis();

        boolean transitionOccurred = false;
        while (System.currentTimeMillis() < deadline) {
            int currentQueueCount = 0;
            for (MinecraftBot bot : remainingBots) {
                final ProxyServer server = testContext.proxyProbeClient()
                        .findPlayerServer(bot.getUsername())
                        .join();
                if (server != null && server.serverType() == ProtocolServerType.QUEUE) {
                    currentQueueCount++;
                }
            }

            if (currentQueueCount <= expectedQueueSize) {
                transitionOccurred = true;
                break;
            }

            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return TestResult.failure("Test interrupted while awaiting queue transition.");
            }
        }

        if (!transitionOccurred) {
            return TestResult.failure(
                    "Timed out waiting for a queued bot to transition to lobby after disconnecting "
                            + botToDisconnect.getUsername()
                            + ". Expected queue size: "
                            + expectedQueueSize
            );
        }

        int lobbySize = 0;
        int queueSize = 0;

        for (MinecraftBot bot : remainingBots) {
            final ProxyServer server = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();

            final ProtocolServerType serverType = server != null ? server.serverType() : null;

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