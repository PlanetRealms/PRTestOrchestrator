package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.TestRequirements;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class QueueDisconnectsQueuedPlayerTest extends QueueHoldsPlayersTest {

    @Override
    public @NotNull TestRequirements getRequirements(@NotNull TestContext testContext) {
        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);

        return TestRequirements.builder()
                .requiredBots(totalLobbyCapacity + 2)
                .build();
    }

    @Override
    public @NotNull TestResult run(
            @NotNull TestContext testContext,
            @NotNull List<@NotNull MinecraftBot> connectedBots
    ) {
        final var result = super.run(testContext, connectedBots);
        if (!result.success()) {
            return result;
        }

        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);

        if (lobbyBots.size() != totalLobbyCapacity || queueBots.size() < 2) {
            return TestResult.failure(
                    "Expected " + totalLobbyCapacity + " lobby bots and at least 2 queue bots, but found "
                            + lobbyBots.size() + " in lobby and " + queueBots.size() + " in queue."
            );
        }

        final var remainingBots = new ArrayList<>(connectedBots);

        // Step 1: Disconnect one of the queued bots
        final MinecraftBot queuedBotToDisconnect = queueBots.remove(0);
        final MinecraftBot remainingQueueBot = queueBots.get(0);

        queuedBotToDisconnect.disconnect().join();
        remainingBots.remove(queuedBotToDisconnect);

        final boolean disconnectedCleared = testContext.proxyProbeClient().awaitPlayerServer(
                queuedBotToDisconnect.getUsername(),
                server -> server == null,
                Duration.ofSeconds(10)
        ).join();

        if (!disconnectedCleared) {
            return TestResult.failure(
                    "Disconnected queued bot '" + queuedBotToDisconnect.getUsername()
                            + "' was still found on a server after timeout."
            );
        }

        // Verify remaining queued bot is still on QUEUE
        final ProxyServer remainingQueueBotServer = testContext.proxyProbeClient()
                .findPlayerServer(remainingQueueBot.getUsername())
                .join();

        if (remainingQueueBotServer == null || remainingQueueBotServer.serverType() != ProtocolServerType.QUEUE) {
            return TestResult.failure(
                    "Remaining queue bot '" + remainingQueueBot.getUsername()
                            + "' is not on QUEUE server after another queued bot disconnected. Current server: "
                            + (remainingQueueBotServer != null ? remainingQueueBotServer.serverType() : "null")
            );
        }

        // Verify lobby bots are unaffected
        for (MinecraftBot lobbyBot : lobbyBots) {
            final ProxyServer server = testContext.proxyProbeClient()
                    .findPlayerServer(lobbyBot.getUsername())
                    .join();

            if (server == null || server.serverType() != ProtocolServerType.LOBBY) {
                return TestResult.failure(
                        "Lobby bot '" + lobbyBot.getUsername()
                                + "' was affected when queued bot disconnected. Current server: "
                                + (server != null ? server.serverType() : "null")
                );
            }
        }

        // Step 2: Disconnect one lobby bot and verify remaining queued bot advances to LOBBY
        final MinecraftBot lobbyBotToDisconnect = lobbyBots.remove(0);
        remainingBots.remove(lobbyBotToDisconnect);
        lobbyBotToDisconnect.disconnect().join();

        final boolean queueAdvancementSuccess = testContext.proxyProbeClient().awaitPlayerServer(
                remainingQueueBot.getUsername(),
                server -> server != null && server.serverType() == ProtocolServerType.LOBBY,
                Duration.ofSeconds(10)
        ).join();

        if (!queueAdvancementSuccess) {
            final ProxyServer currentServer = testContext.proxyProbeClient()
                    .findPlayerServer(remainingQueueBot.getUsername())
                    .join();

            return TestResult.failure(
                    "Remaining queued bot '" + remainingQueueBot.getUsername()
                            + "' failed to transition to LOBBY after a lobby slot was freed. Current server: "
                            + (currentServer != null ? currentServer.serverType() : "null")
            );
        }

        int finalLobbyCount = 0;
        int finalQueueCount = 0;

        for (MinecraftBot bot : remainingBots) {
            final ProxyServer server = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();

            final ProtocolServerType serverType = server != null ? server.serverType() : null;

            if (serverType == ProtocolServerType.LOBBY) {
                finalLobbyCount++;
            } else if (serverType == ProtocolServerType.QUEUE) {
                finalQueueCount++;
            } else {
                return TestResult.failure(
                        "Bot '" + bot.getUsername() + "' is on unexpected server type: " + serverType
                );
            }
        }

        if (finalLobbyCount != totalLobbyCapacity) {
            return TestResult.failure(
                    "Expected " + totalLobbyCapacity + " bots in LOBBY after transition, but found " + finalLobbyCount
            );
        }

        if (finalQueueCount != 0) {
            return TestResult.failure(
                    "Expected 0 bots in QUEUE after transition, but found " + finalQueueCount
            );
        }

        return TestResult.success(
                "Disconnecting a queued bot successfully preserved remaining queue state and allowed the remaining queued bot to transition to LOBBY when a spot opened."
        );
    }
}
