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
import java.util.concurrent.CompletableFuture;

public class QueueMultiSlotReleaseTest extends QueueHoldsPlayersTest {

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
        final var superResult = super.run(testContext, connectedBots);
        if (!superResult.success()) {
            return superResult;
        }

        if (queueBots.size() < 2 || lobbyBots.size() < 2) {
            return TestResult.failure(
                    "Insufficient bots to test multi-slot queue release. Expected at least 2 queue bots and 2 lobby bots, but found queue="
                            + queueBots.size()
                            + ", lobby="
                            + lobbyBots.size()
            );
        }

        final MinecraftBot lobbyBot1 = lobbyBots.remove(0);
        final MinecraftBot lobbyBot2 = lobbyBots.remove(0);

        final MinecraftBot queuedBot1 = queueBots.get(0);
        final MinecraftBot queuedBot2 = queueBots.get(1);

        // Disconnect 2 lobby bots concurrently to free 2 slots simultaneously
        CompletableFuture.allOf(
                lobbyBot1.disconnect("Freeing lobby slot 1"),
                lobbyBot2.disconnect("Freeing lobby slot 2")
        ).join();

        // Await both queued bots transitioning to LOBBY with finite timeouts
        final CompletableFuture<Boolean> bot1TransitionFuture = testContext.proxyProbeClient()
                .awaitPlayerServer(
                        queuedBot1.getUsername(),
                        server -> server.serverType() == ProtocolServerType.LOBBY,
                        Duration.ofSeconds(10)
                );

        final CompletableFuture<Boolean> bot2TransitionFuture = testContext.proxyProbeClient()
                .awaitPlayerServer(
                        queuedBot2.getUsername(),
                        server -> server.serverType() == ProtocolServerType.LOBBY,
                        Duration.ofSeconds(10)
                );

        final boolean bot1Transitioned = bot1TransitionFuture.join();
        final boolean bot2Transitioned = bot2TransitionFuture.join();

        if (!bot1Transitioned) {
            final ProxyServer actualServer = testContext.proxyProbeClient()
                    .findPlayerServer(queuedBot1.getUsername())
                    .join();
            return TestResult.failure(
                    "Queued bot '"
                            + queuedBot1.getUsername()
                            + "' failed to transition to LOBBY after multiple lobby slots opened. Current server: "
                            + (actualServer != null ? actualServer.serverId() + " (" + actualServer.serverType() + ")" : "null")
            );
        }

        if (!bot2Transitioned) {
            final ProxyServer actualServer = testContext.proxyProbeClient()
                    .findPlayerServer(queuedBot2.getUsername())
                    .join();
            return TestResult.failure(
                    "Queued bot '"
                            + queuedBot2.getUsername()
                            + "' failed to transition to LOBBY after multiple lobby slots opened. Current server: "
                            + (actualServer != null ? actualServer.serverId() + " (" + actualServer.serverType() + ")" : "null")
            );
        }

        // Final accounting across remaining active bots
        final List<MinecraftBot> activeBots = new ArrayList<>(connectedBots);
        activeBots.remove(lobbyBot1);
        activeBots.remove(lobbyBot2);

        int finalLobbyCount = 0;
        int finalQueueCount = 0;

        for (MinecraftBot bot : activeBots) {
            final ProxyServer server = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();
            final ProtocolServerType type = server != null ? server.serverType() : null;
            if (type == ProtocolServerType.LOBBY) {
                finalLobbyCount++;
            } else if (type == ProtocolServerType.QUEUE) {
                finalQueueCount++;
            } else {
                return TestResult.failure(
                        "Bot '"
                                + bot.getUsername()
                                + "' is on unexpected server type after multi-slot queue transition: "
                                + type
                );
            }
        }

        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);

        if (finalQueueCount != 0) {
            return TestResult.failure(
                    "Expected 0 bots in queue after freeing 2 lobby slots, but found "
                            + finalQueueCount
            );
        }

        if (finalLobbyCount != totalLobbyCapacity) {
            return TestResult.failure(
                    "Expected "
                            + totalLobbyCapacity
                            + " bots in lobby after multi-slot transition, but found "
                            + finalLobbyCount
            );
        }

        return TestResult.success(
                "Successfully verified multi-slot queue release: both queued bots ('"
                        + queuedBot1.getUsername()
                        + "', '"
                        + queuedBot2.getUsername()
                        + "') transitioned to LOBBY when 2 lobby slots opened simultaneously. Final lobby: "
                        + finalLobbyCount
                        + ", Final queue: "
                        + finalQueueCount
        );
    }
}
