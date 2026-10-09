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

public class QueuePlayerDisconnectTest extends QueueHoldsPlayersTest {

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

        if (queueBots.size() < 2 || lobbyBots.isEmpty()) {
            return TestResult.failure(
                    "Insufficient bots in queue or lobby to perform disconnect test. "
                            + "Lobby bots: " + lobbyBots.size()
                            + ", Queue bots: " + queueBots.size()
            );
        }

        final var remainingBots = new ArrayList<>(connectedBots);

        // Step 1: Disconnect one queued player
        final MinecraftBot queuedBotToDisconnect = queueBots.remove(0);
        remainingBots.remove(queuedBotToDisconnect);
        queuedBotToDisconnect.disconnect("Testing queued player disconnect").join();

        final MinecraftBot remainingQueueBot = queueBots.get(0);

        // Verify that the disconnected queued player does not affect lobby capacity or the remaining queued player
        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);
        int currentLobbyCount = 0;
        int currentQueueCount = 0;

        for (MinecraftBot bot : remainingBots) {
            final ProxyServer server = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();

            final ProtocolServerType serverType = server != null ? server.serverType() : null;
            if (serverType == ProtocolServerType.LOBBY) {
                currentLobbyCount++;
            } else if (serverType == ProtocolServerType.QUEUE) {
                currentQueueCount++;
            }
        }

        if (currentLobbyCount != totalLobbyCapacity || currentQueueCount != 1) {
            return TestResult.failure(
                    "After disconnecting queued bot " + queuedBotToDisconnect.getUsername()
                            + ", expected " + totalLobbyCapacity + " in lobby and 1 in queue, but found "
                            + currentLobbyCount + " in lobby and " + currentQueueCount + " in queue."
            );
        }

        // Step 2: Disconnect a lobby player and verify remaining queued player advances
        final MinecraftBot lobbyBotToDisconnect = lobbyBots.remove(0);
        remainingBots.remove(lobbyBotToDisconnect);
        lobbyBotToDisconnect.disconnect("Testing lobby player disconnect").join();

        // Await transition of remaining queue bot to LOBBY
        final boolean transitioned = testContext.proxyProbeClient().awaitPlayerServer(
                remainingQueueBot.getUsername(),
                proxyServer -> proxyServer.serverType() == ProtocolServerType.LOBBY,
                Duration.ofSeconds(10)
        ).join();

        if (!transitioned) {
            final ProxyServer actualServer = testContext.proxyProbeClient()
                    .findPlayerServer(remainingQueueBot.getUsername())
                    .join();
            return TestResult.failure(
                    "Queued bot " + remainingQueueBot.getUsername()
                            + " failed to transition to LOBBY after lobby slot opened. Actual server: "
                            + (actualServer != null ? actualServer.serverId() : "null")
            );
        }

        // Step 3: Verify all remaining bots are in LOBBY and queue is empty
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
                        "Bot " + bot.getUsername() + " is on unexpected server type: " + serverType
                );
            }
        }

        if (!finalQueueBots.isEmpty()) {
            return TestResult.failure(
                    "Expected 0 bots in queue after queued player disconnect and lobby spot release, but found "
                            + finalQueueBots.size()
            );
        }

        if (finalLobbyBots.size() != totalLobbyCapacity) {
            return TestResult.failure(
                    "Expected " + totalLobbyCapacity + " bots in lobby, but found " + finalLobbyBots.size()
            );
        }

        return TestResult.success(
                "Disconnecting queued bot left remaining queue intact, and disconnecting lobby bot successfully advanced remaining queued bot to lobby."
        );
    }
}
