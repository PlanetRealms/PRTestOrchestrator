package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.TestRequirements;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.List;

public class QueueDisconnectAdvancementTest extends QueueHoldsPlayersTest {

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
        if (!result.success())
            return result;

        if (queueBots.size() < 2 || lobbyBots.isEmpty()) {
            return TestResult.failure(
                    "Expected at least 2 queued bots and 1 lobby bot, but found queue="
                            + queueBots.size()
                            + ", lobby="
                            + lobbyBots.size()
            );
        }

        final MinecraftBot disconnectedQueuedBot = queueBots.get(0);
        final MinecraftBot remainingQueuedBot = queueBots.get(1);

        // Disconnect one queued bot
        disconnectedQueuedBot.disconnect("Disconnect queued bot test").join();

        // Verify remaining queued bot stays in QUEUE server
        final ProxyServer remainingQueuedServer = testContext.proxyProbeClient()
                .findPlayerServer(remainingQueuedBot.getUsername())
                .join();
        final ProtocolServerType serverTypeBeforeLobbyFree = remainingQueuedServer != null
                ? remainingQueuedServer.serverType()
                : null;

        if (serverTypeBeforeLobbyFree != ProtocolServerType.QUEUE) {
            return TestResult.failure(
                    "Expected remaining queued bot '" + remainingQueuedBot.getUsername()
                            + "' to stay on QUEUE after first queued bot disconnected, but was on: "
                            + serverTypeBeforeLobbyFree
            );
        }

        // Now disconnect one lobby bot to open up 1 lobby slot
        final MinecraftBot disconnectedLobbyBot = lobbyBots.get(0);
        disconnectedLobbyBot.disconnect("Disconnect lobby bot test").join();

        // Await the remaining queued bot to transition to LOBBY
        final Boolean movedToLobby = testContext.proxyProbeClient().awaitPlayerServer(
                remainingQueuedBot.getUsername(),
                proxyServer -> proxyServer.serverType() == ProtocolServerType.LOBBY,
                Duration.ofSeconds(10)
        ).join();

        if (!Boolean.TRUE.equals(movedToLobby)) {
            final ProxyServer currentServer = testContext.proxyProbeClient()
                    .findPlayerServer(remainingQueuedBot.getUsername())
                    .join();
            return TestResult.failure(
                    "Remaining queued bot '" + remainingQueuedBot.getUsername()
                            + "' did not transition to LOBBY after lobby slot was freed. Current server: "
                            + (currentServer != null ? currentServer.serverId() : "null")
            );
        }

        return TestResult.success(
                "Disconnecting queued bot '" + disconnectedQueuedBot.getUsername()
                        + "' did not disrupt queue order or lobby capacity, and remaining queued bot '"
                        + remainingQueuedBot.getUsername()
                        + "' successfully advanced to LOBBY when a slot opened."
        );
    }
}
