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

public class QueueDisconnectPlayerTest extends QueueHoldsPlayersTest {

    @Override
    public @NotNull TestRequirements getRequirements(@NotNull TestContext testContext) {
        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);

        // Require capacity + 2 bots so that at least 2 bots enter the queue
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

        if (queueBots.size() < 2) {
            return TestResult.failure(
                    "Expected at least 2 bots in queue for disconnect scenario, but found " + queueBots.size()
            );
        }

        if (lobbyBots.isEmpty()) {
            return TestResult.failure("No lobby bots available to test capacity transitions.");
        }

        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);

        final MinecraftBot queueBotToDisconnect = queueBots.remove(0);
        final MinecraftBot remainingQueueBot = queueBots.get(0);

        // Disconnect the first queued bot
        queueBotToDisconnect.disconnect("Queue disconnect test").join();

        // Give proxy a brief moment to process disconnect and confirm remaining bot is still in queue
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return TestResult.failure("Test interrupted while waiting after queued bot disconnect.");
        }

        final ProxyServer remainingBotServer = testContext.proxyProbeClient()
                .findPlayerServer(remainingQueueBot.getUsername())
                .join();

        final ProtocolServerType remainingBotServerType = remainingBotServer != null ? remainingBotServer.serverType() : null;

        if (remainingBotServerType != ProtocolServerType.QUEUE) {
            return TestResult.failure(
                    "Expected remaining queued bot '" + remainingQueueBot.getUsername()
                            + "' to stay in QUEUE after another queued bot disconnected, but found on: "
                            + remainingBotServerType
            );
        }

        // Verify lobby capacity is still full
        int currentLobbyCount = 0;
        for (MinecraftBot lobbyBot : lobbyBots) {
            final ProxyServer server = testContext.proxyProbeClient()
                    .findPlayerServer(lobbyBot.getUsername())
                    .join();
            if (server != null && server.serverType() == ProtocolServerType.LOBBY) {
                currentLobbyCount++;
            }
        }

        if (currentLobbyCount != totalLobbyCapacity) {
            return TestResult.failure(
                    "Expected lobby capacity to remain at " + totalLobbyCapacity
                            + " after queued bot disconnect, but found " + currentLobbyCount + " bots in lobby."
            );
        }

        // Now disconnect 1 lobby bot to free up a slot for remainingQueueBot
        final MinecraftBot lobbyBotToDisconnect = lobbyBots.remove(0);
        lobbyBotToDisconnect.disconnect("Lobby disconnect test").join();

        // Await until remainingQueueBot transitions to LOBBY
        final var transitionedToLobby = testContext.proxyProbeClient().awaitPlayerServer(
                remainingQueueBot.getUsername(),
                proxyServer -> proxyServer.serverType() == ProtocolServerType.LOBBY,
                Duration.ofSeconds(10)
        ).join();

        if (!transitionedToLobby) {
            final ProxyServer finalServer = testContext.proxyProbeClient()
                    .findPlayerServer(remainingQueueBot.getUsername())
                    .join();
            return TestResult.failure(
                    "Remaining queued bot '" + remainingQueueBot.getUsername()
                            + "' failed to transition to LOBBY after lobby slot opened. Current server: "
                            + (finalServer != null ? finalServer.serverId() : "null")
            );
        }

        return TestResult.success(
                "Disconnecting a queued bot did not disturb other queued players, and remaining queued player successfully entered lobby when capacity opened."
        );
    }
}
